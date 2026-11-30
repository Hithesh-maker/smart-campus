package com.campus.smartcampus.controller;

import com.campus.smartcampus.config.CampusSecurityService;
import com.campus.smartcampus.dto.TeamRegistrationForm;
import com.campus.smartcampus.entity.Event;
import com.campus.smartcampus.entity.Registration;
import com.campus.smartcampus.entity.Team;
import com.campus.smartcampus.entity.TeamMember;
import com.campus.smartcampus.entity.User;
import com.campus.smartcampus.service.EventService;
import com.campus.smartcampus.service.QrCodeService;
import com.campus.smartcampus.service.RegistrationService;
import com.campus.smartcampus.service.TeamService;
import com.campus.smartcampus.service.UserService;
import jakarta.validation.Valid;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.validation.BindingResult;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;
import org.springframework.web.server.ResponseStatusException;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

import java.nio.charset.StandardCharsets;
import java.util.List;

@Controller
public class RegistrationController {

    private final RegistrationService registrationService;
    private final EventService eventService;
    private final QrCodeService qrCodeService;
    private final CampusSecurityService campusSecurityService;
    private final TeamService teamService;
    private final UserService userService;

    public RegistrationController(
            RegistrationService registrationService,
            EventService eventService,
            QrCodeService qrCodeService,
            CampusSecurityService campusSecurityService,
            TeamService teamService,
            UserService userService) {

        this.registrationService = registrationService;
        this.eventService = eventService;
        this.qrCodeService = qrCodeService;
        this.campusSecurityService = campusSecurityService;
        this.teamService = teamService;
        this.userService = userService;
    }

    @GetMapping("/events/{eventId}/register")
    public String registrationForm(
            @PathVariable Long eventId,
            Model model,
            RedirectAttributes redirectAttributes) {

        Event event = eventService.getEventById(eventId);
        if (event.isPast()) {
            redirectAttributes.addFlashAttribute("errorMessage", "This event has already taken place. Registration is closed.");
            return "redirect:/events/" + eventId;
        }
        if (event.isTeamEvent()) {
            return "redirect:/events/" + eventId + "/register/team";
        }

        Registration registration = new Registration();
        registration.setEventId(eventId);
        registration.setTickets(1);

        userService.getCurrentUser().ifPresent(student -> {
            registration.setStudentName(student.getFullName());
            registration.setEmail(student.getEmail());
            registration.setDepartment(student.getDepartment());
        });

        model.addAttribute("event", event);
        model.addAttribute("availableSeats", event.getAvailableSeats());
        model.addAttribute("registration", registration);
        model.addAttribute("isWaitlist", event.isSoldOut());

        return "registration";
    }

    @PostMapping("/events/register")
    public String register(
            @Valid @ModelAttribute("registration") Registration registration,
            BindingResult result,
            @RequestParam(required = false) String paymentMethod,
            Model model) {

        Authentication auth = SecurityContextHolder.getContext().getAuthentication();
        Event event = eventService.getEventById(registration.getEventId());
        model.addAttribute("event", event);
        model.addAttribute("availableSeats", event.getAvailableSeats());
        model.addAttribute("isWaitlist", false);

        User currentUser = userService.getCurrentUser()
                .orElseThrow(() -> new AccessDeniedException("Authentication required to register for events."));

        boolean isStaff = campusSecurityService.isAdmin(auth) || campusSecurityService.isCoordinator(auth);
        if (isStaff && !campusSecurityService.canManageEvent(auth, event)) {
            throw new AccessDeniedException("Access Denied: Coordinators cannot enroll attendees into another department's event.");
        }
        if (!isStaff) {
            // Students may only register under their own verified account email
            registration.setEmail(currentUser.getEmail());
        }

        // Never trust client-supplied security tokens, payment amounts, IDs, or status
        registration.setId(null);
        registration.setToken(null);
        registration.setStatus(null);
        registration.setPaymentId(null);
        registration.setPaymentAmount(null);

        if (result.hasErrors()) {
            return "registration";
        }

        try {
            Registration saved = registrationService.registerStudent(registration);
            String qrBase64 = qrCodeService.generateQrCodeBase64(saved.getToken(), 200, 200);

            model.addAttribute("message", "Registration successful! Here is your official campus pass.");
            model.addAttribute("registered", saved);
            model.addAttribute("event", event);
            model.addAttribute("qrCodeBase64", qrBase64);
            model.addAttribute("googleCalendarUrl", buildGoogleCalendarUrl(event));

            return "registration-success";

        } catch (RuntimeException ex) {
            model.addAttribute("error", ex.getMessage());
            return "registration";
        }
    }

