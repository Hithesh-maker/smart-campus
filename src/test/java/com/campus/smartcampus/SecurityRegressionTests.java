package com.campus.smartcampus;

import com.campus.smartcampus.entity.Event;
import com.campus.smartcampus.entity.Question;
import com.campus.smartcampus.entity.Registration;
import com.campus.smartcampus.entity.Team;
import com.campus.smartcampus.entity.TeamMember;
import com.campus.smartcampus.entity.User;
import com.campus.smartcampus.repository.*;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.web.servlet.MockMvc;

import java.time.LocalDate;
import java.time.LocalTime;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@SpringBootTest
@AutoConfigureMockMvc
class SecurityRegressionTests {

    @Autowired private MockMvc mockMvc;
    @Autowired private UserRepository userRepository;
    @Autowired private EventRepository eventRepository;
    @Autowired private RegistrationRepository registrationRepository;
    @Autowired private QuestionRepository questionRepository;
    @Autowired private TeamRepository teamRepository;
    @Autowired private CertificateRepository certificateRepository;
    @Autowired private FeedbackRepository feedbackRepository;
    @Autowired private NotificationLogRepository notificationLogRepository;
    @Autowired private PasswordEncoder passwordEncoder;

    private Event cseEvent;
    private Event eceEvent;
    private Registration studentBReg;
    private Registration studentAReg;
    private Question cseQuestion;
    private Team cseTeam;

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

        userRepository.save(new User("superadmin", "superadmin@campus.edu", passwordEncoder.encode("StrongPass#1"),
                "Super Admin", "Campus Administration", "EMP-001", "ROLE_ADMIN,ROLE_SUPER_ADMIN"));
        userRepository.save(new User("ece.coord", "ece.coord@campus.edu", passwordEncoder.encode("StrongPass#2"),
                "ECE Coord", "Electronics and Communication Engineering", "FAC-029", "ROLE_COORDINATOR"));
        userRepository.save(new User("cse.coord", "cse.coord@campus.edu", passwordEncoder.encode("StrongPass#3"),
                "CSE Coord", "Computer Science and Engineering", "FAC-018", "ROLE_COORDINATOR"));
        userRepository.save(new User("nodept.coord", "nodept.coord@campus.edu", passwordEncoder.encode("StrongPass#4"),
                "No Dept Coord", "", "FAC-099", "ROLE_COORDINATOR"));
        userRepository.save(new User("student.a", "studenta@campus.edu", passwordEncoder.encode("StrongPass#5"),
                "Student Alpha", "Computer Science and Engineering", "23UECS001", "ROLE_STUDENT"));
        userRepository.save(new User("student.b", "studentb@campus.edu", passwordEncoder.encode("StrongPass#6"),
                "Student Beta", "Electronics and Communication Engineering", "23UEEC002", "ROLE_STUDENT"));

        cseEvent = new Event();
        cseEvent.setTitle("CSE Cloud Security Summit");
        cseEvent.setDescription("Deep dive into cloud native defense and IAM architecture.");
        cseEvent.setDepartment("Computer Science and Engineering");
        cseEvent.setDate(LocalDate.now().plusDays(10));
        cseEvent.setTime(LocalTime.of(10, 0));
        cseEvent.setVenue("Tech Hall 1");
        cseEvent.setType("Workshop");
        cseEvent.setCapacity(50);
        cseEvent.setRegistrationType("INDIVIDUAL");
        cseEvent = eventRepository.save(cseEvent);

        eceEvent = new Event();
        eceEvent.setTitle("ECE VLSI Design Forum");
        eceEvent.setDescription("Hardware verification and physical design methodologies workshop.");
        eceEvent.setDepartment("Electronics and Communication Engineering");
        eceEvent.setDate(LocalDate.now().plusDays(12));
        eceEvent.setTime(LocalTime.of(11, 0));
        eceEvent.setVenue("ECE Seminar Hall");
        eceEvent.setType("Seminar");
        eceEvent.setCapacity(40);
        eceEvent.setRegistrationType("INDIVIDUAL");
        eceEvent = eventRepository.save(eceEvent);

