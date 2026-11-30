package com.campus.smartcampus.controller;

import com.campus.smartcampus.config.CampusSecurityService;
import com.campus.smartcampus.dto.RegistrationRequestDto;
import com.campus.smartcampus.dto.RegistrationResponseDto;
import com.campus.smartcampus.entity.Event;
import com.campus.smartcampus.entity.Registration;
import com.campus.smartcampus.service.EventService;
import com.campus.smartcampus.service.RegistrationService;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.Map;

@RestController
@RequestMapping("/api/registrations")
@PreAuthorize("hasAnyRole('ADMIN', 'SUPER_ADMIN', 'COORDINATOR')")
public class RegistrationRestController {

    private final RegistrationService registrationService;
    private final EventService eventService;
    private final CampusSecurityService campusSecurityService;

    public RegistrationRestController(
            RegistrationService registrationService,
            EventService eventService,
            CampusSecurityService campusSecurityService) {
        this.registrationService = registrationService;
        this.eventService = eventService;
        this.campusSecurityService = campusSecurityService;
    }

    @GetMapping
    public List<RegistrationResponseDto> getAllRegistrations() {
        Authentication auth = SecurityContextHolder.getContext().getAuthentication();
        if (campusSecurityService.isAdmin(auth)) {
            return registrationService.getAllRegistrations().stream()
                    .map(RegistrationResponseDto::fromEntity)
                    .toList();
        }
        String coordDept = campusSecurityService.getUserDepartment(auth);
        if (coordDept == null || coordDept.isBlank()) {
            throw new AccessDeniedException("Access Denied: Coordinator department is not configured.");
        }
        return registrationService.getAllRegistrations().stream()
                .filter(reg -> campusSecurityService.canManageRegistration(auth, reg))
                .map(RegistrationResponseDto::fromEntity)
                .toList();
    }

    @GetMapping("/{id}")
    public ResponseEntity<RegistrationResponseDto> getRegistrationById(@PathVariable Long id) {
        Authentication auth = SecurityContextHolder.getContext().getAuthentication();
        Registration reg = registrationService.getRegistrationById(id);
        if (!campusSecurityService.canManageRegistration(auth, reg)) {
            throw new AccessDeniedException("Access Denied: You cannot view registrations from another department.");
        }
        return ResponseEntity.ok(RegistrationResponseDto.fromEntity(reg));
    }

    @GetMapping("/event/{eventId}")
    public List<RegistrationResponseDto> getRegistrationsByEvent(@PathVariable Long eventId) {
        Authentication auth = SecurityContextHolder.getContext().getAuthentication();
        Event event = eventService.getEventById(eventId);
        if (!campusSecurityService.canManageEvent(auth, event)) {
            throw new AccessDeniedException("Access Denied: You cannot view registrations for an event from another department.");
        }
        return registrationService.getRegistrationsByEvent(eventId).stream()
                .map(RegistrationResponseDto::fromEntity)
                .toList();
    }

    @GetMapping("/student")
    public List<RegistrationResponseDto> getRegistrationsByEmail(@RequestParam String email) {
        Authentication auth = SecurityContextHolder.getContext().getAuthentication();
        List<Registration> matches = registrationService.getRegistrationsByEmail(email);
        if (campusSecurityService.isAdmin(auth)) {
            return matches.stream().map(RegistrationResponseDto::fromEntity).toList();
        }
        String coordDept = campusSecurityService.getUserDepartment(auth);
        if (coordDept == null || coordDept.isBlank()) {
            throw new AccessDeniedException("Access Denied: Coordinator department is not configured.");
        }
        return matches.stream()
                .filter(reg -> campusSecurityService.canManageRegistration(auth, reg))
                .map(RegistrationResponseDto::fromEntity)
                .toList();
    }

    @PostMapping
    public ResponseEntity<RegistrationResponseDto> register(@Valid @RequestBody RegistrationRequestDto dto) {
        Authentication auth = SecurityContextHolder.getContext().getAuthentication();
        Event event = eventService.getEventById(dto.getEventId());
        if (!campusSecurityService.canManageEvent(auth, event)) {
            throw new AccessDeniedException("Access Denied: You cannot enroll students in an event from another department.");
        }

        Registration reg = new Registration();
        reg.setStudentName(dto.getStudentName());
        reg.setEmail(dto.getEmail());
        reg.setDepartment(dto.getDepartment());
        reg.setEventId(dto.getEventId());
        reg.setTickets(dto.getTickets());

        Registration saved = registrationService.registerStudent(reg);
        return ResponseEntity.status(HttpStatus.CREATED).body(RegistrationResponseDto.fromEntity(saved));
    }

    @DeleteMapping("/{id}")
    public ResponseEntity<Map<String, String>> cancelRegistration(@PathVariable Long id) {
        Authentication auth = SecurityContextHolder.getContext().getAuthentication();
        Registration reg = registrationService.getRegistrationById(id);
        if (!campusSecurityService.canManageRegistration(auth, reg)) {
            throw new AccessDeniedException("Access Denied: You cannot cancel registrations from another department.");
        }
        registrationService.adminCancelRegistration(id);
        return ResponseEntity.ok(Map.of("message", "Registration cancelled successfully"));
    }
}