    @PostMapping("/events/waitlist")
    public String joinWaitlist(
            @Valid @ModelAttribute("registration") Registration registration,
            BindingResult result,
            Model model,
            RedirectAttributes redirectAttributes) {

        Authentication auth = SecurityContextHolder.getContext().getAuthentication();
        Event event = eventService.getEventById(registration.getEventId());
        model.addAttribute("event", event);

        User currentUser = userService.getCurrentUser()
                .orElseThrow(() -> new AccessDeniedException("Authentication required to join the waitlist."));
        boolean isStaff = campusSecurityService.isAdmin(auth) || campusSecurityService.isCoordinator(auth);
        if (!isStaff) {
            registration.setEmail(currentUser.getEmail());
        }
        registration.setId(null);
        registration.setToken(null);
        registration.setStatus(null);

        if (result.hasFieldErrors("studentName") || result.hasFieldErrors("email") || result.hasFieldErrors("department")) {
            model.addAttribute("isWaitlist", true);
            return "registration";
        }

        try {
            Registration saved = registrationService.joinWaitlist(registration);
            redirectAttributes.addFlashAttribute("successMessage",
                    "You are now on the waitlist (Queue Position #" + saved.getWaitlistPosition() +
                    ")! If any attendee cancels, you will be automatically promoted.");
            return "redirect:/my-registrations";
        } catch (RuntimeException ex) {
            model.addAttribute("error", ex.getMessage());
            model.addAttribute("isWaitlist", true);
            return "registration";
        }
    }

    private String buildGoogleCalendarUrl(Event event) {
        if (event == null || event.getDate() == null) return "#";
        try {
            var startDt = java.time.LocalDateTime.of(event.getDate(),
                    event.getTime() != null ? event.getTime() : java.time.LocalTime.of(9, 0));
            var endDt = startDt.plusHours(2);
            var dtf = java.time.format.DateTimeFormatter.ofPattern("yyyyMMdd'T'HHmmss");
            String dates = startDt.format(dtf) + "/" + endDt.format(dtf);

            return "https://calendar.google.com/calendar/render?action=TEMPLATE" +
                    "&text=" + java.net.URLEncoder.encode(event.getTitle(), StandardCharsets.UTF_8) +
                    "&dates=" + dates +
                    "&details=" + java.net.URLEncoder.encode(event.getDescription() != null ? event.getDescription() : "", StandardCharsets.UTF_8) +
                    "&location=" + java.net.URLEncoder.encode(event.getVenue() + " - " + event.getBuildingBlock(), StandardCharsets.UTF_8);
        } catch (Exception e) {
            return "#";
        }
    }

    @GetMapping("/my-registrations")
    public String myRegistrations(
            @RequestParam(required = false) String email,
            jakarta.servlet.http.HttpServletRequest request,
            Model model) {
        if (request != null) {
            request.getSession(true);
        }

        Authentication auth = SecurityContextHolder.getContext().getAuthentication();
        User currentUser = userService.getCurrentUser()
                .orElseThrow(() -> new AccessDeniedException("Authentication required to view registrations."));

        boolean isAdmin = campusSecurityService.isAdmin(auth);
        boolean isCoordinatorOnly = campusSecurityService.isCoordinator(auth) && !isAdmin;

        if (!isAdmin && !isCoordinatorOnly) {
            if (email != null && !email.isBlank()
                    && !currentUser.getEmail().trim().equalsIgnoreCase(email.trim())) {
                throw new AccessDeniedException("Access Denied: Students can only view their own registrations.");
            }
            String ownEmail = currentUser.getEmail().trim();
            List<Registration> ownList = registrationService.getRegistrationsByEmail(ownEmail);
            model.addAttribute("registrations", ownList);
            model.addAttribute("email", ownEmail);
            model.addAttribute("searched", true);
            model.addAttribute("canSearchOtherEmails", false);
            return "my-registrations";
        }

        if (isCoordinatorOnly && campusSecurityService.getUserDepartment(auth) == null) {
            throw new AccessDeniedException("Access Denied: Coordinator account has no assigned department.");
        }

        String targetEmail = (email != null && !email.isBlank()) ? email.trim() : currentUser.getEmail().trim();
        List<Registration> list = registrationService.getRegistrationsByEmail(targetEmail);
        if (isCoordinatorOnly) {
            list = list.stream()
                    .filter(r -> campusSecurityService.canAccessRegistration(auth, r))
                    .toList();
        }

        model.addAttribute("registrations", list);
        model.addAttribute("email", targetEmail);
        model.addAttribute("searched", true);
        model.addAttribute("canSearchOtherEmails", true);
        return "my-registrations";
    }

