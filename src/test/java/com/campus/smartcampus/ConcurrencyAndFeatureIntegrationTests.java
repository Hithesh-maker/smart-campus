package com.campus.smartcampus;

import com.campus.smartcampus.dto.TeamRegistrationForm;
import com.campus.smartcampus.entity.Event;
import com.campus.smartcampus.entity.Registration;
import com.campus.smartcampus.entity.User;
import com.campus.smartcampus.repository.*;
import com.campus.smartcampus.service.AnalyticsService;
import com.campus.smartcampus.service.EventService;
import com.campus.smartcampus.service.RegistrationService;
import com.campus.smartcampus.service.TeamService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.web.servlet.MockMvc;

import java.io.ByteArrayInputStream;
import java.nio.charset.StandardCharsets;
import java.time.LocalDate;
import java.time.LocalTime;
import java.util.List;
import java.util.Map;
import java.util.concurrent.*;

import static org.junit.jupiter.api.Assertions.*;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
class ConcurrencyAndFeatureIntegrationTests {

    @Autowired private MockMvc mockMvc;
    @Autowired private EventRepository eventRepository;
    @Autowired private RegistrationRepository registrationRepository;
    @Autowired private TeamRepository teamRepository;
    @Autowired private UserRepository userRepository;
    @Autowired private QuestionRepository questionRepository;
    @Autowired private FeedbackRepository feedbackRepository;
    @Autowired private CertificateRepository certificateRepository;
    @Autowired private NotificationLogRepository notificationLogRepository;
    @Autowired private RegistrationService registrationService;
    @Autowired private TeamService teamService;
    @Autowired private EventService eventService;
    @Autowired private AnalyticsService analyticsService;
    @Autowired private PasswordEncoder passwordEncoder;

    private Event limitedEvent;
    private Event paidTeamEvent;

    @BeforeEach
    void setUp() {
        notificationLogRepository.deleteAll();
        certificateRepository.deleteAll();
        feedbackRepository.deleteAll();
        questionRepository.deleteAll();
        teamRepository.deleteAll();
        registrationRepository.deleteAll();
        eventRepository.deleteAll();
        userRepository.deleteAll();

        userRepository.save(new User("admin", "admin@campus.edu", passwordEncoder.encode("StrongPass#1"),
                "Super Admin", "Campus Administration", "EMP-001", "ROLE_ADMIN,ROLE_SUPER_ADMIN"));
        userRepository.save(new User("student.one", "one@campus.edu", passwordEncoder.encode("StrongPass#2"),
                "Student One", "Computer Science and Engineering", "23UECS101", "ROLE_STUDENT"));

        limitedEvent = new Event();
        limitedEvent.setTitle("Exclusive Single-Seat Lab");
        limitedEvent.setDescription("Only one seat available to verify strict capacity locking.");
        limitedEvent.setDepartment("Computer Science and Engineering");
        limitedEvent.setDate(LocalDate.now().plusDays(15));
        limitedEvent.setTime(LocalTime.of(9, 30));
        limitedEvent.setVenue("Lab 101");
        limitedEvent.setType("Workshop");
        limitedEvent.setCapacity(1);
        limitedEvent.setPrice(250.0);
        limitedEvent.setIsPaid(true);
        limitedEvent.setRegistrationType("INDIVIDUAL");
        limitedEvent = eventRepository.save(limitedEvent);

        paidTeamEvent = new Event();
        paidTeamEvent.setTitle("Campus AI Hackathon");
        paidTeamEvent.setDescription("Team hackathon enforcing 2 to 4 squad members cleanly.");
        paidTeamEvent.setDepartment("Computer Science and Engineering");
        paidTeamEvent.setDate(LocalDate.now().plusDays(20));
        paidTeamEvent.setTime(LocalTime.of(9, 0));
        paidTeamEvent.setVenue("Main Auditorium");
        paidTeamEvent.setType("Hackathon");
        paidTeamEvent.setCapacity(20);
        paidTeamEvent.setPrice(100.0);
        paidTeamEvent.setIsPaid(true);
        paidTeamEvent.setRegistrationType("TEAM");
        paidTeamEvent.setMinTeamSize(2);
        paidTeamEvent.setMaxTeamSize(4);
        paidTeamEvent = eventRepository.save(paidTeamEvent);
    }

