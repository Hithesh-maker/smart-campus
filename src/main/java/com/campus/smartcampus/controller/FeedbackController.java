package com.campus.smartcampus.controller;

import com.campus.smartcampus.config.CampusSecurityService;
import com.campus.smartcampus.entity.Event;
import com.campus.smartcampus.entity.Feedback;
import com.campus.smartcampus.service.EventService;
import com.campus.smartcampus.service.FeedbackService;
import jakarta.validation.Valid;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.validation.BindingResult;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

import java.util.List;

@Controller
public class FeedbackController {

    private final FeedbackService feedbackService;
    private final EventService eventService;
    private final CampusSecurityService campusSecurityService;

    public FeedbackController(
            FeedbackService feedbackService,
            EventService eventService,
            CampusSecurityService campusSecurityService) {
        this.feedbackService = feedbackService;
        this.eventService = eventService;
        this.campusSecurityService = campusSecurityService;
    }

    @GetMapping("/events/{eventId}/feedback")
    public String showFeedbackPage(
            @PathVariable Long eventId,
            Model model) {

        Event event = eventService.getEventById(eventId);
        List<Feedback> reviews = feedbackService.getFeedbackForEvent(eventId);
        double avgRating = feedbackService.getAverageRating(eventId);
        long reviewCount = feedbackService.getReviewCount(eventId);

        Feedback feedback = new Feedback();
        feedback.setEventId(eventId);
        feedback.setRating(5);

        model.addAttribute("event", event);
        model.addAttribute("reviews", reviews);
        model.addAttribute("avgRating", avgRating);
        model.addAttribute("reviewCount", reviewCount);
        model.addAttribute("feedback", feedback);

        return "event-feedback";
    }

    @PostMapping("/events/{eventId}/feedback")
    public String submitFeedback(
            @PathVariable Long eventId,
            @Valid @ModelAttribute("feedback") Feedback feedback,
            BindingResult result,
            Model model,
            RedirectAttributes redirectAttributes) {

        Event event = eventService.getEventById(eventId);
        feedback.setEventId(eventId);

        if (result.hasErrors()) {
            List<Feedback> reviews = feedbackService.getFeedbackForEvent(eventId);
            double avgRating = feedbackService.getAverageRating(eventId);
            long reviewCount = feedbackService.getReviewCount(eventId);

            model.addAttribute("event", event);
            model.addAttribute("reviews", reviews);
            model.addAttribute("avgRating", avgRating);
            model.addAttribute("reviewCount", reviewCount);
            return "event-feedback";
        }

        feedbackService.submitFeedback(feedback);
        redirectAttributes.addFlashAttribute("successMessage",
                "Thank you, " + feedback.getStudentName() + "! Your review and " + feedback.getRating() + "-star rating have been published.");

        return "redirect:/events/" + eventId + "/feedback";
    }

    @GetMapping("/admin/events/{eventId}/feedback")
    @PreAuthorize("hasAnyRole('ADMIN', 'SUPER_ADMIN', 'COORDINATOR')")
    public String adminEventFeedback(
            @PathVariable Long eventId,
            Model model) {

        Event event = eventService.getEventById(eventId);
        Authentication auth = SecurityContextHolder.getContext().getAuthentication();
        if (!campusSecurityService.canManageEvent(auth, event)) {
            throw new AccessDeniedException("Access Denied: You cannot view feedback for another department's event.");
        }

        List<Feedback> reviews = feedbackService.getFeedbackForEvent(eventId);
        double avgRating = feedbackService.getAverageRating(eventId);
        long reviewCount = feedbackService.getReviewCount(eventId);

        model.addAttribute("event", event);
        model.addAttribute("reviews", reviews);
        model.addAttribute("avgRating", avgRating);
        model.addAttribute("reviewCount", reviewCount);

        return "admin-event-feedback";
    }

    @PostMapping("/admin/feedback/delete/{id}")
    @PreAuthorize("hasRole('SUPER_ADMIN')")
    public String deleteFeedback(
            @PathVariable Long id,
            @RequestParam Long eventId,
            RedirectAttributes redirectAttributes) {

        feedbackService.deleteFeedback(id);
        redirectAttributes.addFlashAttribute("successMessage", "Feedback entry removed successfully.");
        return "redirect:/admin/events/" + eventId + "/feedback";
    }
}
