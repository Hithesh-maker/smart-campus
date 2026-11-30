package com.campus.smartcampus.service;

import com.campus.smartcampus.entity.Event;
import com.campus.smartcampus.entity.Registration;
import com.campus.smartcampus.exception.BusinessConflictException;
import com.campus.smartcampus.exception.ResourceNotFoundException;
import com.campus.smartcampus.repository.EventRepository;
import com.campus.smartcampus.repository.RegistrationRepository;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.io.BufferedReader;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.security.SecureRandom;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

@Service
@Transactional
public class RegistrationService {

    private static final int MAX_CSV_ROWS = 5000;
    private static final SecureRandom SECURE_RANDOM = new SecureRandom();

    private final RegistrationRepository registrationRepository;
    private final EventRepository eventRepository;
    private final NotificationService notificationService;

    @Autowired
    public RegistrationService(
            RegistrationRepository registrationRepository,
            EventRepository eventRepository,
            @Autowired(required = false) NotificationService notificationService) {

        this.registrationRepository = registrationRepository;
        this.eventRepository = eventRepository;
        this.notificationService = notificationService;
    }

    public RegistrationService(
            RegistrationRepository registrationRepository,
            EventRepository eventRepository) {
        this(registrationRepository, eventRepository, null);
    }

    private Event lockEventOrFind(Long eventId) {
        Optional<Event> locked = eventRepository.findByIdForUpdate(eventId);
        if (locked != null && locked.isPresent()) {
            return locked.get();
        }
        return eventRepository.findById(eventId)
                .orElseThrow(() -> new ResourceNotFoundException("Event not found with ID: " + eventId));
    }

    private String generateUniqueToken(Registration registration) {
        String candidate = registration.generateToken();
        int attempts = 0;
        while (registrationRepository.existsByToken(candidate) && attempts < 10) {
            candidate = registration.generateToken();
            attempts++;
        }
        return candidate;
    }

    private String generateServerPaymentRef() {
        byte[] bytes = new byte[4];
        SECURE_RANDOM.nextBytes(bytes);
        StringBuilder hex = new StringBuilder("PAY-TXN-");
        for (byte b : bytes) {
            hex.append(String.format("%02X", b));
        }
        return hex.toString();
    }

    public Registration registerStudent(Registration registration) {
        if (registration.getEventId() == null) {
            throw new IllegalArgumentException("Event ID is required");
        }

        Event event = lockEventOrFind(registration.getEventId());

        if (event.isPast()) {
            throw new BusinessConflictException("Cannot register for an event that has already ended.");
        }

        if (registration.getTickets() == null || registration.getTickets() <= 0) {
            throw new IllegalArgumentException("Number of tickets must be at least 1.");
        }

        if (registration.getTickets() > 10) {
            throw new IllegalArgumentException("Maximum 10 tickets allowed per registration.");
        }

        String normalizedEmail = registration.getEmail() != null ? registration.getEmail().trim().toLowerCase() : "";
        registration.setEmail(normalizedEmail);

        boolean alreadyRegistered = registrationRepository.existsActiveRegistration(
                event.getId(),
                normalizedEmail
        ) || registrationRepository.existsByEventIdAndEmailIgnoreCaseAndStatus(
                event.getId(),
                normalizedEmail,
                "CONFIRMED"
        );

        if (alreadyRegistered) {
            throw new BusinessConflictException(
                    "You have already registered for this event with email: " + normalizedEmail
            );
        }

        Long bookedTickets = registrationRepository.sumTicketsByEventId(event.getId());
        long currentBooked = bookedTickets != null ? bookedTickets : 0;
        long availableSeats = event.getCapacity() - currentBooked;

        if (availableSeats <= 0) {
            throw new BusinessConflictException("This event is completely booked! No seats available.");
        }

        if (registration.getTickets() > availableSeats) {
            throw new BusinessConflictException(
                    "Only " + availableSeats + " " + (availableSeats == 1 ? "seat is" : "seats are") + " available."
            );
        }

        // Server owns token generation, payment calculation, status, and timestamps
        registration.setToken(generateUniqueToken(registration));

        if (Boolean.TRUE.equals(event.isPaid())) {
            double unitPrice = event.getPrice() != null ? event.getPrice() : 0.0;
            registration.setPaymentAmount(unitPrice * registration.getTickets());
            registration.setPaymentId(generateServerPaymentRef());
        } else {
            registration.setPaymentAmount(0.0);
            registration.setPaymentId(null);
        }

        registration.setEvent(event);
        registration.setStatus("CONFIRMED");
        registration.setRegisteredAt(LocalDateTime.now());

        Registration saved = registrationRepository.save(registration);
        if (notificationService != null) {
            try { notificationService.sendBookingConfirmation(saved); } catch (Exception ignored) {}
        }
        return saved;
    }

