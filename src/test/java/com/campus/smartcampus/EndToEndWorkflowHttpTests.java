package com.campus.smartcampus;

import com.campus.smartcampus.config.RateLimitingFilter;
import com.campus.smartcampus.entity.Certificate;
import com.campus.smartcampus.entity.Event;
import com.campus.smartcampus.entity.Registration;
import com.campus.smartcampus.entity.User;
import com.campus.smartcampus.repository.*;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.security.crypto.password.PasswordEncoder;

import java.net.CookieManager;
import java.net.CookiePolicy;
import java.net.HttpCookie;
import java.net.URI;
import java.net.URLEncoder;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.time.LocalDate;
import java.time.LocalTime;

import static org.junit.jupiter.api.Assertions.*;

@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
class EndToEndWorkflowHttpTests {

    @LocalServerPort
    private int port;

    @Autowired private UserRepository userRepository;
    @Autowired private EventRepository eventRepository;
    @Autowired private RegistrationRepository registrationRepository;
    @Autowired private CertificateRepository certificateRepository;
    @Autowired private FeedbackRepository feedbackRepository;
    @Autowired private QuestionRepository questionRepository;
    @Autowired private TeamRepository teamRepository;
    @Autowired private NotificationLogRepository notificationLogRepository;
    @Autowired private PasswordEncoder passwordEncoder;
    @Autowired private RateLimitingFilter rateLimitingFilter;

    private Event event;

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

        userRepository.save(new User("superadmin", "superadmin@campus.edu", passwordEncoder.encode("AdminPass#2026"),
                "Super Admin", "Campus Administration", "EMP-001", "ROLE_ADMIN,ROLE_SUPER_ADMIN"));

