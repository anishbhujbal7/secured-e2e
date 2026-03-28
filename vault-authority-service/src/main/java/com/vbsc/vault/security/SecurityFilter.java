package com.vbsc.vault.security;

import com.vbsc.vault.config.GeoConfig;
import com.vbsc.vault.repository.BlacklistRepository;
import io.github.bucket4j.Bandwidth;
import io.github.bucket4j.Bucket;
import io.github.bucket4j.Refill;
import jakarta.servlet.*;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;

import java.io.IOException;
import java.time.Duration;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

@Component
@Order(Integer.MIN_VALUE + 100) // Run early, but definitely after CorsFilter (HIGHEST_PRECEDENCE)
@RequiredArgsConstructor
@Slf4j
public class SecurityFilter implements Filter {

    private final BlacklistRepository blacklistRepository;
    private final SecurityLogger securityLogger;
    private final GeoIPService geoIPService;
    private final GeoConfig geoConfig;
    private final SystemHealthService healthService;

    // Simple in-memory rate limiter per IP
    private final Map<String, Bucket> buckets = new ConcurrentHashMap<>();

    // Honeypot paths
    private static final String[] HONEYPOTS = {
            "/wp-login.php", "/.env", "/admin/config", "/phpmyadmin", "/api/v1/debug"
    };

    @Override
    public void doFilter(ServletRequest request, ServletResponse response, FilterChain chain)
            throws IOException, ServletException {
        HttpServletRequest req = (HttpServletRequest) request;
        HttpServletResponse res = (HttpServletResponse) response;
        String ip = req.getRemoteAddr();
        String path = req.getRequestURI();

        // 0. Bypass for CORS Preflight (OPTIONS)
        if ("OPTIONS".equalsIgnoreCase(req.getMethod())) {
            chain.doFilter(request, response);
            return;
        }

        // 0.5. Whitelist Localhost (Always allow Admin)
        if ("127.0.0.1".equals(ip) || "0:0:0:0:0:0:0:1".equals(ip) || "::1".equals(ip)) {
            chain.doFilter(request, response);
            return;
        }

        // 0.6. Geo-Fencing (Zero Trust Location)
        String country = geoIPService.getCountryIso(ip);
        if (!geoConfig.getAllowedCountries().contains(country)) {
            log.warn("Access denied from blocked country {}: {}", country, ip);
            securityLogger.log(ip, "GEO_BLOCK", "WARNING", "Blocked country: " + country);
            res.setStatus(403);
            res.getWriter().write("Access Denied: Your country (" + country + ") is not permitted.");
            return;
        }

        // 1. IP Blacklist Check
        if (blacklistRepository.isIpBlocked(ip)) {
            res.setStatus(403);
            res.getWriter().write("Access Denied: IP Blocked by Vault Security");
            return;
        }

        // 2. Honeypot Check
        for (String honeypot : HONEYPOTS) {
            if (path.contains(honeypot)) {
                log.warn("Honeypot triggered by {}: {}", ip, path);
                blacklistRepository.blockIp(ip, "HONEYPOT_TRIGGER: " + path);
                securityLogger.log(ip, "HONEYPOT", "CRITICAL", "Accessed trap: " + path);
                res.setStatus(403);
                return;
            }
        }

        // 3. Traffic Logging (For Map)
        if (path.contains("/client/attest") || path.contains("/server/register")) {
            // Log async to avoid latency
            String type = path.contains("client") ? "CLIENT_ACCESS" : "SERVER_ACCESS";
            securityLogger.log(ip, type, "INFO", "Geolocated access attempt");
        }

        // 4. Rate Limiting (100 req/min)
        Bucket bucket = buckets.computeIfAbsent(ip, this::createNewBucket);
        if (!bucket.tryConsume(1)) {
            log.warn("Rate limit exceeded for {}", ip);
            securityLogger.log(ip, "RATE_LIMIT", "WARNING", "Exceeded 100 req/min");
            res.setStatus(429);
            res.getWriter().write("Too Many Requests");
            return;
        }

        long start = System.currentTimeMillis();
        boolean success = false;
        try {
            chain.doFilter(request, response);
            success = res.getStatus() < 400;
        } finally {
            healthService.recordRequest(success, System.currentTimeMillis() - start);
        }
    }

    private Bucket createNewBucket(String key) {
        // 100 requests per minute
        return Bucket.builder()
                .addLimit(Bandwidth.classic(100, Refill.greedy(100, Duration.ofMinutes(1))))
                .build();
    }
}
