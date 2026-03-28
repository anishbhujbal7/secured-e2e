package com.vbsc.vault.security;

import io.github.bucket4j.Bandwidth;
import io.github.bucket4j.Bucket;
// import io.github.bucket4j.Refill; - Removed unused refill
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

import java.io.IOException;
import java.time.Duration;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * AirlockFilter: "Door 1" defense. Performs structural validation, payload size
 * checks,
 * and rate limiting BEFORE any business logic is executed.
 */
@Slf4j
@Component
public class AirlockFilter extends OncePerRequestFilter {

    private static final int MAX_PAYLOAD_SIZE = 4096; // 4KB
    private final Map<String, Bucket> buckets = new ConcurrentHashMap<>();

    private Bucket createNewBucket() {
        Bandwidth limit = Bandwidth.builder()
                .capacity(50)
                .refillGreedy(50, Duration.ofMinutes(1))
                .build();
        return Bucket.builder().addLimit(limit).build();
    }

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain filterChain)
            throws ServletException, IOException {

        // 0. Bypass for CORS Preflight (OPTIONS)
        if ("OPTIONS".equalsIgnoreCase(request.getMethod())) {
            filterChain.doFilter(request, response);
            return;
        }

        String ip = request.getRemoteAddr();
        Bucket bucket = buckets.computeIfAbsent(ip, k -> createNewBucket());

        if (!bucket.tryConsume(1)) {
            response.setStatus(429);
            response.getWriter().write("Too many requests");
            return;
        }

        // Wrap request to allow body reading in filter and later in controller
        CachedBodyHttpServletRequest cachedRequest = new CachedBodyHttpServletRequest(request);

        // Structural Validation 1: Payload Size
        if (cachedRequest.getCachedBody().length > MAX_PAYLOAD_SIZE) {
            response.sendError(HttpServletResponse.SC_REQUEST_ENTITY_TOO_LARGE, "Payload exceeds limit");
            return;
        }

        // Structural Validation 2: Content Type & JSON structural check
        String contentType = cachedRequest.getContentType();
        if (cachedRequest.getMethod().equals("POST")) {
            if (contentType == null || !contentType.contains("application/json")) {
                response.sendError(HttpServletResponse.SC_UNSUPPORTED_MEDIA_TYPE, "Only application/json is supported");
                return;
            }

            // Basic JSON structure check (starts with { and ends with })
            byte[] body = cachedRequest.getCachedBody();
            if (body.length > 0) {
                String bodyStr = new String(body, java.nio.charset.StandardCharsets.UTF_8).trim();
                if (!bodyStr.startsWith("{") || !bodyStr.endsWith("}")) {
                    response.sendError(HttpServletResponse.SC_BAD_REQUEST, "Invalid JSON structure");
                    return;
                }
            }
        }

        // Add Security Headers (Phase 25)
        response.setHeader("Strict-Transport-Security", "max-age=31536000; includeSubDomains");
        response.setHeader("X-Content-Type-Options", "nosniff");
        response.setHeader("X-Frame-Options", "DENY");
        response.setHeader("Content-Security-Policy", "default-src 'none'; frame-ancestors 'none'");
        response.setHeader("Cache-Control", "no-store, max-age=0");
        response.setHeader("Pragma", "no-cache");

        filterChain.doFilter(cachedRequest, response);
    }
}