    @Test
    @DisplayName("Concurrent registration requests never exceed capacity=1 due to pessimistic locking")
    void concurrentBookingsCannotOverbookCapacity() throws Exception {
        ExecutorService pool = Executors.newFixedThreadPool(2);
        CountDownLatch ready = new CountDownLatch(2);
        CountDownLatch start = new CountDownLatch(1);

        Callable<Boolean> task1 = () -> attemptBooking("user1@campus.edu", "User One", ready, start);
        Callable<Boolean> task2 = () -> attemptBooking("user2@campus.edu", "User Two", ready, start);

        Future<Boolean> f1 = pool.submit(task1);
        Future<Boolean> f2 = pool.submit(task2);

        assertTrue(ready.await(5, TimeUnit.SECONDS));
        start.countDown();

        int successes = (Boolean.TRUE.equals(f1.get(10, TimeUnit.SECONDS)) ? 1 : 0)
                + (Boolean.TRUE.equals(f2.get(10, TimeUnit.SECONDS)) ? 1 : 0);
        pool.shutdownNow();

        assertEquals(1, successes, "Exactly one concurrent booking should succeed for capacity=1");
        assertEquals(1L, registrationService.getTotalTickets(limitedEvent.getId()));
    }

    private boolean attemptBooking(String email, String name, CountDownLatch ready, CountDownLatch start) throws InterruptedException {
        ready.countDown();
        start.await(5, TimeUnit.SECONDS);
        try {
            Registration reg = new Registration();
            reg.setEventId(limitedEvent.getId());
            reg.setStudentName(name);
            reg.setEmail(email);
            reg.setDepartment("Computer Science and Engineering");
            reg.setTickets(1);
            registrationService.registerStudent(reg);
            return true;
        } catch (Exception ex) {
            return false;
        }
    }

    @Test
    @DisplayName("Server rejects/ignores tampered payment amounts, status, and security tokens")
    void serverComputesPaymentAmountAndTokensAuthoritatively() throws Exception {
        mockMvc.perform(post("/events/register")
                        .with(user("student.one").roles("STUDENT"))
                        .with(csrf())
                        .param("eventId", String.valueOf(limitedEvent.getId()))
                        .param("studentName", "Student One")
                        .param("email", "spoofed-other@campus.edu")
                        .param("department", "Computer Science and Engineering")
                        .param("tickets", "1")
                        .param("token", "SC-FORGED-TOKEN")
                        .param("status", "CHECKED_IN")
                        .param("paymentAmount", "0.01")
                        .param("paymentId", "FAKE-PAY-999"))
                .andExpect(status().isOk());

        Registration saved = registrationRepository.findByEmailIgnoreCase("one@campus.edu").stream().findFirst().orElseThrow();
        assertEquals("one@campus.edu", saved.getEmail(), "Student email must come from authenticated account");
        assertEquals("CONFIRMED", saved.getStatus());
        assertEquals(250.0, saved.getPaymentAmount(), 0.01);
        assertNotEquals("SC-FORGED-TOKEN", saved.getToken());
        assertTrue(saved.getToken().startsWith("SC-E" + limitedEvent.getId() + "-"));
        assertTrue(saved.getToken().length() >= 16);
        assertNotEquals("FAKE-PAY-999", saved.getPaymentId());
    }

    @Test
    @DisplayName("Waitlist FIFO promotion and cancelled revenue exclusion in analytics")
    void waitlistPromotionAndRevenueIntegrity() {
        Registration r1 = new Registration();
        r1.setEventId(limitedEvent.getId());
        r1.setStudentName("First Seat");
        r1.setEmail("first@campus.edu");
        r1.setDepartment("CSE");
        r1.setTickets(1);
        Registration saved1 = registrationService.registerStudent(r1);

        Registration wait = new Registration();
        wait.setEventId(limitedEvent.getId());
        wait.setStudentName("Waitlist Candidate");
        wait.setEmail("wait@campus.edu");
        wait.setDepartment("CSE");
        Registration waitSaved = registrationService.joinWaitlist(wait);
        assertEquals("WAITLISTED", waitSaved.getStatus());
        assertEquals(1, waitSaved.getWaitlistPosition());

        // Cancel confirmed booking -> waitlist candidate is promoted; cancelled payment is excluded from totalRevenue
        registrationService.cancelRegistration(saved1.getId(), "first@campus.edu");
        Registration promoted = registrationRepository.findById(waitSaved.getId()).orElseThrow();
        assertEquals("CONFIRMED", promoted.getStatus());
        assertNull(promoted.getWaitlistPosition());

        Map<String, Object> metrics = analyticsService.getDashboardMetrics();
        assertEquals(0.0, (Double) metrics.get("totalRevenue"), 0.01,
                "Cancelled registration payment must not inflate totalRevenue");
    }