        studentAReg = new Registration();
        studentAReg.setEventId(cseEvent.getId());
        studentAReg.setEvent(cseEvent);
        studentAReg.setStudentName("Student Alpha");
        studentAReg.setEmail("studenta@campus.edu");
        studentAReg.setDepartment("Computer Science and Engineering");
        studentAReg.setTickets(1);
        studentAReg.setStatus("CHECKED_IN");
        studentAReg.setToken("SC-E1-AAAAAAAA1111");
        studentAReg = registrationRepository.save(studentAReg);

        studentBReg = new Registration();
        studentBReg.setEventId(cseEvent.getId());
        studentBReg.setEvent(cseEvent);
        studentBReg.setStudentName("Student Beta");
        studentBReg.setEmail("studentb@campus.edu");
        studentBReg.setDepartment("Electronics and Communication Engineering");
        studentBReg.setTickets(1);
        studentBReg.setStatus("CHECKED_IN");
        studentBReg.setToken("SC-E1-BBBBBBBB2222");
        studentBReg = registrationRepository.save(studentBReg);

        cseQuestion = questionRepository.save(
                new Question(cseEvent.getId(), "Student Alpha", "CSE", "How are secrets managed?"));

        cseTeam = new Team("SecureSquad", cseEvent, "TEAM-SEC01", "Student Beta", "studentb@campus.edu", "ECE");
        cseTeam.addMember(new TeamMember("Student Beta", "studentb@campus.edu", "ECE", "LEADER", studentBReg.getId()));
        cseTeam = teamRepository.save(cseTeam);
    }

    @Test
    @DisplayName("CRITICAL: Public /register ignores supplied admin role and always persists ROLE_STUDENT")
    void publicRegistrationCannotEscalateRole() throws Exception {
        mockMvc.perform(post("/register")
                        .with(csrf())
                        .param("fullName", "Attacker User")
                        .param("email", "attacker@campus.edu")
                        .param("username", "attacker")
                        .param("password", "Pass1234")
                        .param("confirmPassword", "Pass1234")
                        .param("department", "Computer Science and Engineering")
                        .param("registerNumber", "23UECS999")
                        .param("role", "ROLE_SUPER_ADMIN"))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/login?registered=true"));

        User persisted = userRepository.findByUsername("attacker").orElseThrow();
        assertEquals("ROLE_STUDENT", persisted.getRole());
    }

    @Test
    @DisplayName("CRITICAL: Staff creation restricted strictly to SUPER_ADMIN")
    void staffCreationRequiresSuperAdmin() throws Exception {
        mockMvc.perform(post("/admin/users/create")
                        .with(user("student.a").roles("STUDENT"))
                        .with(csrf())
                        .param("fullName", "Rogue Coord")
                        .param("email", "rogue@campus.edu")
                        .param("username", "rogue")
                        .param("password", "Pass12345")
                        .param("confirmPassword", "Pass12345")
                        .param("department", "Computer Science and Engineering")
                        .param("role", "ROLE_COORDINATOR"))
                .andExpect(status().isForbidden());

        mockMvc.perform(post("/api/admin/users")
                        .with(user("ece.coord").roles("COORDINATOR"))
                        .with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"fullName":"Rogue Admin","email":"ra@campus.edu","username":"roguea",
                                 "password":"Password123","confirmPassword":"Password123",
                                 "department":"ECE","role":"ROLE_ADMIN"}
                                """))
                .andExpect(status().isForbidden());

        mockMvc.perform(post("/api/admin/users")
                        .with(user("superadmin").roles("ADMIN", "SUPER_ADMIN"))
                        .with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"fullName":"New IT Coord","email":"it.coord@campus.edu","username":"it.coord",
                                 "password":"Password123","confirmPassword":"Password123",
                                 "department":"Information Technology","role":"ROLE_COORDINATOR"}
                                """))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.role").value("ROLE_COORDINATOR"));
    }

    @Test
    @DisplayName("CRITICAL: Unauthenticated callers cannot download PDFs, badges, certificates, or view bookings")
    void unauthenticatedPrivateAccessDenied() throws Exception {
        mockMvc.perform(get("/registrations/" + studentBReg.getId() + "/pdf")).andExpect(status().is3xxRedirection());
        mockMvc.perform(get("/registrations/" + studentBReg.getId() + "/badge")).andExpect(status().is3xxRedirection());
        mockMvc.perform(get("/registrations/" + studentBReg.getId() + "/certificate")).andExpect(status().is3xxRedirection());
        mockMvc.perform(get("/my-registrations")).andExpect(status().is3xxRedirection());
        mockMvc.perform(get("/api/registrations")).andExpect(status().is3xxRedirection());
    }

    @Test
    @DisplayName("CRITICAL: Student A cannot access, download, or cancel Student B's passes or team roster (IDOR)")
    void studentIdorBlockedAcrossAllEndpoints() throws Exception {
        var studentA = user("student.a").roles("STUDENT");

        // Cannot enumerate another student via ?email=
        mockMvc.perform(get("/my-registrations")
                        .param("email", "studentb@campus.edu")
                        .with(studentA))
                .andExpect(status().isForbidden());

        // Cannot download another student's PDF pass, badge, certificate, or token pass
        mockMvc.perform(get("/registrations/" + studentBReg.getId() + "/pdf").with(studentA))
                .andExpect(status().isForbidden());
        mockMvc.perform(get("/registrations/" + studentBReg.getId() + "/badge").with(studentA))
                .andExpect(status().isForbidden());
        mockMvc.perform(get("/registrations/" + studentBReg.getId() + "/certificate").with(studentA))
                .andExpect(status().isForbidden());
        mockMvc.perform(get("/registrations/pass/" + studentBReg.getToken() + "/pdf").with(studentA))
                .andExpect(status().isForbidden());

        // Cannot cancel another student's registration
        mockMvc.perform(post("/my-registrations/cancel/" + studentBReg.getId())
                        .with(studentA)
                        .with(csrf()))
                .andExpect(status().isForbidden());
        assertEquals("CHECKED_IN", registrationRepository.findById(studentBReg.getId()).orElseThrow().getStatus());

        // Cannot view another team's roster
        mockMvc.perform(get("/registration/team-success/" + cseTeam.getTeamCode()).with(studentA))
                .andExpect(status().isForbidden());

        // Student A CAN access their own pass, badge, certificate, and team member Student B can access team roster
        mockMvc.perform(get("/registrations/" + studentAReg.getId() + "/pdf").with(studentA))
                .andExpect(status().isOk())
                .andExpect(content().contentType(MediaType.APPLICATION_PDF));
        mockMvc.perform(get("/registrations/" + studentAReg.getId() + "/badge").with(studentA))
                .andExpect(status().isOk());
        mockMvc.perform(get("/registrations/" + studentAReg.getId() + "/certificate").with(studentA))
                .andExpect(status().isOk());
        mockMvc.perform(get("/registration/team-success/" + cseTeam.getTeamCode())
                        .with(user("student.b").roles("STUDENT")))
                .andExpect(status().isOk());
    }

    @Test
    @DisplayName("HIGH: DB-backed department isolation blocks ECE coordinator from CSE resources and fails closed when dept is empty")
    void coordinatorDepartmentIsolationEnforced() throws Exception {
        var eceCoord = user("ece.coord").roles("COORDINATOR");
        var noDeptCoord = user("nodept.coord").roles("COORDINATOR");

        // Cross-department MVC & Scanner blocks
        mockMvc.perform(get("/admin/events/edit/" + cseEvent.getId()).with(eceCoord)).andExpect(status().isForbidden());
        mockMvc.perform(get("/admin/events/" + cseEvent.getId() + "/registrations").with(eceCoord)).andExpect(status().isForbidden());
        mockMvc.perform(get("/admin/events/" + cseEvent.getId() + "/export-csv").with(eceCoord)).andExpect(status().isForbidden());
        mockMvc.perform(get("/admin/events/" + cseEvent.getId() + "/feedback").with(eceCoord)).andExpect(status().isForbidden());
        mockMvc.perform(post("/admin/registrations/" + studentAReg.getId() + "/toggle-checkin")
                .with(eceCoord).with(csrf())).andExpect(status().isForbidden());

        // Cross-department REST blocks (Events, Registrations, Scanner, Q&A Moderation)
        mockMvc.perform(put("/api/events/" + cseEvent.getId())
                        .with(eceCoord).with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"title":"Hijacked CSE Event","description":"Unauthorized cross department edit attempt",
                                 "department":"Computer Science and Engineering","date":"2027-01-15","time":"10:00:00",
                                 "venue":"Hall","type":"Workshop","capacity":50}
                                """))
                .andExpect(status().isForbidden());

        mockMvc.perform(post("/api/events")
                        .with(eceCoord).with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"title":"Spoofed CSE Event","description":"Coordinator trying to inject into CSE department",
                                 "department":"Computer Science and Engineering","date":"2027-01-15","time":"10:00:00",
                                 "venue":"Hall","type":"Workshop","capacity":50}
                                """))
                .andExpect(status().isForbidden());

        mockMvc.perform(get("/api/registrations/event/" + cseEvent.getId()).with(eceCoord)).andExpect(status().isForbidden());
        mockMvc.perform(get("/api/registrations/" + studentAReg.getId()).with(eceCoord)).andExpect(status().isForbidden());

        mockMvc.perform(post("/api/admin/checkin")
                        .with(eceCoord).with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"token\":\"" + studentAReg.getToken() + "\"}"))
                .andExpect(status().isForbidden());

        mockMvc.perform(post("/api/events/" + cseEvent.getId() + "/questions/" + cseQuestion.getId() + "/toggle-answered")
                        .with(eceCoord).with(csrf()))
                .andExpect(status().isForbidden());

        // Super-admin-only routes blocked for coordinators
        mockMvc.perform(get("/admin/analytics").with(eceCoord)).andExpect(status().isForbidden());
        mockMvc.perform(get("/admin/notifications").with(eceCoord)).andExpect(status().isForbidden());
        mockMvc.perform(delete("/api/events/" + eceEvent.getId()).with(eceCoord).with(csrf())).andExpect(status().isForbidden());

        // Coordinator CANNOT modify events/scanner if DB department is empty (fail-closed)
        mockMvc.perform(get("/admin/events").with(noDeptCoord)).andExpect(status().isForbidden());
        mockMvc.perform(get("/admin/scanner").with(noDeptCoord)).andExpect(status().isForbidden());
        mockMvc.perform(get("/api/registrations").with(noDeptCoord)).andExpect(status().isForbidden());

        // ECE coordinator CAN access and scan their own department's event
        mockMvc.perform(get("/admin/events/edit/" + eceEvent.getId()).with(eceCoord)).andExpect(status().isOk());
        Registration eceReg = new Registration();
        eceReg.setEventId(eceEvent.getId());
        eceReg.setEvent(eceEvent);
        eceReg.setStudentName("ECE Attendee");
        eceReg.setEmail("ece.attendee@campus.edu");
        eceReg.setDepartment("Electronics and Communication Engineering");
        eceReg.setTickets(1);
        eceReg.setStatus("CONFIRMED");
        eceReg.setToken("SC-E2-ECECHECKIN11");
        eceReg = registrationRepository.save(eceReg);

        mockMvc.perform(post("/api/admin/checkin")
                        .with(eceCoord).with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"token\":\"" + eceReg.getToken() + "\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.success").value(true));
    }

    @Test
    @DisplayName("HIGH: CSRF protection is strictly enforced on state-changing browser and /api/** endpoints")
    void csrfProtectionEnforcedIncludingApi() throws Exception {
        var admin = user("superadmin").roles("ADMIN", "SUPER_ADMIN");
        var student = user("student.a").roles("STUDENT");

        // Missing CSRF token must be rejected with 403 Forbidden
        mockMvc.perform(post("/api/events")
                        .with(admin)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"title":"No CSRF Event","description":"Should be blocked without CSRF token",
                                 "department":"CSE","date":"2027-01-15","time":"10:00:00",
                                 "venue":"Hall","type":"Workshop","capacity":50}
                                """))
                .andExpect(status().isForbidden());

        mockMvc.perform(post("/api/admin/checkin")
                        .with(admin)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"token\":\"SC-E1-AAAAAAAA1111\"}"))
                .andExpect(status().isForbidden());

        mockMvc.perform(post("/api/events/" + cseEvent.getId() + "/questions")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"studentName\":\"Guest\",\"content\":\"No CSRF test\"}"))
                .andExpect(status().isForbidden());

        mockMvc.perform(post("/my-registrations/cancel/" + studentAReg.getId()).with(student))
                .andExpect(status().isForbidden());

        // Valid CSRF token succeeds
        mockMvc.perform(post("/api/events/" + cseEvent.getId() + "/questions")
                        .with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"studentName\":\"Guest\",\"department\":\"CSE\",\"content\":\"CSRF included question\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.questionText").value("CSRF included question"))
                .andExpect(jsonPath("$.content").value("CSRF included question"));
    }
}
