package com.campus.smartcampus.controller;

import com.campus.smartcampus.config.CampusSecurityService;
import com.campus.smartcampus.entity.Event;
import com.campus.smartcampus.entity.Registration;
import com.campus.smartcampus.service.CertificateService;
import com.campus.smartcampus.service.EventService;
import com.campus.smartcampus.service.PdfTicketService;
import com.campus.smartcampus.service.RegistrationService;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Controller;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.server.ResponseStatusException;

import java.nio.charset.StandardCharsets;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;

@Controller
public class TicketActionController {

    private final RegistrationService registrationService;
    private final PdfTicketService pdfTicketService;
    private final EventService eventService;
    private final CertificateService certificateService;
    private final CampusSecurityService campusSecurityService;

    @Autowired
    public TicketActionController(
            RegistrationService registrationService,
            PdfTicketService pdfTicketService,
            EventService eventService,
            CertificateService certificateService,
            CampusSecurityService campusSecurityService) {
        this.registrationService = registrationService;
        this.pdfTicketService = pdfTicketService;
        this.eventService = eventService;
        this.certificateService = certificateService;
        this.campusSecurityService = campusSecurityService;
    }

    @GetMapping("/registrations/pass/{token}/pdf")
    public ResponseEntity<byte[]> downloadTicketPdfByToken(@PathVariable String token) {
        Registration registration = findByTokenOr404(token);
        enforceRegistrationAccess(registration);
        return buildTicketPdfResponse(registration);
    }

    @GetMapping("/registrations/pass/{token}/badge")
    public ResponseEntity<byte[]> downloadBadgePdfByToken(@PathVariable String token) {
        Registration registration = findByTokenOr404(token);
        enforceRegistrationAccess(registration);
        return buildBadgePdfResponse(registration);
    }

    @GetMapping("/registrations/{id}/pdf")
    public ResponseEntity<byte[]> downloadTicketPdf(@PathVariable Long id) {
        Registration registration = findByIdOr404(id);
        enforceRegistrationAccess(registration);
        return buildTicketPdfResponse(registration);
    }

