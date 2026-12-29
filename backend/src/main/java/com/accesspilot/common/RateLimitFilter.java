package com.accesspilot.common;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.core.annotation.Order;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

import java.io.IOException;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicInteger;

/**
 * Simple, zero-dependency per-IP fixed-window rate limiter protecting auth & onboarding endpoints
 * against brute-force or abusive bursts. For multi-pod horizontal scaling, enforce at API gateway
 * or swap backing counters to Redis.
 */
@Component
@Order(1)
public class RateLimitFilter extends OncePerRequestFilter {

    private static final long WINDOW_MS = 60_000L;
    private static final int AUTH_LIMIT_PER_MIN = 30;
    private static final int API_LIMIT_PER_MIN = 180;
    private static final int MAX_TRACKED_KEYS = 5_000;

    private static final class Bucket {
        volatile long windowStartMs;
        final AtomicInteger count = new AtomicInteger(0);
        Bucket(long now) { this.windowStartMs = now; }
    }

    private final ConcurrentHashMap<String, Bucket> buckets = new ConcurrentHashMap<>();

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain filterChain)
            throws ServletException, IOException {
        String path = request.getRequestURI();
        if (path.startsWith("/actuator")) {
            filterChain.doFilter(request, response);
            return;
        }

        boolean isSensitive = path.startsWith("/api/v1/auth/login") || path.startsWith("/api/v1/onboarding/register");
        int limit = isSensitive ? AUTH_LIMIT_PER_MIN : API_LIMIT_PER_MIN;
        String ip = clientIp(request);
        String key = (isSensitive ? "auth:" : "api:") + ip;

        if (!allow(key, limit)) {
            response.setStatus(HttpStatus.TOO_MANY_REQUESTS.value());
            response.setHeader("Retry-After", "60");
            response.setContentType("application/problem+json");
            response.getWriter().write("{\"title\":\"Too Many Requests\",\"status\":429,\"detail\":\"Rate limit exceeded. Retry after 60 seconds.\"}");
            return;
        }
        filterChain.doFilter(request, response);
    }

    boolean allow(String key, int limit) {
        long now = System.currentTimeMillis();
        if (buckets.size() > MAX_TRACKED_KEYS) {
            buckets.entrySet().removeIf(e -> now - e.getValue().windowStartMs >= WINDOW_MS);
        }
        Bucket bucket = buckets.computeIfAbsent(key, k -> new Bucket(now));
        if (now - bucket.windowStartMs >= WINDOW_MS) {
            synchronized (bucket) {
                if (now - bucket.windowStartMs >= WINDOW_MS) {
                    bucket.windowStartMs = now;
                    bucket.count.set(0);
                }
            }
        }
        return bucket.count.incrementAndGet() <= limit;
    }

    private String clientIp(HttpServletRequest request) {
        String fwd = request.getHeader("X-Forwarded-For");
        if (fwd != null && !fwd.isBlank()) {
            return fwd.split(",")[0].trim();
        }
        return request.getRemoteAddr() != null ? request.getRemoteAddr() : "unknown";
    }
}
