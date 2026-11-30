package com.campus.smartcampus.service;

import com.campus.smartcampus.entity.User;
import com.campus.smartcampus.repository.UserRepository;
import org.springframework.security.core.GrantedAuthority;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.userdetails.UserDetails;
import org.springframework.security.core.userdetails.UserDetailsService;
import org.springframework.security.core.userdetails.UsernameNotFoundException;
import org.springframework.stereotype.Service;

import java.util.ArrayList;
import java.util.List;

@Service
public class CustomUserDetailsService implements UserDetailsService {

    private final UserRepository userRepository;

    public CustomUserDetailsService(UserRepository userRepository) {
        this.userRepository = userRepository;
    }

    @Override
    public UserDetails loadUserByUsername(String identifier) throws UsernameNotFoundException {
        if (identifier == null || identifier.trim().isEmpty()) {
            throw new UsernameNotFoundException("Username or email cannot be empty");
        }

        String search = identifier.trim().toLowerCase();
        User user = userRepository.findByUsernameOrEmail(search, search)
                .or(() -> userRepository.findByUsername(identifier.trim()))
                .orElseThrow(() -> new UsernameNotFoundException("User not found with username or email: " + identifier));

        List<GrantedAuthority> authorities = new ArrayList<>();
        if (user.getRole() != null) {
            String[] roles = user.getRole().split(",");
            for (String r : roles) {
                String roleName = r.trim();
                if (!roleName.startsWith("ROLE_")) {
                    roleName = "ROLE_" + roleName;
                }
                authorities.add(new SimpleGrantedAuthority(roleName));
            }
        }

        return new org.springframework.security.core.userdetails.User(
                user.getUsername(),
                user.getPassword(),
                user.isEnabled(),
                true,
                true,
                true,
                authorities
        );
    }
}
