package com.vbsc.vault;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.scheduling.annotation.EnableScheduling;
import org.springframework.boot.ApplicationRunner;
import org.springframework.context.annotation.Bean;
import com.vbsc.vault.security.AdminAuditService;
import java.util.HashMap;
import java.util.Map;

@SpringBootApplication
@EnableScheduling
public class VaultApplication {
    public static void main(String[] args) {
        SpringApplication app = new SpringApplication(VaultApplication.class);
        app.setBannerMode(org.springframework.boot.Banner.Mode.OFF);
        app.run(args);
    }

    @Bean
    ApplicationRunner logStartup(AdminAuditService adminAuditService) {
        return args -> {
            Map<String, String> metadata = new HashMap<>();
            metadata.put("version", "1.0.0");
            metadata.put("timestamp", String.valueOf(System.currentTimeMillis()));
            adminAuditService.logSystemLifecycle("STARTUP", metadata);
        };
    }
}