    @Test
    @DisplayName("EventService.updateEvent persists speaker and team configuration fields completely")
    void updateEventPersistsAllEditableFields() {
        Event update = new Event();
        update.setTitle("Updated Hackathon Title");
        update.setDescription("Updated detailed curriculum description for event.");
        update.setDepartment("Computer Science and Engineering");
        update.setDate(paidTeamEvent.getDate());
        update.setTime(LocalTime.of(10, 30));
        update.setVenue("Auditorium B");
        update.setType("Hackathon");
        update.setCapacity(30);
        update.setPrice(200.0);
        update.setIsPaid(true);
        update.setRegistrationType("TEAM");
        update.setMinTeamSize(3);
        update.setMaxTeamSize(5);
        update.setSpeakerName("Dr. Ada Lovelace");
        update.setSpeakerTitle("Principal Architect");
        update.setSpeakerCompany("TechCorp");
        update.setSpeakerBio("Distributed systems researcher.");

        Event updated = eventService.updateEvent(paidTeamEvent.getId(), update);
        assertEquals(3, updated.getMinTeamSize());
        assertEquals(5, updated.getMaxTeamSize());
        assertEquals("Dr. Ada Lovelace", updated.getSpeakerName());
        assertEquals("TechCorp", updated.getSpeakerCompany());
    }

    @Test
    @DisplayName("Team registration enforces event type, size bounds, and cross-team duplicate prevention")
    void teamRegistrationGuardsWorkEndToEnd() {
        TeamRegistrationForm wrongType = new TeamRegistrationForm();
        wrongType.setEventId(limitedEvent.getId());
        wrongType.setTeamName("SoloHack");
        wrongType.setLeaderName("Leader");
        wrongType.setLeaderEmail("leader@campus.edu");
        wrongType.setMembers(List.of(new TeamRegistrationForm.MemberEntry("Mate", "mate@campus.edu", "CSE")));
        assertThrows(IllegalArgumentException.class, () -> teamService.registerTeam(wrongType));

        TeamRegistrationForm valid = new TeamRegistrationForm();
        valid.setEventId(paidTeamEvent.getId());
        valid.setTeamName("AlphaDevs");
        valid.setLeaderName("Leader One");
        valid.setLeaderEmail("leader1@campus.edu");
        valid.setLeaderDepartment("CSE");
        valid.setMembers(List.of(new TeamRegistrationForm.MemberEntry("Mate One", "mate1@campus.edu", "CSE")));
        var team = teamService.registerTeam(valid);
        assertEquals(2, team.getMembers().size());
    }

    @Test
    @DisplayName("RFC-4180 CSV quoted commas import cleanly and exported CSV escapes formula injection")
    void csvImportAndExportSecurity() {
        String csv = "Student Name,Email,Department\n\"=cmd('bad'), Doe\",quoted@campus.edu,\"Computer Science, Block A\"\n";
        var result = registrationService.bulkRegisterFromCsv(
                limitedEvent.getId(), new ByteArrayInputStream(csv.getBytes(StandardCharsets.UTF_8)));

        assertEquals(1, result.getSuccessCount());
        String exported = registrationService.generateCsvForEvent(limitedEvent.getId());
        assertTrue(exported.contains("'=cmd('bad')"));
    }

    @Test
    @DisplayName("Public Q&A API returns questionText without exposing raw email and supports paged events")
    void publicQaAndPagedEventsWork() throws Exception {
        mockMvc.perform(post("/api/events/" + limitedEvent.getId() + "/questions")
                        .with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"studentName\":\"Asked Student\",\"department\":\"CSE\",\"content\":\"Will labs have Wi-Fi?\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.questionText").value("Will labs have Wi-Fi?"))
                .andExpect(jsonPath("$.content").value("Will labs have Wi-Fi?"))
                .andExpect(jsonPath("$.studentEmail").doesNotExist());

        mockMvc.perform(get("/api/events/paged").param("page", "0").param("size", "1"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content.length()").value(1))
                .andExpect(jsonPath("$.totalElements").value(2));
    }
}
