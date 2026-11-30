package com.campus.smartcampus.controller;

import com.campus.smartcampus.config.CampusSecurityService;
import com.campus.smartcampus.entity.Event;
import com.campus.smartcampus.service.EventService;
import com.campus.smartcampus.service.EventSessionService;
import com.campus.smartcampus.service.RegistrationService;
import jakarta.validation.Valid;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.validation.BindingResult;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

import java.time.LocalDate;
import java.util.List;

@Controller
public class EventController {

    private final EventService eventService;
    private final RegistrationService registrationService;
    private final CampusSecurityService campusSecurityService;
    private final EventSessionService eventSessionService;

    public EventController(
            EventService eventService,
            RegistrationService registrationService,
            CampusSecurityService campusSecurityService,
            EventSessionService eventSessionService) {

        this.eventService = eventService;
        this.registrationService = registrationService;
        this.campusSecurityService = campusSecurityService;
        this.eventSessionService = eventSessionService;
    }

    @GetMapping("/")
    public String home(Model model) {
        List<Event> upcomingEvents = eventService.getUpcomingEvents();
        model.addAttribute("events", upcomingEvents);
        model.addAttribute("totalEvents", eventService.getTotalEventsCount());
        model.addAttribute("upcomingCount", upcomingEvents.size());
        model.addAttribute("totalRegistrations", eventService.getTotalRegistrationsCount());

        return "index";
    }

    @GetMapping("/events")
    public String events(
            @RequestParam(required = false) String keyword,
            @RequestParam(required = false) String department,
            @RequestParam(required = false) String type,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate date,
            Model model) {

        List<Event> events;
        if ((keyword != null && !keyword.isBlank()) ||
            (department != null && !department.isBlank()) ||
            (type != null && !type.isBlank()) ||
            date != null) {
            events = eventService.searchEvents(keyword, department, type, date);
        } else {
            events = eventService.getAllEvents();
        }

        model.addAttribute("events", events);
        model.addAttribute("keyword", keyword != null ? keyword : "");
        model.addAttribute("selectedDepartment", department != null ? department : "");
        model.addAttribute("selectedType", type != null ? type : "");
        model.addAttribute("selectedDate", date != null ? date.toString() : "");

        return "events";
    }

