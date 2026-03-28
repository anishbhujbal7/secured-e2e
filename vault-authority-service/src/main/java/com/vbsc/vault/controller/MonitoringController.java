package com.vbsc.vault.controller;

import com.vbsc.vault.repository.BlacklistRepository;
import com.vbsc.vault.repository.RegistrationAttemptRepository;
import com.vbsc.vault.repository.SecurityEventRepository;
import com.vbsc.vault.repository.ServerBindingRepository;
import com.vbsc.vault.security.EncryptionEngine;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.Base64;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors; // Add stream imports
import com.vbsc.vault.security.GeoIPService; // Add GeoIPService import
import com.vbsc.vault.security.SystemHealthService; // Add SystemHealthService import
import com.vbsc.vault.security.ServerRegistryService; // Add ServerRegistryService import
import com.vbsc.vault.security.NonceService; // Add NonceService import

@RestController
@RequestMapping("/monitor")
@RequiredArgsConstructor
public class MonitoringController {

    private final ServerBindingRepository serverBindingRepository;
    private final BlacklistRepository blacklistRepository;
    private final RegistrationAttemptRepository registrationAttemptRepository;
    private final SecurityEventRepository securityEventRepository;
    private final EncryptionEngine encryptionEngine; // To hash domains
    private final GeoIPService geoIPService;

    private final SystemHealthService healthService;
    private final ServerRegistryService serverRegistryService;
    private final NonceService nonceService;

    // ---- Health & Status ----

    @GetMapping("/health")
    public ResponseEntity<Map<String, Object>> getSystemHealth() {
        return ResponseEntity.ok(healthService.getFullHealth());
    }

    // ---- Server Management ----

    @GetMapping("/servers")
    public ResponseEntity<List<Map<String, Object>>> getServers() {
        return ResponseEntity.ok(serverRegistryService.getAllServersDetailed());
    }

    @GetMapping("/servers/detail")
    public ResponseEntity<Map<String, Object>> getServerDetail(@RequestParam String domainHash) {
        return serverRegistryService.getServerDetail(domainHash)
                .map(ResponseEntity::ok)
                .orElse(ResponseEntity.notFound().build());
    }

    // ---- Blocking (Security) ----

    @PostMapping("/block/ip")
    public ResponseEntity<String> blockIp(@RequestBody Map<String, String> body) {
        String ip = body.get("ip");
        String reason = body.get("reason");
        blacklistRepository.blockIp(ip, reason);
        return ResponseEntity.ok("IP blocked");
    }

    @PostMapping("/unblock/ip")
    public ResponseEntity<String> unblockIp(@RequestBody Map<String, String> body) {
        String ip = body.get("ip");
        blacklistRepository.unblockIp(ip);
        return ResponseEntity.ok("IP unblocked");
    }

    @PostMapping("/block/server")
    public ResponseEntity<String> blockServer(@RequestBody Map<String, String> body) throws Exception {
        String domain = body.get("domain"); // Expecting plain domain to hash, OR base64 hash? let's assume raw domain
        String reason = body.get("reason");

        byte[] domainHash = encryptionEngine.hashForIndexing(domain);
        blacklistRepository.blockServer(domainHash, reason);

        // Update binding status if exists
        serverBindingRepository.updateStatus(domainHash, "BLOCKED");

        return ResponseEntity.ok("Server blocked and status updated");
    }

    @PostMapping("/unblock/server")
    public ResponseEntity<String> unblockServer(@RequestBody Map<String, String> body) throws Exception {
        String domain = body.get("domain");
        byte[] domainHash = encryptionEngine.hashForIndexing(domain);
        blacklistRepository.unblockServer(domainHash);
        serverBindingRepository.updateStatus(domainHash, "ACTIVE");
        return ResponseEntity.ok("Server unblocked");
    }

    @GetMapping("/blacklist/ips")
    public ResponseEntity<List<BlacklistRepository.IpBlacklistEntry>> getBlockedIps() {
        return ResponseEntity.ok(blacklistRepository.getAllBlockedIps());
    }

    @GetMapping("/blacklist/servers")
    public ResponseEntity<List<Map<String, Object>>> getBlockedServers() { // Transform bytes to base64
        List<BlacklistRepository.ServerBlacklistEntry> list = blacklistRepository.getAllBlockedServers();
        List<Map<String, Object>> response = list.stream().map(e -> {
            Map<String, Object> m = new HashMap<>();
            m.put("id", e.id());
            m.put("domainHash", Base64.getEncoder().encodeToString(e.domainHash()));
            m.put("reason", e.reason());
            m.put("blockedAt", e.blockedAt());
            return m;
        }).toList();
        return ResponseEntity.ok(response);
    }

    // ---- Registration Attempts ----

    @GetMapping("/attempts")
    public ResponseEntity<List<RegistrationAttemptRepository.RegistrationAttempt>> getRegistrationAttempts(
            @RequestParam(defaultValue = "50") int limit) {
        return ResponseEntity.ok(registrationAttemptRepository.findLatest(limit));
    }

    // ---- Threats & Events ----

    @GetMapping("/threats")
    public ResponseEntity<List<SecurityEventRepository.SecurityEvent>> getRecentThreats(
            @RequestParam(defaultValue = "100") int limit) {
        return ResponseEntity.ok(securityEventRepository.findRecent(limit));
    }

    @GetMapping("/geo-stats")
    public ResponseEntity<List<GeoStat>> getGeoStats() {
        // Fetch last 1000 events to build map
        List<SecurityEventRepository.SecurityEvent> events = securityEventRepository.findRecent(1000);

        Map<String, Long> stats = events.stream()
                .collect(Collectors.groupingBy(
                        e -> geoIPService.getCountryIso(e.sourceIp()),
                        Collectors.counting()));

        List<GeoStat> result = stats.entrySet().stream()
                .map(e -> new GeoStat(e.getKey(), e.getValue()))
                .collect(Collectors.toList());

        return ResponseEntity.ok(result);
    }

    @GetMapping("/monitoring/nonces")
    public ResponseEntity<Map<String, Long>> getNonceStats() {
        return ResponseEntity.ok(nonceService.getNonceStats());
    }

    public record GeoStat(String country, long count) {
    }
}
