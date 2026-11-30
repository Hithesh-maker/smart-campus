package com.campus.smartcampus.service;

import com.campus.smartcampus.dto.StaffUserCreateDto;
import com.campus.smartcampus.dto.UserRegistrationDto;
import com.campus.smartcampus.entity.User;
import com.campus.smartcampus.repository.UserRepository;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.authentication.AnonymousAuthenticationToken;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.Optional;
import java.util.Set;

@Service
public class UserService {

    private static final Set<String> ALLOWED_STAFF_ROLES = Set.of(
            "ROLE_COORDINATOR",
            "ROLE_ADMIN",
            "ROLE_SUPER_ADMIN"
    );

    private final UserRepository userRepository;
    private final PasswordEncoder passwordEncoder;

    public UserService(UserRepository userRepository, PasswordEncoder passwordEncoder) {
        this.userRepository = userRepository;
        this.passwordEncoder = passwordEncoder;
    }

    @Transactional
    public User registerUser(UserRegistrationDto dto) {
        if (!dto.getPassword().equals(dto.getConfirmPassword())) {
            throw new IllegalArgumentException("Passwords do not match");
        }

        String normalizedUsername = dto.getUsername().trim();
        String normalizedEmail = dto.getEmail().trim().toLowerCase();

        if (userRepository.existsByUsername(normalizedUsername)) {
            throw new IllegalArgumentException("Username '" + normalizedUsername + "' is already taken");
        }

        if (userRepository.existsByEmail(normalizedEmail)) {
            throw new IllegalArgumentException("Email address '" + normalizedEmail + "' is already registered");
        }

        // Public self-registration is strictly locked to ROLE_STUDENT regardless of client input
        User user = new User();
        user.setFullName(dto.getFullName().trim());
        user.setEmail(normalizedEmail);
        user.setUsername(normalizedUsername);
        user.setPassword(passwordEncoder.encode(dto.getPassword()));
        user.setDepartment(dto.getDepartment().trim());
        user.setRegisterNumber(dto.getRegisterNumber() != null ? dto.getRegisterNumber().trim() : null);
        user.setRole("ROLE_STUDENT");
        user.setEnabled(true);

        return userRepository.save(user);
    }

    @PreAuthorize("hasRole('SUPER_ADMIN')")
    @Transactional
    public User createStaffUser(StaffUserCreateDto dto) {
        if (!dto.getPassword().equals(dto.getConfirmPassword())) {
            throw new IllegalArgumentException("Passwords do not match");
        }

        String normalizedUsername = dto.getUsername().trim();
        String normalizedEmail = dto.getEmail().trim().toLowerCase();

        if (userRepository.existsByUsername(normalizedUsername)) {
            throw new IllegalArgumentException("Username '" + normalizedUsername + "' is already taken");
        }

        if (userRepository.existsByEmail(normalizedEmail)) {
            throw new IllegalArgumentException("Email address '" + normalizedEmail + "' is already registered");
        }

        String requestedRole = dto.getRole() != null ? dto.getRole().trim().toUpperCase() : "";
        if (!requestedRole.startsWith("ROLE_")) {
            requestedRole = "ROLE_" + requestedRole;
        }
        if (!ALLOWED_STAFF_ROLES.contains(requestedRole)) {
            throw new IllegalArgumentException("Unsupported staff role: " + dto.getRole());
        }

        String dept = dto.getDepartment() != null ? dto.getDepartment().trim() : "";
        if ("ROLE_COORDINATOR".equals(requestedRole) && dept.isBlank()) {
            throw new IllegalArgumentException("Department is required for coordinator accounts");
        }

        String persistedRole = "ROLE_SUPER_ADMIN".equals(requestedRole)
                ? "ROLE_ADMIN,ROLE_SUPER_ADMIN"
                : requestedRole;

        User user = new User();
        user.setFullName(dto.getFullName().trim());
        user.setEmail(normalizedEmail);
        user.setUsername(normalizedUsername);
        user.setPassword(passwordEncoder.encode(dto.getPassword()));
        user.setDepartment(dept.isBlank() ? "Campus Administration" : dept);
        user.setRegisterNumber(dto.getRegisterNumber() != null ? dto.getRegisterNumber().trim() : null);
        user.setRole(persistedRole);
        user.setEnabled(true);

        return userRepository.save(user);
    }

    public Optional<User> findByUsername(String username) {
        return userRepository.findByUsername(username);
    }

    public Optional<User> findByEmail(String email) {
        return userRepository.findByEmail(email);
    }

    public Optional<User> findByUsernameOrEmail(String identifier) {
        return userRepository.findByUsernameOrEmail(identifier, identifier);
    }

    public Optional<User> getCurrentUser() {
        Authentication auth = SecurityContextHolder.getContext().getAuthentication();
        if (auth == null || !auth.isAuthenticated() || auth instanceof AnonymousAuthenticationToken
                || "anonymousUser".equals(auth.getName())) {
            return Optional.empty();
        }
        return findByUsernameOrEmail(auth.getName());
    }
}