    @PostMapping("/my-registrations/cancel/{id}")
    public String cancelStudentRegistration(
            @PathVariable Long id,
            RedirectAttributes redirectAttributes) {

        Authentication auth = SecurityContextHolder.getContext().getAuthentication();
        Registration reg = registrationService.getRegistrationById(id);

        if (!campusSecurityService.canAccessRegistration(auth, reg)) {
            throw new AccessDeniedException("Access Denied: You can only cancel your own registrations.");
        }

        try {
            if (campusSecurityService.isAdmin(auth) || campusSecurityService.isCoordinator(auth)) {
                registrationService.adminCancelRegistration(id);
            } else {
                registrationService.cancelRegistration(id, reg.getEmail());
            }
            redirectAttributes.addFlashAttribute("successMessage", "Registration cancelled successfully. Your seat has been released.");
        } catch (RuntimeException ex) {
            redirectAttributes.addFlashAttribute("errorMessage", ex.getMessage());
        }

        return "redirect:/my-registrations";
    }

    @PostMapping("/admin/events/{eventId}/registrations/delete/{registrationId}")
    @PreAuthorize("hasAnyRole('ADMIN', 'SUPER_ADMIN', 'COORDINATOR')")
    public String adminCancelRegistration(
            @PathVariable Long eventId,
            @PathVariable Long registrationId,
            RedirectAttributes redirectAttributes) {

        Authentication auth = SecurityContextHolder.getContext().getAuthentication();
        Event event = eventService.getEventById(eventId);
        if (!campusSecurityService.canManageEvent(auth, event)) {
            throw new AccessDeniedException(
                    "Access Denied: You cannot modify registrations for an event from another department (" + event.getDepartment() + ").");
        }

        Registration reg = registrationService.getRegistrationById(registrationId);
        if (!eventId.equals(reg.getEventId())) {
            throw new AccessDeniedException("Access Denied: Registration does not belong to the specified event.");
        }

        try {
            registrationService.adminCancelRegistration(registrationId);
            redirectAttributes.addFlashAttribute("successMessage", "Attendee registration cancelled.");
        } catch (RuntimeException ex) {
            redirectAttributes.addFlashAttribute("errorMessage", ex.getMessage());
        }

        return "redirect:/admin/events/" + eventId + "/registrations";
    }

    @GetMapping("/admin/events/{id}/export-csv")
    @PreAuthorize("hasAnyRole('ADMIN', 'SUPER_ADMIN', 'COORDINATOR')")
    public ResponseEntity<byte[]> exportAttendeesCsv(@PathVariable Long id) {
        Authentication auth = SecurityContextHolder.getContext().getAuthentication();
        Event event = eventService.getEventById(id);
        if (!campusSecurityService.canManageEvent(auth, event)) {
            throw new AccessDeniedException(
                    "Access Denied: You cannot export registrations for an event from another department (" + event.getDepartment() + ").");
        }

        String csvData = registrationService.generateCsvForEvent(id);
        byte[] output = csvData.getBytes(StandardCharsets.UTF_8);
        String filename = "attendees-event-" + id + ".csv";

        return ResponseEntity.ok()
                .header(HttpHeaders.CONTENT_DISPOSITION, "attachment; filename=\"" + filename + "\"")
                .contentType(MediaType.parseMediaType("text/csv"))
                .body(output);
    }

    @PostMapping("/admin/events/{eventId}/registrations/bulk-upload")
    @PreAuthorize("hasAnyRole('ADMIN', 'SUPER_ADMIN', 'COORDINATOR')")
    public String bulkUploadCsv(
            @PathVariable Long eventId,
            @RequestParam("file") MultipartFile file,
            RedirectAttributes redirectAttributes) {

        Authentication auth = SecurityContextHolder.getContext().getAuthentication();
        Event event = eventService.getEventById(eventId);
        if (!campusSecurityService.canManageEvent(auth, event)) {
            throw new AccessDeniedException(
                    "Access Denied: You cannot bulk enroll attendees for an event from another department (" + event.getDepartment() + ").");
        }

        if (file.isEmpty()) {
            redirectAttributes.addFlashAttribute("errorMessage", "Please select a valid non-empty CSV file.");
            return "redirect:/admin/events/" + eventId + "/registrations";
        }

        try {
            RegistrationService.BulkUploadResult result = registrationService.bulkRegisterFromCsv(eventId, file.getInputStream());
            redirectAttributes.addFlashAttribute("successMessage",
                    "Bulk enrollment complete: " + result.getSuccessCount() + " students registered successfully ("
                            + result.getDuplicateCount() + " duplicates skipped).");
        } catch (Exception e) {
            redirectAttributes.addFlashAttribute("errorMessage", "Bulk upload failed: " + e.getMessage());
        }

        return "redirect:/admin/events/" + eventId + "/registrations";
    }

