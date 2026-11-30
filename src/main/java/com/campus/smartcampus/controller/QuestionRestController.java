package com.campus.smartcampus.controller;

import com.campus.smartcampus.config.CampusSecurityService;
import com.campus.smartcampus.dto.QuestionDto;
import com.campus.smartcampus.entity.Event;
import com.campus.smartcampus.entity.Question;
import com.campus.smartcampus.service.EventService;
import com.campus.smartcampus.service.QuestionService;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.Map;

@RestController
@RequestMapping("/api/events")
public class QuestionRestController {

    private final QuestionService questionService;
    private final EventService eventService;
    private final CampusSecurityService campusSecurityService;

    public QuestionRestController(
            QuestionService questionService,
            EventService eventService,
            CampusSecurityService campusSecurityService) {
        this.questionService = questionService;
        this.eventService = eventService;
        this.campusSecurityService = campusSecurityService;
    }

    @GetMapping("/{eventId}/questions")
    public List<QuestionDto> getQuestions(@PathVariable Long eventId) {
        return questionService.getQuestionsForEvent(eventId).stream()
                .map(QuestionDto::fromEntity)
                .toList();
    }

    @PostMapping("/{eventId}/questions")
    public ResponseEntity<QuestionDto> submitQuestion(
            @PathVariable Long eventId,
            @RequestBody Map<String, String> payload) {

        String studentName = payload.getOrDefault("studentName", "Anonymous Student");
        if (studentName.isBlank()) studentName = "Anonymous Student";
        String department = payload.getOrDefault("department", payload.getOrDefault("studentEmail", ""));
        String questionText = payload.getOrDefault("questionText", payload.getOrDefault("content", ""));

        Question q = questionService.askQuestion(eventId, studentName, department, questionText);
        return ResponseEntity.ok(QuestionDto.fromEntity(q));
    }

    @PostMapping({"/questions/{id}/upvote", "/{eventId}/questions/{id}/upvote"})
    public ResponseEntity<QuestionDto> upvoteQuestion(@PathVariable Long id) {
        Question q = questionService.upvoteQuestion(id);
        return ResponseEntity.ok(QuestionDto.fromEntity(q));
    }

    @PostMapping({"/questions/{id}/toggle-answered", "/{eventId}/questions/{id}/toggle-answered"})
    @PreAuthorize("hasAnyRole('ADMIN', 'SUPER_ADMIN', 'COORDINATOR')")
    public ResponseEntity<QuestionDto> toggleAnswered(@PathVariable Long id) {
        Authentication auth = SecurityContextHolder.getContext().getAuthentication();
        Question existing = questionService.getQuestionById(id);
        Event event = eventService.getEventById(existing.getEventId());
        if (!campusSecurityService.canManageEvent(auth, event)) {
            throw new AccessDeniedException("Access Denied: Coordinators can only moderate Q&A for their own department's events.");
        }
        Question q = questionService.toggleAnswered(id);
        return ResponseEntity.ok(QuestionDto.fromEntity(q));
    }
}
