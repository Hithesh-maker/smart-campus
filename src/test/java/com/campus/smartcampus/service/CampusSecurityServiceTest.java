package com.campus.smartcampus.service;

import com.campus.smartcampus.config.CampusSecurityService;
import com.campus.smartcampus.entity.Event;
import com.campus.smartcampus.entity.User;
import com.campus.smartcampus.repository.UserRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.Mockito;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.authority.SimpleGrantedAuthority;

import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.when;

class CampusSecurityServiceTest {

    private UserRepository userRepository;
    private CampusSecurityService securityService;
    private Event cseEvent;
    private Event eceEvent;

    @BeforeEach
    void setUp() {
        userRepository = Mockito.mock(UserRepository.class);
        securityService = new CampusSecurityService(userRepository);

        User adminUser = new User("admin", "admin@campus.edu", "encoded", "Chief Administrator",
                "Campus Administration", "EMP-001", "ROLE_ADMIN,ROLE_SUPER_ADMIN");
        User cseCoord = new User("cse.coordinator", "cse.coordinator@campus.edu", "encoded",
                "Prof. S. Ramanathan", "Computer Science and Engineering", "FAC-018", "ROLE_COORDINATOR");
        User eceCoord = new User("ece.coordinator", "ece.coordinator@campus.edu", "encoded",
                "Dr. Ananya Sen", "Electronics and Communication Engineering", "FAC-029", "ROLE_COORDINATOR");

        when(userRepository.findByUsernameOrEmail("admin", "admin")).thenReturn(Optional.of(adminUser));
        when(userRepository.findByUsernameOrEmail("cse.coordinator", "cse.coordinator")).thenReturn(Optional.of(cseCoord));
        when(userRepository.findByUsernameOrEmail("ece.coordinator", "ece.coordinator")).thenReturn(Optional.of(eceCoord));
        when(userRepository.findAll()).thenReturn(List.of(adminUser, cseCoord, eceCoord));

        cseEvent = new Event();
        cseEvent.setId(101L);
        cseEvent.setTitle("CSE Hackathon");
        cseEvent.setDepartment("Computer Science and Engineering");

        eceEvent = new Event();
        eceEvent.setId(102L);
        eceEvent.setTitle("ECE IoT Expo");
        eceEvent.setDepartment("Electronics and Communication Engineering");
    }

    @Test
    void testAdminCanManageAllEvents() {
        Authentication adminAuth = new UsernamePasswordAuthenticationToken(
                "admin", "encoded",
                List.of(new SimpleGrantedAuthority("ROLE_ADMIN"), new SimpleGrantedAuthority("ROLE_SUPER_ADMIN"))
        );

        assertTrue(securityService.isAdmin(adminAuth));
        assertTrue(securityService.canManageEvent(adminAuth, cseEvent));
        assertTrue(securityService.canManageEvent(adminAuth, eceEvent));
        assertTrue(securityService.canDeleteEvent(adminAuth));
    }

    @Test
    void testCseCoordinatorCanManageOnlyCseEvents() {
        Authentication cseAuth = new UsernamePasswordAuthenticationToken(
                "cse.coordinator", "encoded",
                List.of(new SimpleGrantedAuthority("ROLE_COORDINATOR"))
        );

        assertTrue(securityService.isCoordinator(cseAuth));
        assertFalse(securityService.isAdmin(cseAuth));
        assertEquals("Computer Science and Engineering", securityService.getUserDepartment(cseAuth));

        assertTrue(securityService.canManageEvent(cseAuth, cseEvent));
        assertFalse(securityService.canManageEvent(cseAuth, eceEvent));
        assertFalse(securityService.canDeleteEvent(cseAuth));
    }

    @Test
    void testEceCoordinatorCanManageOnlyEceEvents() {
        Authentication eceAuth = new UsernamePasswordAuthenticationToken(
                "ece.coordinator", "encoded",
                List.of(new SimpleGrantedAuthority("ROLE_COORDINATOR"))
        );

        assertTrue(securityService.isCoordinator(eceAuth));
        assertEquals("Electronics and Communication Engineering", securityService.getUserDepartment(eceAuth));

        assertTrue(securityService.canManageEvent(eceAuth, eceEvent));
        assertFalse(securityService.canManageEvent(eceAuth, cseEvent));
        assertFalse(securityService.canDeleteEvent(eceAuth));
    }

    @Test
    void testNullOrUnauthenticatedAuthenticationDenied() {
        assertFalse(securityService.isAdmin(null));
        assertFalse(securityService.isCoordinator(null));
        assertFalse(securityService.canManageEvent(null, cseEvent));
        assertFalse(securityService.canDeleteEvent(null));
        assertNull(securityService.getUserDepartment(null));
    }

    @Test
    void testCoordinatorDirectoryList() {
        var coordinators = securityService.getAllCoordinators();
        assertNotNull(coordinators);
        assertTrue(coordinators.size() >= 3);
        assertTrue(coordinators.stream().anyMatch(c -> c.getUsername().equals("cse.coordinator")));
        assertTrue(coordinators.stream().anyMatch(c -> c.getUsername().equals("ece.coordinator")));
    }

    @Test
    void testDepartmentAcronymNormalization() {
        Authentication cseAuth = new UsernamePasswordAuthenticationToken(
                "cse.coordinator", "encoded",
                List.of(new SimpleGrantedAuthority("ROLE_COORDINATOR"))
        );

        Event eventWithAcronym = new Event();
        eventWithAcronym.setDepartment("cse");
        assertTrue(securityService.canManageEvent(cseAuth, eventWithAcronym));

        Event eventWithFullName = new Event();
        eventWithFullName.setDepartment("Computer Science and Engineering");
        assertTrue(securityService.canManageEvent(cseAuth, eventWithFullName));

        Event eventEce = new Event();
        eventEce.setDepartment("ECE");
        assertFalse(securityService.canManageEvent(cseAuth, eventEce));
    }

    @Test
    void testFailClosedOnMissingDepartmentOrNullEvent() {
        User noDeptCoord = new User("nodept.coord", "nodept@campus.edu", "encoded",
                "Unassigned Coord", "", "FAC-999", "ROLE_COORDINATOR");
        when(userRepository.findByUsernameOrEmail("nodept.coord", "nodept.coord")).thenReturn(Optional.of(noDeptCoord));

        Authentication noDeptAuth = new UsernamePasswordAuthenticationToken(
                "nodept.coord", "encoded",
                List.of(new SimpleGrantedAuthority("ROLE_COORDINATOR"))
        );

        assertNull(securityService.getUserDepartment(noDeptAuth));
        assertFalse(securityService.canManageEvent(noDeptAuth, cseEvent));
        assertFalse(securityService.canManageEvent(noDeptAuth, null));

        Authentication cseAuth = new UsernamePasswordAuthenticationToken(
                "cse.coordinator", "encoded",
                List.of(new SimpleGrantedAuthority("ROLE_COORDINATOR"))
        );
        assertFalse(securityService.canManageEvent(cseAuth, null));
    }
}