        event = new Event();
        event.setTitle("Live Tomcat E2E Security Summit");
        event.setDescription("Full end-to-end HTTP verification event for campus workflows.");
        event.setDepartment("Computer Science and Engineering");
        event.setDate(LocalDate.now().plusDays(7));
        event.setTime(LocalTime.of(10, 0));
        event.setVenue("Innovation Hall");
        event.setType("Workshop");
        event.setCapacity(25);
        event.setRegistrationType("INDIVIDUAL");
        event = eventRepository.save(event);
    }

    @AfterEach
    void cleanUp() {
        rateLimitingFilter.reset();
    }

    @Test
    @DisplayName("Live Tomcat HTTP: health probe, signup, login, booking, PDF, QR check-in, cert issuance & revocation")
    void fullEndToEndBrowserWorkflowWorksOverLiveHttp() throws Exception {
        String baseUrl = "http://localhost:" + port;
        CookieManager cookieManager = new CookieManager(null, CookiePolicy.ACCEPT_ALL);
        HttpClient client = HttpClient.newBuilder()
                .cookieHandler(cookieManager)
                .followRedirects(HttpClient.Redirect.NEVER)
                .build();

        // 1. Actuator health & public catalog
        HttpResponse<String> healthResp = client.send(
                HttpRequest.newBuilder(URI.create(baseUrl + "/actuator/health")).GET().build(),
                HttpResponse.BodyHandlers.ofString());
        assertEquals(200, healthResp.statusCode());
        assertTrue(healthResp.body().contains("\"UP\""));

        HttpResponse<String> homeResp = client.send(
                HttpRequest.newBuilder(URI.create(baseUrl + "/")).GET().build(),
                HttpResponse.BodyHandlers.ofString());
        assertEquals(200, homeResp.statusCode());
        assertTrue(homeResp.body().contains("Live Tomcat E2E Security Summit"));

        // 2. Public registration (attempts role escalation, server enforces ROLE_STUDENT)
        client.send(HttpRequest.newBuilder(URI.create(baseUrl + "/register")).GET().build(),
                HttpResponse.BodyHandlers.ofString());
        String csrf = getCookie(cookieManager, "XSRF-TOKEN");
        assertNotNull(csrf);

        String regBody = form(
                "fullName", "E2E Student",
                "email", "e2e.student@campus.edu",
                "username", "e2e.student",
                "password", "StudentPass#123",
                "confirmPassword", "StudentPass#123",
                "department", "Computer Science and Engineering",
                "registerNumber", "23UECS777",
                "role", "ROLE_SUPER_ADMIN",
                "_csrf", csrf
        );
        HttpResponse<String> registerPost = client.send(
                HttpRequest.newBuilder(URI.create(baseUrl + "/register"))
                        .header("Content-Type", "application/x-www-form-urlencoded")
                        .POST(HttpRequest.BodyPublishers.ofString(regBody))
                        .build(),
                HttpResponse.BodyHandlers.ofString());
        assertEquals(302, registerPost.statusCode());
        assertEquals("ROLE_STUDENT", userRepository.findByUsername("e2e.student").orElseThrow().getRole());

        // 3. Log in as the newly registered student
        client.send(HttpRequest.newBuilder(URI.create(baseUrl + "/login")).GET().build(),
                HttpResponse.BodyHandlers.ofString());
        csrf = getCookie(cookieManager, "XSRF-TOKEN");
        HttpResponse<String> loginResp = client.send(
                HttpRequest.newBuilder(URI.create(baseUrl + "/login"))
                        .header("Content-Type", "application/x-www-form-urlencoded")
                        .POST(HttpRequest.BodyPublishers.ofString(form(
                                "username", "e2e.student",
                                "password", "StudentPass#123",
                                "_csrf", csrf)))
                        .build(),
                HttpResponse.BodyHandlers.ofString());
        assertEquals(302, loginResp.statusCode());
        assertTrue(loginResp.headers().firstValue("Location").orElse("").contains("/student/dashboard"));

        HttpResponse<String> dashResp = client.send(
                HttpRequest.newBuilder(URI.create(baseUrl + "/student/dashboard")).GET().build(),
                HttpResponse.BodyHandlers.ofString());
        assertEquals(200, dashResp.statusCode());

        // 4. Register for the event and download PDF ticket + conference badge
        client.send(HttpRequest.newBuilder(URI.create(baseUrl + "/events/" + event.getId() + "/register")).GET().build(),
                HttpResponse.BodyHandlers.ofString());
        csrf = getCookie(cookieManager, "XSRF-TOKEN");
        HttpResponse<String> bookResp = client.send(
                HttpRequest.newBuilder(URI.create(baseUrl + "/events/register"))
                        .header("Content-Type", "application/x-www-form-urlencoded")
                        .POST(HttpRequest.BodyPublishers.ofString(form(
                                "eventId", String.valueOf(event.getId()),
                                "studentName", "E2E Student",
                                "email", "e2e.student@campus.edu",
                                "department", "Computer Science and Engineering",
                                "tickets", "1",
                                "_csrf", csrf)))
                        .build(),
                HttpResponse.BodyHandlers.ofString());
        assertEquals(200, bookResp.statusCode());

        Registration savedReg = registrationRepository.findByEmailIgnoreCase("e2e.student@campus.edu").get(0);

        HttpResponse<byte[]> pdfResp = client.send(
                HttpRequest.newBuilder(URI.create(baseUrl + "/registrations/" + savedReg.getId() + "/pdf")).GET().build(),
                HttpResponse.BodyHandlers.ofByteArray());
        assertEquals(200, pdfResp.statusCode());
        assertTrue(new String(pdfResp.body(), 0, 5, StandardCharsets.US_ASCII).equals("%PDF-"));

        HttpResponse<byte[]> badgeResp = client.send(
                HttpRequest.newBuilder(URI.create(baseUrl + "/registrations/" + savedReg.getId() + "/badge")).GET().build(),
                HttpResponse.BodyHandlers.ofByteArray());
        assertEquals(200, badgeResp.statusCode());

        // 5. Separate admin session performs live QR door check-in
        CookieManager adminCookies = new CookieManager(null, CookiePolicy.ACCEPT_ALL);
        HttpClient adminClient = HttpClient.newBuilder().cookieHandler(adminCookies).followRedirects(HttpClient.Redirect.NEVER).build();
        adminClient.send(HttpRequest.newBuilder(URI.create(baseUrl + "/login")).GET().build(), HttpResponse.BodyHandlers.ofString());
        String adminCsrf = getCookie(adminCookies, "XSRF-TOKEN");
        adminClient.send(
                HttpRequest.newBuilder(URI.create(baseUrl + "/login"))
                        .header("Content-Type", "application/x-www-form-urlencoded")
                        .POST(HttpRequest.BodyPublishers.ofString(form(
                                "username", "superadmin",
                                "password", "AdminPass#2026",
                                "_csrf", adminCsrf)))
                        .build(),
                HttpResponse.BodyHandlers.ofString());

        adminClient.send(HttpRequest.newBuilder(URI.create(baseUrl + "/admin/scanner")).GET().build(),
                HttpResponse.BodyHandlers.ofString());
        adminCsrf = getCookie(adminCookies, "XSRF-TOKEN");

        HttpResponse<String> checkinResp = adminClient.send(
                HttpRequest.newBuilder(URI.create(baseUrl + "/api/admin/checkin"))
                        .header("Content-Type", "application/json")
                        .header("X-XSRF-TOKEN", adminCsrf)
                        .POST(HttpRequest.BodyPublishers.ofString("{\"token\":\"" + savedReg.getToken() + "\"}"))
                        .build(),
                HttpResponse.BodyHandlers.ofString());
        assertEquals(200, checkinResp.statusCode());
        assertTrue(checkinResp.body().contains("\"success\":true"));

        // 6. Student downloads certificate -> publicly verified -> admin revokes -> verification reflects REVOKED
        HttpResponse<byte[]> certResp = client.send(
                HttpRequest.newBuilder(URI.create(baseUrl + "/registrations/" + savedReg.getId() + "/certificate")).GET().build(),
                HttpResponse.BodyHandlers.ofByteArray());
        assertEquals(200, certResp.statusCode());

        Certificate cert = certificateRepository.findByRegistrationId(savedReg.getId()).orElseThrow();
        HttpResponse<String> verifyValid = client.send(
                HttpRequest.newBuilder(URI.create(baseUrl + "/api/public/certificates/verify/" + cert.getVerificationCode())).GET().build(),
                HttpResponse.BodyHandlers.ofString());
        assertEquals(200, verifyValid.statusCode());
        assertTrue(verifyValid.body().contains("\"valid\":true"));

        adminCsrf = getCookie(adminCookies, "XSRF-TOKEN");
        HttpResponse<String> revokeResp = adminClient.send(
                HttpRequest.newBuilder(URI.create(baseUrl + "/api/admin/certificates/revoke?verificationCode=" + cert.getVerificationCode()))
                        .header("X-XSRF-TOKEN", adminCsrf)
                        .POST(HttpRequest.BodyPublishers.noBody())
                        .build(),
                HttpResponse.BodyHandlers.ofString());
        assertEquals(200, revokeResp.statusCode());
        assertTrue(revokeResp.body().contains("REVOKED"));

        HttpResponse<String> verifyRevoked = client.send(
                HttpRequest.newBuilder(URI.create(baseUrl + "/api/public/certificates/verify/" + cert.getVerificationCode())).GET().build(),
                HttpResponse.BodyHandlers.ofString());
        assertEquals(200, verifyRevoked.statusCode());
        assertTrue(verifyRevoked.body().contains("\"valid\":false"));
    }

    private String getCookie(CookieManager manager, String name) {
        return manager.getCookieStore().getCookies().stream()
                .filter(c -> name.equals(c.getName()))
                .map(HttpCookie::getValue)
                .findFirst()
                .orElse(null);
    }

    private String form(String... pairs) {
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < pairs.length; i += 2) {
            if (i > 0) sb.append("&");
            sb.append(URLEncoder.encode(pairs[i], StandardCharsets.UTF_8))
              .append("=")
              .append(URLEncoder.encode(pairs[i + 1], StandardCharsets.UTF_8));
        }
        return sb.toString();
    }
}
