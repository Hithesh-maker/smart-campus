package com.campus.smartcampus.controller;

import com.campus.smartcampus.config.CampusSecurityService;
import com.campus.smartcampus.dto.EventRequestDto;
import com.campus.smartcampus.entity.Event;
import com.campus.smartcampus.service.EventService;
import jakarta.validation.Valid;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.web.bind.annotation.*;

import java.time.LocalDate;
import java.util.List;

@RestController
@RequestMapping("/api/events")
public class EventRestController {

    private final EventService eventService;
    private final CampusSecurityService campusSecurityService;

    public EventRestController(EventService eventService, CampusSecurityService campusSecurityService) {
        this.eventService = eventService;
        this.campusSecurityService = campusSecurityService;
    }

    @GetMapping
    public List<Event> getAllEvents() {
        return eventService.getAllEvents();
    }

    @GetMapping("/paged")
    public Page<Event> getAllEventsPaged(Pageable pageable) {
        return eventService.getEventsPage(pageable);
    }

    @GetMapping("/{id}")
    public ResponseEntity<Event> getEvent(@PathVariable Long id) {
        return ResponseEntity.ok(eventService.getEventById(id));
    }

    @GetMapping("/search")
    public List<Event> searchEvents(
            @RequestParam(required = false) String keyword,
            @RequestParam(required = false) String department,
            @RequestParam(required = false) String type,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate date) {

        if ((keyword != null && !keyword.isBlank()) ||
            (department != null && !department.isBlank()) ||
            (type != null && !type.isBlank()) ||
            date != null) {
            return eventService.searchEvents(keyword, department, type, date);
        }
        return eventService.getAllEvents();
    }

    @PostMapping
    @PreAuthorize("hasAnyRole('ADMIN', 'SUPER_ADMIN', 'COORDINATOR')")
    public ResponseEntity<Event> createEvent(@Valid @RequestBody EventRequestDto dto) {
        Authentication auth = SecurityContextHolder.getContext().getAuthentication();
        Event event = toEntity(dto);

        if (campusSecurityService.isCoordinator(auth) && !campusSecurityService.isAdmin(auth)) {
            String userDept = campusSecurityService.getUserDepartment(auth);
            if (userDept == null || userDept.isBlank()) {
                throw new AccessDeniedException("Access Denied: Coordinator account has no assigned department.");
            }
            if (event.getDepartment() != null && !event.getDepartment().isBlank()
                    && !CampusSecurityService.normalizeDepartment(userDept)
                    .equals(CampusSecurityService.normalizeDepartment(event.getDepartment()))) {
                throw new AccessDeniedException("Access Denied: Coordinators cannot create events for another department.");
            }
            event.setDepartment(userDept);
        }

        return ResponseEntity.ok(eventService.createEvent(event));
    }

    @PutMapping("/{id}")
    @PreAuthorize("hasAnyRole('ADMIN', 'SUPER_ADMIN', 'COORDINATOR')")
    public ResponseEntity<Event> updateEvent(
            @PathVariable Long id,
            @Valid @RequestBody EventRequestDto dto) {
        Authentication auth = SecurityContextHolder.getContext().getAuthentication();
        Event existing = eventService.getEventById(id);

        if (!campusSecurityService.canManageEvent(auth, existing)) {
            throw new AccessDeniedException("Access Denied: You cannot modify an event belonging to another department.");
        }

        Event updated = toEntity(dto);
        if (campusSecurityService.isCoordinator(auth) && !campusSecurityService.isAdmin(auth)) {
            if (updated.getDepartment() != null && !updated.getDepartment().isBlank()
                    && !CampusSecurityService.normalizeDepartment(existing.getDepartment())
                    .equals(CampusSecurityService.normalizeDepartment(updated.getDepartment()))) {
                throw new AccessDeniedException("Access Denied: Coordinators cannot reassign event departments.");
            }
            updated.setDepartment(existing.getDepartment());
        }

        return ResponseEntity.ok(eventService.updateEvent(id, updated));
    }

    @DeleteMapping("/{id}")
    @PreAuthorize("hasRole('SUPER_ADMIN')")
    public ResponseEntity<String> deleteEvent(@PathVariable Long id) {
        eventService.deleteEvent(id);
        return ResponseEntity.ok("Event deleted successfully");
    }

    private Event toEntity(EventRequestDto dto) {
        Event event = new Event();
        event.setTitle(dto.getTitle());
        event.setDescription(dto.getDescription());
        event.setDepartment(dto.getDepartment());
        event.setDate(dto.getDate());
        event.setTime(dto.getTime());
        event.setVenue(dto.getVenue());
        event.setType(dto.getType());
        event.setCapacity(dto.getCapacity());
        event.setPrice(dto.getPrice() != null ? dto.getPrice() : 0.0);
        event.setIsPaid(Boolean.TRUE.equals(dto.getIsPaid()));
        event.setRegistrationType(dto.getRegistrationType() != null && !dto.getRegistrationType().isBlank()
                ? dto.getRegistrationType().trim().toUpperCase()
                : "INDIVIDUAL");
        event.setMinTeamSize(dto.getMinTeamSize() != null ? dto.getMinTeamSize() : 2);
        event.setMaxTeamSize(dto.getMaxTeamSize() != null ? dto.getMaxTeamSize() : 4);
        event.setSpeakerName(dto.getSpeakerName());
        event.setSpeakerTitle(dto.getSpeakerTitle());
        event.setSpeakerCompany(dto.getSpeakerCompany());
        event.setSpeakerBio(dto.getSpeakerBio());
        event.setSpeakerAvatarUrl(dto.getSpeakerAvatarUrl());
        return event;
    }
}
