package com.campus.smartcampus.controller;

import com.campus.smartcampus.dto.FeedbackRequestDto;
import com.campus.smartcampus.entity.Feedback;
import com.campus.smartcampus.service.FeedbackService;
import jakarta.validation.Valid;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

import java.util.HashMap;
import java.util.List;
import java.util.Map;

@RestController
@RequestMapping("/api/feedback")
public class FeedbackRestController {

    private final FeedbackService feedbackService;

    public FeedbackRestController(FeedbackService feedbackService) {
        this.feedbackService = feedbackService;
    }

    @GetMapping("/event/{eventId}")
    public List<Feedback> getEventFeedback(@PathVariable Long eventId) {
        return feedbackService.getFeedbackForEvent(eventId);
    }

    @GetMapping("/event/{eventId}/stats")
    public ResponseEntity<Map<String, Object>> getEventFeedbackStats(@PathVariable Long eventId) {
        Map<String, Object> stats = new HashMap<>();
        stats.put("eventId", eventId);
        stats.put("averageRating", feedbackService.getAverageRating(eventId));
        stats.put("totalReviews", feedbackService.getReviewCount(eventId));
        return ResponseEntity.ok(stats);
    }

    @PostMapping
    public ResponseEntity<Feedback> submitFeedback(@Valid @RequestBody FeedbackRequestDto dto) {
        Feedback feedback = new Feedback(
                dto.getEventId(),
                dto.getStudentName(),
                dto.getEmail(),
                dto.getRating(),
                dto.getComments()
        );
        Feedback saved = feedbackService.submitFeedback(feedback);
        return ResponseEntity.ok(saved);
    }

    @DeleteMapping("/{id}")
    @PreAuthorize("hasRole('SUPER_ADMIN')")
    public ResponseEntity<Map<String, String>> deleteFeedback(@PathVariable Long id) {
        feedbackService.deleteFeedback(id);
        return ResponseEntity.ok(Map.of("message", "Feedback deleted successfully"));
    }
}
