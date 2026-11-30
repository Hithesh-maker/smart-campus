package com.campus.smartcampus.config;

import com.campus.smartcampus.entity.Event;
import com.campus.smartcampus.entity.Registration;
import com.campus.smartcampus.entity.User;
import com.campus.smartcampus.repository.UserRepository;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.security.authentication.AnonymousAuthenticationToken;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.GrantedAuthority;
import org.springframework.stereotype.Service;

import java.util.List;
import java.util.Optional;

@Service("campusSecurityService")
public class CampusSecurityService {

    private final UserRepository userRepository;

    @Autowired
    public CampusSecurityService(UserRepository userRepository) {
        this.userRepository = userRepository;
    }

    public CampusSecurityService() {
        this(null);
    }

    public boolean isAuthenticated(Authentication auth) {
        return auth != null
                && auth.isAuthenticated()
                && !(auth instanceof AnonymousAuthenticationToken)
                && !"anonymousUser".equals(auth.getName());
    }

    public boolean isAdmin(Authentication auth) {
        if (!isAuthenticated(auth)) return false;
        return auth.getAuthorities().stream()
                .map(GrantedAuthority::getAuthority)
                .anyMatch(a -> a.equals("ROLE_ADMIN") || a.equals("ROLE_SUPER_ADMIN"));
    }

    public boolean isSuperAdmin(Authentication auth) {
        if (!isAuthenticated(auth)) return false;
        return auth.getAuthorities().stream()
                .map(GrantedAuthority::getAuthority)
                .anyMatch(a -> a.equals("ROLE_SUPER_ADMIN"));
    }

    public boolean isCoordinator(Authentication auth) {
        if (!isAuthenticated(auth)) return false;
        return auth.getAuthorities().stream()
                .map(GrantedAuthority::getAuthority)
                .anyMatch(a -> a.equals("ROLE_COORDINATOR"));
    }

    public Optional<User> getAuthenticatedUser(Authentication auth) {
        if (!isAuthenticated(auth) || userRepository == null) {
            return Optional.empty();
        }
        String principalName = auth.getName();
        return userRepository.findByUsernameOrEmail(principalName, principalName)
                .filter(User::isEnabled);
    }

    public String getUserDepartment(Authentication auth) {
        if (!isAuthenticated(auth)) return null;
        return getAuthenticatedUser(auth)
                .map(User::getDepartment)
                .map(String::trim)
                .filter(d -> !d.isBlank())
                .orElse(null);
    }

    public static String normalizeDepartment(String dept) {
        if (dept == null) return "";
        String clean = dept.trim().toLowerCase();
        if (clean.equals("cse") || clean.contains("computer science")) {
            return "computer science and engineering";
        }
        if (clean.equals("ece") || clean.contains("electronics and communication") || clean.contains("electronics & communication")) {
            return "electronics and communication engineering";
        }
        if (clean.equals("it") || clean.contains("information tech")) {
            return "information technology";
        }
        if (clean.equals("eee") || clean.contains("electrical and electronics") || clean.contains("electrical & electronics")) {
            return "electrical and electronics engineering";
        }
        if (clean.equals("mech") || clean.contains("mechanical")) {
            return "mechanical engineering";
        }
        if (clean.equals("civil")) {
            return "civil engineering";
        }
        if (clean.equals("ai & ds") || clean.equals("aids") || clean.contains("artificial intelligence")) {
            return "artificial intelligence and data science";
        }
        return clean;
    }

    public boolean canManageEvent(Authentication auth, Event event) {
        if (!isAuthenticated(auth) || event == null) return false;
        if (isAdmin(auth)) return true;
        if (isCoordinator(auth)) {
            String userDept = getUserDepartment(auth);
            if (userDept == null || userDept.isBlank() || event.getDepartment() == null || event.getDepartment().isBlank()) {
                return false;
            }
            return normalizeDepartment(userDept).equals(normalizeDepartment(event.getDepartment()));
        }
        return false;
    }

    public boolean canManageRegistration(Authentication auth, Registration registration) {
        if (!isAuthenticated(auth) || registration == null) return false;
        if (isAdmin(auth)) return true;
        if (isCoordinator(auth)) {
            return registration.getEvent() != null && canManageEvent(auth, registration.getEvent());
        }
        return false;
    }

    public boolean canAccessRegistration(Authentication auth, Registration registration) {
        if (!isAuthenticated(auth) || registration == null) return false;
        if (canManageRegistration(auth, registration)) return true;
        if (registration.getEmail() == null || registration.getEmail().isBlank()) return false;
        Optional<User> userOpt = getAuthenticatedUser(auth);
        if (userOpt.isEmpty() || userOpt.get().getEmail() == null) {
            return false;
        }
        return userOpt.get().getEmail().trim().equalsIgnoreCase(registration.getEmail().trim());
    }

    public boolean canDeleteEvent(Authentication auth) {
        return isSuperAdmin(auth);
    }

    public List<CoordinatorProfile> getAllCoordinators() {
        if (userRepository == null) {
            return List.of();
        }
        return userRepository.findAll().stream()
                .filter(u -> u.getRole() != null && (
                        u.getRole().contains("COORDINATOR")
                        || u.getRole().contains("ADMIN")
                        || u.getRole().contains("SUPER_ADMIN")))
                .map(u -> new CoordinatorProfile(
                        u.getFullName(),
                        u.getEmail(),
                        u.getUsername(),
                        u.getDepartment(),
                        u.getRole(),
                        u.isEnabled() ? "ACTIVE" : "DISABLED"
                ))
                .toList();
    }

    public static class CoordinatorProfile {
        private final String name;
        private final String email;
        private final String username;
        private final String department;
        private final String role;
        private final String status;

        public CoordinatorProfile(String name, String email, String username, String department, String role, String status) {
            this.name = name;
            this.email = email;
            this.username = username;
            this.department = department;
            this.role = role;
            this.status = status;
        }

        public String getName() { return name; }
        public String getEmail() { return email; }
        public String getUsername() { return username; }
        public String getDepartment() { return department; }
        public String getRole() { return role; }
        public String getStatus() { return status; }
        public boolean isCanDelete() {
            return role != null && role.contains("SUPER_ADMIN");
        }
    }
}
