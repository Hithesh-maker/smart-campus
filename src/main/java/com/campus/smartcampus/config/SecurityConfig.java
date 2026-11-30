package com.campus.smartcampus.config;

import com.campus.smartcampus.service.CustomUserDetailsService;
import org.springframework.boot.web.servlet.FilterRegistrationBean;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.HttpMethod;
import org.springframework.security.config.annotation.method.configuration.EnableMethodSecurity;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.authentication.UsernamePasswordAuthenticationFilter;
import org.springframework.security.web.csrf.CookieCsrfTokenRepository;
import org.springframework.security.web.csrf.CsrfTokenRequestAttributeHandler;

@Configuration
@EnableMethodSecurity
public class SecurityConfig {

    private final CustomUserDetailsService customUserDetailsService;
    private final CustomAuthenticationSuccessHandler customAuthenticationSuccessHandler;
    private final RateLimitingFilter rateLimitingFilter;

    public SecurityConfig(
            CustomUserDetailsService customUserDetailsService,
            CustomAuthenticationSuccessHandler customAuthenticationSuccessHandler,
            RateLimitingFilter rateLimitingFilter) {
        this.customUserDetailsService = customUserDetailsService;
        this.customAuthenticationSuccessHandler = customAuthenticationSuccessHandler;
        this.rateLimitingFilter = rateLimitingFilter;
    }

    @Bean
    public FilterRegistrationBean<RateLimitingFilter> disableAutoFilterRegistration(RateLimitingFilter filter) {
        FilterRegistrationBean<RateLimitingFilter> reg = new FilterRegistrationBean<>(filter);
        reg.setEnabled(false);
        return reg;
    }

    @Bean
    public PasswordEncoder passwordEncoder() {
        return new BCryptPasswordEncoder();
    }

    @Bean
    public SecurityFilterChain securityFilterChain(HttpSecurity http) throws Exception {
        CsrfTokenRequestAttributeHandler csrfRequestHandler = new CsrfTokenRequestAttributeHandler();
        // Force eager token materialization so browser forms & fetch requests receive XSRF-TOKEN consistently
        csrfRequestHandler.setCsrfRequestAttributeName(null);

        http
            .userDetailsService(customUserDetailsService)
            .addFilterBefore(rateLimitingFilter, UsernamePasswordAuthenticationFilter.class)
            .csrf(csrf -> csrf
                .csrfTokenRepository(CookieCsrfTokenRepository.withHttpOnlyFalse())
                .csrfTokenRequestHandler(csrfRequestHandler)
            )
            .authorizeHttpRequests(auth -> auth

                // Static resources & PWA assets
                .requestMatchers(
                    "/css/**",
                    "/js/**",
                    "/images/**",
                    "/favicon.ico",
                    "/manifest.json",
                    "/sw.js",
                    "/icons/**"
                ).permitAll()

                // Public HTML pages (strictly read-only discovery, verification, login, student self-registration)
                .requestMatchers(
                    "/",
                    "/login",
                    "/register",
                    "/register/**",
                    "/events",
                    "/events/*",
                    "/events/*/feedback",
                    "/events/*/calendar.ics",
                    "/verify/certificate",
                    "/verify/certificate/**",
                    "/error",
                    "/error/**"
                ).permitAll()

                // Public observability health & info probes
                .requestMatchers(HttpMethod.GET, "/actuator/health", "/actuator/health/**", "/actuator/info").permitAll()
                .requestMatchers("/actuator/**").hasRole("SUPER_ADMIN")

                // Public REST APIs (read-only event discovery, public certificate verification, interactive Q&A/feedback)
                .requestMatchers(HttpMethod.GET, "/api/events", "/api/events/**").permitAll()
                .requestMatchers(HttpMethod.POST, "/api/events/*/questions").permitAll()
                .requestMatchers(HttpMethod.POST, "/api/events/questions/*/upvote", "/api/events/*/questions/*/upvote").permitAll()
                .requestMatchers(HttpMethod.GET, "/api/feedback/event/**").permitAll()
                .requestMatchers(HttpMethod.POST, "/api/feedback").permitAll()
                .requestMatchers(HttpMethod.GET, "/api/public/certificates/verify/**").permitAll()

                // Authenticated student & pass workflows (strict ownership/staff enforcement in controllers & services)
                .requestMatchers(
                    "/student/**",
                    "/events/*/register",
                    "/events/register",
                    "/events/waitlist",
                    "/events/*/register/team",
                    "/registration/**",
                    "/registrations/**",
                    "/my-registrations",
                    "/my-registrations/**"
                ).authenticated()

                // High-privilege super-admin controls
                .requestMatchers(
                    "/admin/events/delete/**",
                    "/admin/analytics",
                    "/admin/notifications",
                    "/admin/users/**",
                    "/admin/feedback/delete/**"
                ).hasRole("SUPER_ADMIN")
                .requestMatchers("/api/admin/notifications/**", "/api/admin/users/**", "/api/admin/certificates/**").hasRole("SUPER_ADMIN")
                .requestMatchers(HttpMethod.DELETE, "/api/events/**").hasRole("SUPER_ADMIN")
                .requestMatchers(HttpMethod.DELETE, "/api/feedback/**").hasRole("SUPER_ADMIN")

                // Protected REST APIs for Admin and Coordinators (department-isolated in controllers/services)
                .requestMatchers(HttpMethod.POST, "/api/events/*/questions/*/toggle-answered", "/api/events/questions/*/toggle-answered")
                    .hasAnyRole("ADMIN", "SUPER_ADMIN", "COORDINATOR")
                .requestMatchers(HttpMethod.POST, "/api/events").hasAnyRole("ADMIN", "SUPER_ADMIN", "COORDINATOR")
                .requestMatchers(HttpMethod.PUT, "/api/events/**").hasAnyRole("ADMIN", "SUPER_ADMIN", "COORDINATOR")
                .requestMatchers("/api/registrations/**").hasAnyRole("ADMIN", "SUPER_ADMIN", "COORDINATOR")
                .requestMatchers("/api/admin/**").hasAnyRole("ADMIN", "SUPER_ADMIN", "COORDINATOR")

                // General admin dashboard and scanner
                .requestMatchers("/admin/**").hasAnyRole("ADMIN", "SUPER_ADMIN", "COORDINATOR")

                .anyRequest().authenticated()
            )
            .formLogin(form -> form
                .loginPage("/login")
                .loginProcessingUrl("/login")
                .successHandler(customAuthenticationSuccessHandler)
                .failureUrl("/login?error=true")
                .permitAll()
            )
            .logout(logout -> logout
                .logoutSuccessUrl("/")
                .permitAll()
            );

        return http.build();
    }
}
