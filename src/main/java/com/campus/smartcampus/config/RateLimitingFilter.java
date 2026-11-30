package com.campus.smartcampus.config;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

import java.io.IOException;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicInteger;

/**
 * Lightweight per-IP sliding window rate limiter protecting authentication,
 * public registration, Q&A submission, and feedback endpoints against brute-force/spam.
 */
@Component
public class RateLimitingFilter extends OncePerRequestFilter {

    private static final long WINDOW_MILLIS = 60_000L;

    private final boolean enabled;
    private final int loginLimitPerMinute;
    private final int registerLimitPerMinute;
    private final int publicPostLimitPerMinute;

    private final Map<String, WindowCounter> counters = new ConcurrentHashMap<>();

    public RateLimitingFilter(
            @Value("${app.security.rate-limit.enabled:true}") boolean enabled,
            @Value("${app.security.rate-limit.login-per-min:15}") int loginLimitPerMinute,
            @Value("${app.security.rate-limit.register-per-min:10}") int registerLimitPerMinute,
            @Value("${app.security.rate-limit.public-post-per-min:20}") int publicPostLimitPerMinute) {
        this.enabled = enabled;
        this.loginLimitPerMinute = loginLimitPerMinute;
        this.registerLimitPerMinute = registerLimitPerMinute;
        this.publicPostLimitPerMinute = publicPostLimitPerMinute;
    }

    @Override
    protected void doFilterInternal(
            HttpServletRequest request,
            HttpServletResponse response,
            FilterChain filterChain) throws ServletException, IOException {

        if (!enabled || !HttpMethod.POST.matches(request.getMethod())) {
            filterChain.doFilter(request, response);
            return;
        }

        String uri = request.getRequestURI();
        Integer limit = resolveLimit(uri);
        if (limit == null) {
            filterChain.doFilter(request, response);
            return;
        }

        String clientIp = extractClientIp(request);
        String key = clientIp + "::" + bucketKey(uri);
        long now = System.currentTimeMillis();

        if (counters.size() > 10_000) {
            counters.entrySet().removeIf(e -> now - e.getValue().windowStart > WINDOW_MILLIS);
        }

        WindowCounter counter = counters.compute(key, (k, existing) -> {
            if (existing == null || now - existing.windowStart >= WINDOW_MILLIS) {
                return new WindowCounter(now);
            }
            return existing;
        });

        int count = counter.hits.incrementAndGet();
        if (count > limit) {
            response.setStatus(HttpStatus.TOO_MANY_REQUESTS.value());
            response.setHeader("Retry-After", "60");
            response.setContentType(MediaType.APPLICATION_JSON_VALUE);
            response.getWriter().write("{\"status\":429,\"error\":\"Too Many Requests\",\"message\":\"Rate limit exceeded. Please try again later.\"}");
            return;
        }

        filterChain.doFilter(request, response);
    }

    public void reset() {
        counters.clear();
    }

    private Integer resolveLimit(String uri) {
        if ("/login".equals(uri)) return loginLimitPerMinute;
        if ("/register".equals(uri)) return registerLimitPerMinute;
        if ("/api/feedback".equals(uri) || (uri.startsWith("/api/events/") && uri.endsWith("/questions"))) {
            return publicPostLimitPerMinute;
        }
        return null;
    }

    private String bucketKey(String uri) {
        if (uri.startsWith("/api/events/") && uri.endsWith("/questions")) {
            return "/api/events/*/questions";
        }
        return uri;
    }

    private String extractClientIp(HttpServletRequest request) {
        String forwarded = request.getHeader("X-Forwarded-For");
        if (forwarded != null && !forwarded.isBlank()) {
            return forwarded.split(",")[0].trim();
        }
        return request.getRemoteAddr() != null ? request.getRemoteAddr() : "unknown";
    }

    private static final class WindowCounter {
        final long windowStart;
        final AtomicInteger hits = new AtomicInteger(0);

        WindowCounter(long windowStart) {
            this.windowStart = windowStart;
        }
    }
}
