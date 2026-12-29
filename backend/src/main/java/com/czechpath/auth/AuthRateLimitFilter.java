package com.czechpath.auth;

import io.github.bucket4j.Bandwidth;
import io.github.bucket4j.Bucket;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import java.time.Duration;
import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.Map;
import org.springframework.http.HttpMethod;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

@Component
public class AuthRateLimitFilter extends OncePerRequestFilter {
    private static final int MAX_BUCKETS = 4096;
    private final Map<String, Bucket> buckets = new LinkedHashMap<>(128, 0.75f, true);

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response,
                                    FilterChain filterChain) throws ServletException, IOException {
        if (!HttpMethod.POST.matches(request.getMethod()) || !isLimitedPath(request.getRequestURI())) {
            filterChain.doFilter(request, response);
            return;
        }
        String path = request.getRequestURI();
        int capacity = path.endsWith("/login") ? 10
                : path.matches("^/api/voice/practice/[0-9]+$") ? 20 : 5;
        Bucket bucket = bucket(request.getRemoteAddr() + ":" + path, capacity);
        if (!bucket.tryConsume(1)) {
            response.setStatus(429);
            response.setHeader("Retry-After", "60");
            response.setContentType("application/json");
            response.setCharacterEncoding("UTF-8");
            response.getWriter().write("{\"message\":\"Too many requests. Please wait and try again.\"}");
            return;
        }
        filterChain.doFilter(request, response);
    }

    private static boolean isLimitedPath(String path) {
        return path.equals("/api/auth/register")
                || path.equals("/api/auth/login")
                || path.equals("/api/auth/verify-email")
                || path.equals("/api/auth/verification/resend")
                || path.equals("/api/auth/password-reset/request")
                || path.equals("/api/auth/password-reset/complete")
                || path.matches("^/api/voice/practice/[0-9]+$")
                || path.equals("/api/tutor/chat")
                || path.equals("/api/payments/checkout")
                || path.matches("^/api/curriculum/exercises/[0-9]+/submit$");
    }

    private synchronized Bucket bucket(String key, int capacity) {
        Bucket existing = buckets.get(key);
        if (existing != null) {
            return existing;
        }
        if (buckets.size() >= MAX_BUCKETS) {
            Iterator<String> oldest = buckets.keySet().iterator();
            if (oldest.hasNext()) {
                oldest.next();
                oldest.remove();
            }
        }
        Bucket created = Bucket.builder()
                .addLimit(Bandwidth.builder()
                        .capacity(capacity)
                        .refillGreedy(capacity, Duration.ofMinutes(1))
                        .build())
                .build();
        buckets.put(key, created);
        return created;
    }
}
