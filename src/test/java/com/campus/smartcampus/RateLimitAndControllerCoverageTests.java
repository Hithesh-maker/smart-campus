package com.campus.smartcampus;

import com.campus.smartcampus.config.RateLimitingFilter;
import com.campus.smartcampus.entity.Event;
import com.campus.smartcampus.entity.Feedback;
import com.campus.smartcampus.entity.NotificationLog;
import com.campus.smartcampus.entity.Registration;
import com.campus.smartcampus.entity.User;
import com.campus.smartcampus.repository.*;
import com.campus.smartcampus.service.CustomUserDetailsService;
import com.campus.smartcampus.service.EventService;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.security.core.userdetails.UsernameNotFoundException;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.web.servlet.MockMvc;

import java.time.LocalDate;
import java.time.LocalTime;

import static org.junit.jupiter.api.Assertions.*;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@SpringBootTest
@AutoConfigureMockMvc
class RateLimitAndControllerCoverageTests {

    @Autowired private MockMvc mockMvc;
    @Autowired private RateLimitingFilter rateLimitingFilter;
    @Autowired private UserRepository userRepository;
    @Autowired private EventRepository eventRepository;
    @Autowired private RegistrationRepository registrationRepository;
    @Autowired private NotificationLogRepository notificationLogRepository;
    @Autowired private FeedbackRepository feedbackRepository;
    @Autowired private QuestionRepository questionRepository;
    @Autowired private TeamRepository teamRepository;
    @Autowired private CertificateRepository certificateRepository;
    @Autowired private EventService eventService;
    @Autowired private CustomUserDetailsService customUserDetailsService;
    @Autowired private PasswordEncoder passwordEncoder;

    private Event cseEvent;
    private NotificationLog notif;

    @BeforeEach
    void setUp() {
        rateLimitingFilter.reset();
        notificationLogRepository.deleteAll();
        certificateRepository.deleteAll();
        feedbackRepository.deleteAll();
        questionRepository.deleteAll();
        teamRepository.deleteAll();
        registrationRepository.deleteAll();
        eventRepository.deleteAll();
        userRepository.deleteAll();

        userRepository.save(new User("superadmin", "superadmin@campus.edu", passwordEncoder.encode("StrongPass#1"),
                "Super Admin", "Campus Administration", "EMP-001", "ROLE_ADMIN,ROLE_SUPER_ADMIN"));
        userRepository.save(new User("cse.coord", "cse.coord@campus.edu", passwordEncoder.encode("StrongPass#2"),
                "CSE Coordinator", "Computer Science and Engineering", "FAC-010", "ROLE_COORDINATOR"));

        cseEvent = new Event();
        cseEvent.setTitle("Distributed Architecture Conference");
        cseEvent.setDescription("Designing scalable microservices with Spring Boot and MySQL.");
        cseEvent.setDepartment("Computer Science and Engineering");
        cseEvent.setDate(LocalDate.now().plusDays(14));
        cseEvent.setTime(LocalTime.of(10, 0));
        cseEvent.setVenue("Auditorium");
        cseEvent.setType("Conference");
        cseEvent.setCapacity(100);
        cseEvent = eventRepository.save(cseEvent);

        notif = notificationLogRepository.save(new NotificationLog(
                "student@campus.edu", "Student", "Subject", "BOOKING_CONFIRMATION", "<p>Body</p>", "EMAIL"));
    }

    @AfterEach
    void tearDown() {
        rateLimitingFilter.reset();
    }

    @Test
    @DisplayName("RateLimitingFilter returns HTTP 429 when repeated POST /register exceeds threshold")
    void rateLimitingFilterBlocksExcessiveRequests() throws Exception {
        for (int i = 0; i < 10; i++) {
            mockMvc.perform(post("/register").with(csrf())
                            .param("fullName", "User " + i)
                            .param("email", "user" + i + "@campus.edu")
                            .param("username", "user" + i)
                            .param("password", "Pass1234")
                            .param("confirmPassword", "Pass1234")
                            .param("department", "Computer Science and Engineering"))
                    .andExpect(status().is3xxRedirection());
        }

        mockMvc.perform(post("/register").with(csrf())
                        .param("fullName", "Over Limit")
                        .param("email", "over@campus.edu")
                        .param("username", "overlimit")
                        .param("password", "Pass1234")
                        .param("confirmPassword", "Pass1234")
                        .param("department", "Computer Science and Engineering"))
                .andExpect(status().isTooManyRequests())
                .andExpect(jsonPath("$.status").value(429));
    }