    @GetMapping("/registrations/{id}/certificate")
    public ResponseEntity<byte[]> downloadCertificatePdf(@PathVariable Long id) {
        Registration registration = findByIdOr404(id);
        enforceRegistrationAccess(registration);

        if (!registration.canDownloadCertificate()) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST,
                    "E-Certificate is available only after attending the event or after the event concludes.");
        }

        com.campus.smartcampus.entity.Certificate cert = certificateService.getOrCreateCertificate(registration);
        byte[] pdfBytes = pdfTicketService.generateCertificatePdf(registration, cert);
        String filename = "certificate-participation-" + id + ".pdf";

        return ResponseEntity.ok()
                .header(HttpHeaders.CONTENT_DISPOSITION, "inline; filename=\"" + filename + "\"")
                .contentType(MediaType.APPLICATION_PDF)
                .body(pdfBytes);
    }

    @GetMapping("/registrations/{id}/badge")
    public ResponseEntity<byte[]> downloadBadgePdf(@PathVariable Long id) {
        Registration registration = findByIdOr404(id);
        enforceRegistrationAccess(registration);
        return buildBadgePdfResponse(registration);
    }

    private Registration findByIdOr404(Long id) {
        try {
            return registrationService.getRegistrationById(id);
        } catch (RuntimeException ex) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND, "Registration not found with ID: " + id);
        }
    }

    private Registration findByTokenOr404(String token) {
        try {
            return registrationService.getRegistrationByToken(token);
        } catch (RuntimeException ex) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND, "Admission pass not found for token.");
        }
    }

    private void enforceRegistrationAccess(Registration registration) {
        Authentication auth = SecurityContextHolder.getContext().getAuthentication();
        if (!campusSecurityService.canAccessRegistration(auth, registration)) {
            throw new AccessDeniedException("Access Denied: You are not authorized to access this registration pass or credential.");
        }
    }

    private ResponseEntity<byte[]> buildTicketPdfResponse(Registration registration) {
        byte[] pdfBytes = pdfTicketService.generateTicketPdf(registration);
        String token = registration.getToken() != null ? registration.getToken() : String.valueOf(registration.getId());
        String filename = "admission-pass-" + token + ".pdf";

        return ResponseEntity.ok()
                .header(HttpHeaders.CONTENT_DISPOSITION, "inline; filename=\"" + filename + "\"")
                .contentType(MediaType.APPLICATION_PDF)
                .body(pdfBytes);
    }

    private ResponseEntity<byte[]> buildBadgePdfResponse(Registration registration) {
        byte[] pdfBytes = pdfTicketService.generateConferenceBadge(registration);
        String token = registration.getToken() != null ? registration.getToken() : String.valueOf(registration.getId());
        String filename = "conference-badge-" + token + ".pdf";

        return ResponseEntity.ok()
                .header(HttpHeaders.CONTENT_DISPOSITION, "inline; filename=\"" + filename + "\"")
                .contentType(MediaType.APPLICATION_PDF)
                .body(pdfBytes);
    }

    @GetMapping("/events/{id}/calendar.ics")
    public ResponseEntity<byte[]> downloadCalendarIcs(@PathVariable Long id) {
        Event event;
        try {
            event = eventService.getEventById(id);
        } catch (RuntimeException ex) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND, "Event not found with ID: " + id);
        }

        LocalDateTime startDt = LocalDateTime.of(
                event.getDate() != null ? event.getDate() : LocalDate.now(),
                event.getTime() != null ? event.getTime() : java.time.LocalTime.of(9, 0));
        LocalDateTime endDt = startDt.plusHours(2);

        DateTimeFormatter dtFormatter = DateTimeFormatter.ofPattern("yyyyMMdd'T'HHmmss");
        DateTimeFormatter utcFormatter = DateTimeFormatter.ofPattern("yyyyMMdd'T'HHmmss'Z'");

        String startStr = startDt.format(dtFormatter);
        String endStr = endDt.format(dtFormatter);
        String nowStr = LocalDateTime.now().format(utcFormatter);

        String title = escapeIcs(event.getTitle());
        String description = escapeIcs(event.getDescription() + " (Department: " + event.getDepartment() + ")");
        String location = escapeIcs(event.getVenue() + " - " + event.getBuildingBlock());

        String icsContent = "BEGIN:VCALENDAR\r\n" +
                "VERSION:2.0\r\n" +
                "PRODID:-//Educare University//Smart Campus Events//EN\r\n" +
                "CALSCALE:GREGORIAN\r\n" +
                "METHOD:PUBLISH\r\n" +
                "BEGIN:VEVENT\r\n" +
                "UID:smartcampus-event-" + event.getId() + "@educare.edu\r\n" +
                "DTSTAMP:" + nowStr + "\r\n" +
                "DTSTART:" + startStr + "\r\n" +
                "DTEND:" + endStr + "\r\n" +
                "SUMMARY:" + title + "\r\n" +
                "DESCRIPTION:" + description + "\r\n" +
                "LOCATION:" + location + "\r\n" +
                "STATUS:CONFIRMED\r\n" +
                "END:VEVENT\r\n" +
                "END:VCALENDAR\r\n";

        byte[] icsBytes = icsContent.getBytes(StandardCharsets.UTF_8);
        String filename = "event-" + id + ".ics";

        return ResponseEntity.ok()
                .header(HttpHeaders.CONTENT_DISPOSITION, "attachment; filename=\"" + filename + "\"")
                .contentType(MediaType.parseMediaType("text/calendar; charset=utf-8"))
                .body(icsBytes);
    }

    private String escapeIcs(String text) {
        if (text == null) return "";
        return text.replace("\\", "\\\\")
                   .replace(";", "\\;")
                   .replace(",", "\\,")
                   .replace("\n", "\\n")
                   .replace("\r", "");
    }
}
