package com.vbsc.vault.security;

import org.springframework.stereotype.Service;

import java.util.HashMap;
import java.util.Map;

@Service
public class GeoIPService {

    private final Map<String, String> simulatedGeoDb = new HashMap<>();

    public GeoIPService() {
        // Simulation Database
        simulatedGeoDb.put("127.0.0.1", "LOCALHOST");
        simulatedGeoDb.put("0:0:0:0:0:0:0:1", "LOCALHOST");
        simulatedGeoDb.put("::1", "LOCALHOST");

        // Mock known IPs (For demo purposes)
        simulatedGeoDb.put("8.8.8.8", "US"); // Google
        simulatedGeoDb.put("223.233.233.223", "CN"); // Random China
        simulatedGeoDb.put("1.1.1.1", "AU"); // Cloudflare APNIC
    }

    public String getCountryIso(String ip) {
        if (ip.startsWith("192.168.") || ip.startsWith("10."))
            return "LOCALHOST";
        return simulatedGeoDb.getOrDefault(ip, "UNKNOWN");
    }
}