    @GetMapping("/events/{id}")
    public String eventDetails(
            @PathVariable Long id,
            Model model) {

        Event event = eventService.getEventById(id);
        model.addAttribute("event", event);
        model.addAttribute("availableSeats", event.getAvailableSeats());
        model.addAttribute("relatedEvents", eventService.getRelatedEvents(id));
        model.addAttribute("googleCalendarUrl", buildGoogleCalendarUrl(event));
        model.addAttribute("sessions", eventSessionService.getSessionsByEventId(id));

        return "event-details";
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
                    "&text=" + java.net.URLEncoder.encode(event.getTitle(), java.nio.charset.StandardCharsets.UTF_8) +
                    "&dates=" + dates +
                    "&details=" + java.net.URLEncoder.encode(event.getDescription() != null ? event.getDescription() : "", java.nio.charset.StandardCharsets.UTF_8) +
                    "&location=" + java.net.URLEncoder.encode(event.getVenue() + " - " + event.getBuildingBlock(), java.nio.charset.StandardCharsets.UTF_8);
        } catch (Exception e) {
            return "#";
        }
    }

    @GetMapping("/admin/events")
    @PreAuthorize("hasAnyRole('ADMIN', 'SUPER_ADMIN', 'COORDINATOR')")
    public String adminEvents(
            @RequestParam(required = false) String keyword,
            @RequestParam(required = false) String department,
            @RequestParam(required = false) String type,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate date,
            Model model) {

        Authentication auth = SecurityContextHolder.getContext().getAuthentication();
        boolean isAdmin = campusSecurityService.isAdmin(auth);
        boolean isCoordinator = campusSecurityService.isCoordinator(auth) && !isAdmin;
        String userDept = campusSecurityService.getUserDepartment(auth);

        if (isCoordinator && (userDept == null || userDept.isBlank())) {
            throw new AccessDeniedException("Access Denied: Coordinator account has no assigned department.");
        }

        List<Event> rawEvents;
        if ((keyword != null && !keyword.isBlank()) ||
            (department != null && !department.isBlank()) ||
            (type != null && !type.isBlank()) ||
            date != null) {
            rawEvents = eventService.searchEvents(keyword, isCoordinator ? userDept : department, type, date);
        } else {
            rawEvents = eventService.getAllEvents();
        }

        List<Event> events = isAdmin
                ? rawEvents
                : rawEvents.stream().filter(e -> campusSecurityService.canManageEvent(auth, e)).toList();

        model.addAttribute("events", events);
        model.addAttribute("keyword", keyword != null ? keyword : "");
        model.addAttribute("selectedDepartment", isCoordinator ? userDept : (department != null ? department : ""));
        model.addAttribute("selectedType", type != null ? type : "");
        model.addAttribute("selectedDate", date != null ? date.toString() : "");

        if (isAdmin) {
            model.addAttribute("totalEvents", eventService.getTotalEventsCount());
            model.addAttribute("upcomingEvents", eventService.getUpcomingEventsCount());
            model.addAttribute("totalRegistrations", eventService.getTotalRegistrationsCount());
            model.addAttribute("totalTickets", eventService.getTotalTicketsSold());
        } else {
            long deptUpcoming = events.stream().filter(e -> e.getDate() != null && !e.getDate().isBefore(LocalDate.now())).count();
            long deptRegCount = events.stream().mapToLong(e -> registrationService.getRegistrationCount(e.getId())).sum();
            long deptTicketCount = events.stream().mapToLong(e -> registrationService.getTotalTickets(e.getId())).sum();
            model.addAttribute("totalEvents", (long) events.size());
            model.addAttribute("upcomingEvents", deptUpcoming);
            model.addAttribute("totalRegistrations", deptRegCount);
            model.addAttribute("totalTickets", deptTicketCount);
        }

        model.addAttribute("isAdmin", isAdmin);
        model.addAttribute("isCoordinator", isCoordinator);
        model.addAttribute("userDept", userDept);
        model.addAttribute("coordinators", campusSecurityService.getAllCoordinators());
        model.addAttribute("campusSecurityService", campusSecurityService);
        model.addAttribute("currentAuth", auth);

        return "admin-events";
    }

    @GetMapping("/admin/events/{id}/registrations")
    @PreAuthorize("hasAnyRole('ADMIN', 'SUPER_ADMIN', 'COORDINATOR')")
    public String eventRegistrations(
            @PathVariable Long id,
            Model model) {

        Event event = eventService.getEventById(id);
        Authentication auth = SecurityContextHolder.getContext().getAuthentication();

        if (!campusSecurityService.canManageEvent(auth, event)) {
            throw new AccessDeniedException(
                    "Access Denied: You cannot view registrations for an event from another department (" + event.getDepartment() + ").");
        }

        model.addAttribute("event", event);
        model.addAttribute("registrations", registrationService.getRegistrationsByEvent(id));
        model.addAttribute("totalTickets", registrationService.getTotalTickets(id));
        model.addAttribute("registrationCount", registrationService.getRegistrationCount(id));

        return "admin-event-registrations";
    }

    @GetMapping("/admin/events/add")
    @PreAuthorize("hasAnyRole('ADMIN', 'SUPER_ADMIN', 'COORDINATOR')")
    public String addEventForm(Model model) {
        Authentication auth = SecurityContextHolder.getContext().getAuthentication();
        Event event = new Event();

        if (campusSecurityService.isCoordinator(auth) && !campusSecurityService.isAdmin(auth)) {
            String dept = campusSecurityService.getUserDepartment(auth);
            if (dept == null || dept.isBlank()) {
                throw new AccessDeniedException("Access Denied: Coordinator account has no assigned department.");
            }
            event.setDepartment(dept);
            model.addAttribute("isCoordinator", true);
            model.addAttribute("lockedDepartment", dept);
        } else {
            model.addAttribute("isCoordinator", false);
            model.addAttribute("lockedDepartment", null);
        }

        model.addAttribute("event", event);
        return "event-form";
    }

    @PostMapping("/admin/events/save")
    @PreAuthorize("hasAnyRole('ADMIN', 'SUPER_ADMIN', 'COORDINATOR')")
    public String saveEvent(
            @Valid @ModelAttribute("event") Event event,
            BindingResult result,
            Model model,
            RedirectAttributes redirectAttributes) {

        Authentication auth = SecurityContextHolder.getContext().getAuthentication();
        event.setId(null); // Prevent overwriting existing event via forged ID parameter

        boolean isCoordOnly = campusSecurityService.isCoordinator(auth) && !campusSecurityService.isAdmin(auth);
        if (isCoordOnly) {
            String dept = campusSecurityService.getUserDepartment(auth);
            if (dept == null || dept.isBlank()) {
                throw new AccessDeniedException("Access Denied: Coordinator account has no assigned department.");
            }
            event.setDepartment(dept);
            model.addAttribute("isCoordinator", true);
            model.addAttribute("lockedDepartment", dept);
        } else {
            model.addAttribute("isCoordinator", false);
            model.addAttribute("lockedDepartment", null);
        }

        if (result.hasErrors()) {
            return "event-form";
        }

        eventService.createEvent(event);
        redirectAttributes.addFlashAttribute("successMessage", "Event created successfully!");
        return "redirect:/admin/events";
    }

    @GetMapping("/admin/events/edit/{id}")
    @PreAuthorize("hasAnyRole('ADMIN', 'SUPER_ADMIN', 'COORDINATOR')")
    public String editEvent(
            @PathVariable Long id,
            Model model) {

        Event event = eventService.getEventById(id);
        Authentication auth = SecurityContextHolder.getContext().getAuthentication();

        if (!campusSecurityService.canManageEvent(auth, event)) {
            throw new AccessDeniedException(
                    "Access Denied: You cannot modify an event belonging to another department (" + event.getDepartment() + ").");
        }

        boolean isCoord = campusSecurityService.isCoordinator(auth) && !campusSecurityService.isAdmin(auth);
        model.addAttribute("isCoordinator", isCoord);
        model.addAttribute("lockedDepartment", isCoord ? campusSecurityService.getUserDepartment(auth) : null);
        model.addAttribute("event", event);
        return "event-form";
    }

    @PostMapping("/admin/events/update/{id}")
    @PreAuthorize("hasAnyRole('ADMIN', 'SUPER_ADMIN', 'COORDINATOR')")
    public String updateEvent(
            @PathVariable Long id,
            @Valid @ModelAttribute("event") Event event,
            BindingResult result,
            Model model,
            RedirectAttributes redirectAttributes) {

        Authentication auth = SecurityContextHolder.getContext().getAuthentication();
        Event existing = eventService.getEventById(id);

        if (!campusSecurityService.canManageEvent(auth, existing)) {
            throw new AccessDeniedException(
                    "Access Denied: You cannot modify an event belonging to another department (" + existing.getDepartment() + ").");
        }

        boolean isCoordOnly = campusSecurityService.isCoordinator(auth) && !campusSecurityService.isAdmin(auth);
        if (isCoordOnly) {
            event.setDepartment(existing.getDepartment());
            model.addAttribute("isCoordinator", true);
            model.addAttribute("lockedDepartment", campusSecurityService.getUserDepartment(auth));
        } else {
            model.addAttribute("isCoordinator", false);
            model.addAttribute("lockedDepartment", null);
        }

        if (result.hasErrors()) {
            event.setId(id);
            return "event-form";
        }

        eventService.updateEvent(id, event);
        redirectAttributes.addFlashAttribute("successMessage", "Event updated successfully!");

        return "redirect:/admin/events";
    }

    @PostMapping("/admin/events/delete/{id}")
    @PreAuthorize("hasRole('SUPER_ADMIN')")
    public String deleteEvent(
            @PathVariable Long id,
            RedirectAttributes redirectAttributes) {

        Authentication auth = SecurityContextHolder.getContext().getAuthentication();

        if (!campusSecurityService.canDeleteEvent(auth)) {
            throw new AccessDeniedException(
                    "Access Denied: Coordinators are not authorized to delete campus events. Only Super Administrators can delete events.");
        }

        eventService.deleteEvent(id);
        redirectAttributes.addFlashAttribute("successMessage", "Event deleted successfully!");

        return "redirect:/admin/events";
    }

    @GetMapping("/admin/events/delete/{id}")
    public String deleteEventGet(
            @PathVariable Long id,
            RedirectAttributes redirectAttributes) {
        redirectAttributes.addFlashAttribute("errorMessage", "Security Notice: Events cannot be deleted via a direct link. Please use the administrative delete button.");
        return "redirect:/admin/events";
    }
}