    public Registration joinWaitlist(Registration registration) {
        if (registration.getEventId() == null) {
            throw new IllegalArgumentException("Event ID is required");
        }

        Event event = lockEventOrFind(registration.getEventId());

        if (event.isPast()) {
            throw new BusinessConflictException("Cannot join waitlist for an event that has already ended.");
        }

        String normalizedEmail = registration.getEmail() != null ? registration.getEmail().trim().toLowerCase() : "";
        registration.setEmail(normalizedEmail);

        boolean alreadyActive = registrationRepository.existsActiveRegistration(
                event.getId(),
                normalizedEmail
        );

        if (alreadyActive) {
            throw new BusinessConflictException(
                    "You already have an active registration or waitlist entry with email: " + normalizedEmail
            );
        }

        registration.setEvent(event);
        registration.setTickets(1);
        registration.setStatus("WAITLISTED");
        registration.setPaymentAmount(0.0);
        registration.setPaymentId(null);
        registration.setRegisteredAt(LocalDateTime.now());

        long count = registrationRepository.countByEventIdAndStatus(event.getId(), "WAITLISTED");
        registration.setWaitlistPosition((int) count + 1);
        registration.setToken(generateUniqueToken(registration));

        return registrationRepository.save(registration);
    }

    @Transactional(readOnly = true)
    public List<Registration> getAllRegistrations() {
        return registrationRepository.findAll();
    }

    @Transactional(readOnly = true)
    public List<Registration> getRegistrationsByEvent(Long eventId) {
        return registrationRepository.findByEventId(eventId);
    }

    @Transactional(readOnly = true)
    public List<Registration> getRegistrationsByEmail(String email) {
        if (email == null || email.isBlank()) {
            return List.of();
        }
        return registrationRepository.findByEmailIgnoreCaseOrderByRegisteredAtDesc(email.trim());
    }