    @Test
    @DisplayName("Admin analytics, notifications, users, feedback, ICS calendar, and exception responses behave properly")
    void controllersAndErrorHandlersCovered() throws Exception {
        var superAdmin = user("superadmin").roles("ADMIN", "SUPER_ADMIN");
        var cseCoord = user("cse.coord").roles("COORDINATOR");

        // Admin analytics & notifications & users pages
        mockMvc.perform(get("/admin/analytics").with(superAdmin)).andExpect(status().isOk());
        mockMvc.perform(get("/admin/notifications").with(superAdmin)).andExpect(status().isOk());
        mockMvc.perform(get("/api/admin/notifications/" + notif.getId()).with(superAdmin))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.channel").value("EMAIL"));
        mockMvc.perform(get("/api/admin/notifications/999999").with(superAdmin)).andExpect(status().isNotFound());
        mockMvc.perform(get("/admin/users").with(superAdmin)).andExpect(status().isOk());

        // Feedback REST & MVC workflow
        mockMvc.perform(post("/api/feedback")
                        .with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"eventId\":" + cseEvent.getId() + ",\"studentName\":\"Riya\",\"email\":\"riya@campus.edu\",\"rating\":5,\"comments\":\"Great technical workshop and speakers.\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.rating").value(5));

        mockMvc.perform(get("/api/feedback/event/" + cseEvent.getId() + "/stats"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalReviews").value(1));

        Feedback savedFb = feedbackRepository.findByEventIdOrderBySubmittedAtDesc(cseEvent.getId()).get(0);
        mockMvc.perform(delete("/api/feedback/" + savedFb.getId()).with(cseCoord).with(csrf()))
                .andExpect(status().isForbidden());
        mockMvc.perform(delete("/api/feedback/" + savedFb.getId()).with(superAdmin).with(csrf()))
                .andExpect(status().isOk());

        // REST Registration creation & cancellation scoped to matching CSE coordinator
        mockMvc.perform(post("/api/registrations")
                        .with(cseCoord).with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"eventId\":" + cseEvent.getId() + ",\"studentName\":\"Kiran\",\"email\":\"kiran@campus.edu\",\"department\":\"Computer Science and Engineering\",\"tickets\":1}"))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.status").value("CONFIRMED"));

        Registration createdReg = registrationRepository.findByEmailIgnoreCase("kiran@campus.edu").get(0);
        mockMvc.perform(get("/api/registrations/student").param("email", "kiran@campus.edu").with(cseCoord))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(1));

        mockMvc.perform(delete("/api/registrations/" + createdReg.getId()).with(cseCoord).with(csrf()))
                .andExpect(status().isOk());

        // Calendar .ics download & typed 404/400 error handling
        mockMvc.perform(get("/events/" + cseEvent.getId() + "/calendar.ics"))
                .andExpect(status().isOk())
                .andExpect(content().string(org.hamcrest.Matchers.containsString("BEGIN:VCALENDAR")));

        mockMvc.perform(get("/api/events/999999")).andExpect(status().isNotFound());
        mockMvc.perform(get("/api/events/search").param("keyword", "Distributed")).andExpect(status().isOk());

        // Validation error returns 400
        mockMvc.perform(post("/api/events")
                        .with(superAdmin).with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"title\":\"x\"}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errors.title").exists());

        // Super Admin event update & cascade delete
        mockMvc.perform(put("/api/events/" + cseEvent.getId())
                        .with(cseCoord).with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"title":"Updated Distributed Conference","description":"Updated detailed Spring Boot event curriculum.",
                                 "department":"Computer Science and Engineering","date":"2027-02-15","time":"11:00:00",
                                 "venue":"Auditorium","type":"Conference","capacity":120}
                                """))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.capacity").value(120));

        assertDoesNotThrow(() -> eventService.deleteEvent(cseEvent.getId()));
        assertTrue(eventRepository.findById(cseEvent.getId()).isEmpty());
    }

    @Test
    @DisplayName("CustomUserDetailsService loads user by username or email and throws when missing")
    void customUserDetailsServiceWorks() {
        var byUser = customUserDetailsService.loadUserByUsername("cse.coord");
        assertEquals("cse.coord", byUser.getUsername());
        var byEmail = customUserDetailsService.loadUserByUsername("cse.coord@campus.edu");
        assertEquals("cse.coord", byEmail.getUsername());
        assertThrows(UsernameNotFoundException.class, () -> customUserDetailsService.loadUserByUsername("missing@campus.edu"));
    }
}