    @GetMapping("/events/{eventId}/register/team")
    public String teamRegistrationForm(
            @PathVariable Long eventId,
            Model model,
            RedirectAttributes redirectAttributes) {

        Event event = eventService.getEventById(eventId);

        if (event.isPast()) {
            redirectAttributes.addFlashAttribute("errorMessage", "This event has already taken place. Team registration is closed.");
            return "redirect:/events/" + eventId;
        }
        if (event.isSoldOut()) {
            redirectAttributes.addFlashAttribute("errorMessage", "This event has reached maximum capacity.");
            return "redirect:/events/" + eventId;
        }
        if (!event.isTeamEvent()) {
            return "redirect:/events/" + eventId + "/register";
        }

        TeamRegistrationForm form = new TeamRegistrationForm();
        form.setEventId(eventId);
        userService.getCurrentUser().ifPresent(student -> {
            form.setLeaderName(student.getFullName());
            form.setLeaderEmail(student.getEmail());
            form.setLeaderDepartment(student.getDepartment());
        });
        form.getMembers().add(new TeamRegistrationForm.MemberEntry("", "", ""));
        form.getMembers().add(new TeamRegistrationForm.MemberEntry("", "", ""));
        form.getMembers().add(new TeamRegistrationForm.MemberEntry("", "", ""));

        model.addAttribute("event", event);
        model.addAttribute("teamForm", form);
        return "team-registration";
    }

    @PostMapping("/events/{eventId}/register/team")
    public String processTeamRegistration(
            @PathVariable Long eventId,
            @Valid @ModelAttribute("teamForm") TeamRegistrationForm teamForm,
            BindingResult result,
            Model model) {

        Authentication auth = SecurityContextHolder.getContext().getAuthentication();
        Event event = eventService.getEventById(eventId);
        teamForm.setEventId(eventId);
        teamForm.setPaymentId(null); // Ignore client-supplied payment tokens

        User currentUser = userService.getCurrentUser()
                .orElseThrow(() -> new AccessDeniedException("Authentication required to register a team."));

        boolean isStaff = campusSecurityService.isAdmin(auth) || campusSecurityService.isCoordinator(auth);
        if (isStaff && !campusSecurityService.canManageEvent(auth, event)) {
            throw new AccessDeniedException("Access Denied: Coordinators cannot register teams for another department's event.");
        }
        if (!isStaff) {
            teamForm.setLeaderEmail(currentUser.getEmail());
        }

        if (result.hasErrors()) {
            model.addAttribute("event", event);
            return "team-registration";
        }

        try {
            Team team = teamService.registerTeam(teamForm);
            return "redirect:/registration/team-success/" + team.getTeamCode();
        } catch (Exception ex) {
            model.addAttribute("event", event);
            model.addAttribute("errorMessage", ex.getMessage());
            return "team-registration";
        }
    }

    @GetMapping("/registration/team-success/{teamCode}")
    public String teamRegistrationSuccess(
            @PathVariable String teamCode,
            Model model) {

        Team team = teamService.getTeamByCode(teamCode)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Team not found with code: " + teamCode));

        Authentication auth = SecurityContextHolder.getContext().getAuthentication();
        List<TeamMember> members = teamService.getTeamMembers(team.getId());

        boolean authorized = campusSecurityService.canManageEvent(auth, team.getEvent());
        if (!authorized) {
            String currentEmail = userService.getCurrentUser()
                    .map(User::getEmail)
                    .map(String::trim)
                    .orElse("");
            authorized = !currentEmail.isBlank() && (
                    currentEmail.equalsIgnoreCase(team.getLeadEmail().trim())
                    || members.stream().anyMatch(m -> m.getEmail() != null && currentEmail.equalsIgnoreCase(m.getEmail().trim())));
        }
        if (!authorized) {
            throw new AccessDeniedException("Access Denied: You are not authorized to view this team's pass roster.");
        }

        model.addAttribute("team", team);
        model.addAttribute("event", team.getEvent());
        model.addAttribute("members", members);
        return "team-registration-success";
    }
}