    @Transactional(readOnly = true)
    public Registration getRegistrationById(Long id) {
        return registrationRepository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("Registration not found with ID: " + id));
    }

    @Transactional(readOnly = true)
    public Registration getRegistrationByToken(String token) {
        if (token == null || token.isBlank()) {
            throw new IllegalArgumentException("Token cannot be blank");
        }
        return registrationRepository.findByToken(token.trim().toUpperCase())
                .orElseGet(() -> registrationRepository.findByToken(token.trim())
                        .orElseThrow(() -> new ResourceNotFoundException("No admission pass found for code: " + token)));
    }

    private void lockEventIfPresent(Long eventId) {
        if (eventId != null) {
            eventRepository.findByIdForUpdate(eventId);
        }
    }

    public void cancelRegistration(Long id, String email) {
        if (email == null || email.trim().isBlank()) {
            throw new SecurityException("Unauthorized: Valid student email address is required to release this pass.");
        }
        Registration reg = getRegistrationById(id);
        if (!reg.getEmail().trim().equalsIgnoreCase(email.trim())) {
            throw new SecurityException("Unauthorized: Provided email address does not match this registration record.");
        }
        if ("CANCELLED".equalsIgnoreCase(reg.getStatus())) {
            return;
        }
        lockEventIfPresent(reg.getEventId());
        reg.setStatus("CANCELLED");
        registrationRepository.save(reg);

        promoteNextWaitlisted(reg.getEventId());
    }

    public void adminCancelRegistration(Long id) {
        Registration reg = getRegistrationById(id);
        if ("CANCELLED".equalsIgnoreCase(reg.getStatus())) {
            return;
        }
        lockEventIfPresent(reg.getEventId());
        reg.setStatus("CANCELLED");
        registrationRepository.save(reg);

        promoteNextWaitlisted(reg.getEventId());
    }

    public Registration promoteNextWaitlisted(Long eventId) {
        if (eventId == null) return null;
        var opt = registrationRepository.findFirstByEventIdAndStatusOrderByIdAsc(eventId, "WAITLISTED");
        if (opt.isPresent()) {
            Registration next = opt.get();
            next.setStatus("CONFIRMED");
            next.setWaitlistPosition(null);
            if (next.getToken() == null || next.getToken().isBlank()) {
                next.setToken(generateUniqueToken(next));
            }
            Registration promoted = registrationRepository.save(next);

            List<Registration> remainingWaitlist = registrationRepository.findByEventIdAndStatusOrderByIdAsc(eventId, "WAITLISTED");
            if (remainingWaitlist != null) {
                int pos = 1;
                for (Registration rem : remainingWaitlist) {
                    rem.setWaitlistPosition(pos++);
                    registrationRepository.save(rem);
                }
            }

            if (notificationService != null) {
                try { notificationService.sendWaitlistPromotionAlert(promoted); } catch (Exception ignored) {}
            }
            return promoted;
        }
        return null;
    }

    public Registration checkInStudent(String token) {
        Registration reg = getRegistrationByToken(token);

        if ("CHECKED_IN".equalsIgnoreCase(reg.getStatus())) {
            DateTimeFormatter formatter = DateTimeFormatter.ofPattern("hh:mm a, MMM dd");
            String timeStr = reg.getCheckedInAt() != null ? reg.getCheckedInAt().format(formatter) : "earlier";
            throw new BusinessConflictException("Duplicate Entry! Attendee " + reg.getStudentName() +
                    " was already checked in at " + timeStr);
        }

        if ("CANCELLED".equalsIgnoreCase(reg.getStatus())) {
            throw new BusinessConflictException("Entry Denied: This ticket registration was cancelled.");
        }

        if ("WAITLISTED".equalsIgnoreCase(reg.getStatus())) {
            throw new BusinessConflictException("Entry Denied: Attendee is currently on the waitlist (Position #" +
                    reg.getWaitlistPosition() + ") and does not have an active confirmed seat.");
        }

        reg.setStatus("CHECKED_IN");
        reg.setCheckedInAt(LocalDateTime.now());
        Registration checkedIn = registrationRepository.save(reg);
        if (notificationService != null) {
            try { notificationService.sendCheckInWelcome(checkedIn); } catch (Exception ignored) {}
        }
        return checkedIn;
    }

    @Transactional(readOnly = true)
    public List<Registration> getCheckedInHistory(Long eventId) {
        if (eventId != null && eventId > 0) {
            return registrationRepository.findByEventIdAndStatusOrderByCheckedInAtDesc(eventId, "CHECKED_IN");
        }
        return registrationRepository.findByStatusOrderByCheckedInAtDesc("CHECKED_IN");
    }

    public Registration toggleCheckIn(Long registrationId) {
        Registration reg = getRegistrationById(registrationId);
        if ("CHECKED_IN".equalsIgnoreCase(reg.getStatus())) {
            reg.setStatus("CONFIRMED");
            reg.setCheckedInAt(null);
        } else if ("CONFIRMED".equalsIgnoreCase(reg.getStatus())) {
            reg.setStatus("CHECKED_IN");
            reg.setCheckedInAt(LocalDateTime.now());
        }
        return registrationRepository.save(reg);
    }

    public void deleteRegistration(Long id) {
        registrationRepository.deleteById(id);
    }

    @Transactional(readOnly = true)
    public long getRegistrationCount(Long eventId) {
        return registrationRepository.countByEventIdAndStatus(eventId, "CONFIRMED")
                + registrationRepository.countByEventIdAndStatus(eventId, "CHECKED_IN");
    }

    @Transactional(readOnly = true)
    public long getTotalTickets(Long eventId) {
        Long sum = registrationRepository.sumTicketsByEventId(eventId);
        return sum != null ? sum : 0L;
    }

    @Transactional(readOnly = true)
    public String generateCsvForEvent(Long eventId) {
        Event event = eventRepository.findById(eventId)
                .orElseThrow(() -> new ResourceNotFoundException("Event not found with ID: " + eventId));

        List<Registration> registrations = registrationRepository.findByEventId(eventId);

        StringBuilder csv = new StringBuilder();
        csv.append("ID,Student Name,Email,Department,Tickets,Status,Registered At,Event Title,Event Date\n");

        DateTimeFormatter formatter = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss");

        for (Registration r : registrations) {
            String registeredDate = r.getRegisteredAt() != null ? r.getRegisteredAt().format(formatter) : "N/A";
            csv.append(r.getId()).append(",")
                    .append(escapeCsv(r.getStudentName())).append(",")
                    .append(escapeCsv(r.getEmail())).append(",")
                    .append(escapeCsv(r.getDepartment())).append(",")
                    .append(r.getTickets()).append(",")
                    .append(r.getStatus() != null ? r.getStatus() : "CONFIRMED").append(",")
                    .append(escapeCsv(registeredDate)).append(",")
                    .append(escapeCsv(event.getTitle())).append(",")
                    .append(event.getDate()).append("\n");
        }

        return csv.toString();
    }

    private String escapeCsv(String value) {
        if (value == null) return "";
        String sanitized = value;
        if (!sanitized.isEmpty()) {
            char firstChar = sanitized.charAt(0);
            if (firstChar == '=' || firstChar == '+' || firstChar == '-' || firstChar == '@' || firstChar == '\t' || firstChar == '\r') {
                sanitized = "'" + sanitized;
            }
        }
        if (sanitized.contains(",") || sanitized.contains("\"") || sanitized.contains("\n") || sanitized.contains("\r")) {
            return "\"" + sanitized.replace("\"", "\"\"") + "\"";
        }
        return sanitized;
    }

    public BulkUploadResult bulkRegisterFromCsv(Long eventId, InputStream inputStream) {
        if (eventId == null) throw new IllegalArgumentException("Event ID is required");
        Event event = lockEventOrFind(eventId);

        if (event.isPast()) {
            throw new BusinessConflictException("Cannot enroll students into a past event.");
        }

        BulkUploadResult result = new BulkUploadResult();
        Long totalBooked = registrationRepository.sumTicketsByEventId(event.getId());
        long bookedCount = totalBooked != null ? totalBooked : 0L;

        try (BufferedReader reader = new BufferedReader(new InputStreamReader(inputStream, StandardCharsets.UTF_8))) {
            String line;
            boolean isFirstLine = true;
            int lineNumber = 0;

            while ((line = reader.readLine()) != null) {
                lineNumber++;
                line = line.trim();
                if (line.isEmpty()) continue;

                if (isFirstLine) {
                    isFirstLine = false;
                    String lower = line.toLowerCase();
                    if (lower.contains("name") || lower.contains("email") || lower.contains("department")) {
                        continue;
                    }
                }

                if (result.getTotalProcessed() >= MAX_CSV_ROWS) {
                    result.setErrorCount(result.getErrorCount() + 1);
                    result.getErrorMessages().add("CSV row limit (" + MAX_CSV_ROWS + ") exceeded.");
                    break;
                }

                result.setTotalProcessed(result.getTotalProcessed() + 1);

                List<String> parts = parseCsvLine(line);
                if (parts.size() < 2) {
                    result.setErrorCount(result.getErrorCount() + 1);
                    result.getErrorMessages().add("Line " + lineNumber + ": Insufficient columns (must provide at least name, email).");
                    continue;
                }

                String name = parts.get(0).trim();
                String email = parts.get(1).trim().toLowerCase();
                String dept = parts.size() > 2 ? parts.get(2).trim() : event.getDepartment();

                if (name.isBlank() || email.isBlank()) {
                    result.setErrorCount(result.getErrorCount() + 1);
                    result.getErrorMessages().add("Line " + lineNumber + ": Name or email cannot be empty.");
                    continue;
                }

                if (!email.contains("@") || !email.contains(".")) {
                    result.setErrorCount(result.getErrorCount() + 1);
                    result.getErrorMessages().add("Line " + lineNumber + " (" + email + "): Invalid email format.");
                    continue;
                }

                if (registrationRepository.existsActiveRegistration(event.getId(), email)) {
                    result.setDuplicateCount(result.getDuplicateCount() + 1);
                    continue;
                }

                if (bookedCount + 1 > event.getCapacity()) {
                    result.setErrorCount(result.getErrorCount() + 1);
                    result.getErrorMessages().add("Event reached max venue capacity (" + event.getCapacity() + " seats). Stopped enrollment at line " + lineNumber + ".");
                    break;
                }

                Registration reg = new Registration();
                reg.setEventId(event.getId());
                reg.setEvent(event);
                reg.setStudentName(name);
                reg.setEmail(email);
                reg.setDepartment(dept.isBlank() ? event.getDepartment() : dept);
                reg.setTickets(1);
                reg.setStatus("CONFIRMED");
                reg.setRegisteredAt(LocalDateTime.now());
                reg.setToken(generateUniqueToken(reg));
                reg.setPaymentAmount(Boolean.TRUE.equals(event.isPaid()) ? event.getPrice() : 0.0);

                Registration saved = registrationRepository.save(reg);
                bookedCount++;
                result.setSuccessCount(result.getSuccessCount() + 1);

                if (notificationService != null) {
                    try { notificationService.sendBookingConfirmation(saved); } catch (Exception ignored) {}
                }
            }
        } catch (java.io.IOException e) {
            throw new RuntimeException("Failed to read CSV stream: " + e.getMessage(), e);
        }

        return result;
    }

    /**
     * RFC-4180 compliant single-line CSV parser supporting quoted commas and escaped double quotes.
     */
    List<String> parseCsvLine(String line) {
        List<String> fields = new ArrayList<>();
        StringBuilder current = new StringBuilder();
        boolean inQuotes = false;
        for (int i = 0; i < line.length(); i++) {
            char c = line.charAt(i);
            if (c == '"') {
                if (inQuotes && i + 1 < line.length() && line.charAt(i + 1) == '"') {
                    current.append('"');
                    i++;
                } else {
                    inQuotes = !inQuotes;
                }
            } else if (c == ',' && !inQuotes) {
                fields.add(current.toString());
                current.setLength(0);
            } else {
                current.append(c);
            }
        }
        fields.add(current.toString());
        return fields;
    }

    public static class BulkUploadResult {
        private int totalProcessed;
        private int successCount;
        private int duplicateCount;
        private int errorCount;
        private final List<String> errorMessages = new ArrayList<>();

        public int getTotalProcessed() { return totalProcessed; }
        public void setTotalProcessed(int totalProcessed) { this.totalProcessed = totalProcessed; }
        public int getSuccessCount() { return successCount; }
        public void setSuccessCount(int successCount) { this.successCount = successCount; }
        public int getDuplicateCount() { return duplicateCount; }
        public void setDuplicateCount(int duplicateCount) { this.duplicateCount = duplicateCount; }
        public int getErrorCount() { return errorCount; }
        public void setErrorCount(int errorCount) { this.errorCount = errorCount; }
        public List<String> getErrorMessages() { return errorMessages; }
    }
}
