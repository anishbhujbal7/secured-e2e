package com.vbsc.vault.security;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.HashMap;
import java.util.Map;

/**
 * AdminAuditService: Logs administrative actions and internal processes.
 * Integrates with TransparencyLogService for unified audit trail.
 */
@Service
@RequiredArgsConstructor
@Slf4j
public class AdminAuditService {

    private final TransparencyLogService transparencyLogService;

    /**
     * Log a configuration change event.
     */
    public void logConfigurationChange(String configKey, String oldValue, String newValue, String changedBy) {
        try {
            String eventData = String.format("CONFIG_CHANGE: key=%s, old=%s, new=%s, by=%s",
                    configKey, oldValue, newValue, changedBy);
            byte[] dataHash = hashEventData(eventData);

            transparencyLogService.logEvent("ADMIN_CONFIG_CHANGE", dataHash,
                    "{\"configKey\":\"" + configKey + "\",\"by\":\"" + changedBy + "\"}");
            log.info("Administrative event logged: {}", eventData);

        } catch (Exception e) {
            log.error("Failed to log configuration change", e);
        }
    }

    /**
     * Log a manual intervention event.
     */
    public void logManualIntervention(String action, String reason, String performedBy) {
        try {
            String eventData = String.format("MANUAL_INTERVENTION: action=%s, reason=%s, by=%s",
                    action, reason, performedBy);
            byte[] dataHash = hashEventData(eventData);

            transparencyLogService.logEvent("ADMIN_MANUAL_INTERVENTION", dataHash,
                    "{\"action\":\"" + action + "\",\"by\":\"" + performedBy + "\"}");
            log.info("Administrative event logged: {}", eventData);

        } catch (Exception e) {
            log.error("Failed to log manual intervention", e);
        }
    }

    /**
     * Log system lifecycle events (startup, shutdown).
     */
    public void logSystemLifecycle(String event, Map<String, String> metadata) {
        try {
            StringBuilder eventData = new StringBuilder("SYSTEM_LIFECYCLE: event=" + event);
            if (metadata != null) {
                metadata.forEach((key, value) -> eventData.append(", ").append(key).append("=").append(value));
            }

            byte[] dataHash = hashEventData(eventData.toString());
            transparencyLogService.logEvent("ADMIN_SYSTEM_LIFECYCLE", dataHash, "{\"event\":\"" + event + "\"}");
            log.info("Administrative event logged: {}", eventData);

        } catch (Exception e) {
            log.error("Failed to log system lifecycle event", e);
        }
    }

    /**
     * Log key rotation events.
     */
    public void logKeyRotation(String keyType, String reason) {
        try {
            String eventData = String.format("KEY_ROTATION: type=%s, reason=%s, timestamp=%d",
                    keyType, reason, System.currentTimeMillis());
            byte[] dataHash = hashEventData(eventData);

            transparencyLogService.logEvent("ADMIN_KEY_ROTATION", dataHash,
                    "{\"keyType\":\"" + keyType + "\",\"reason\":\"" + reason + "\"}");
            log.info("Administrative event logged: {}", eventData);

        } catch (Exception e) {
            log.error("Failed to log key rotation", e);
        }
    }

    /**
     * Log database maintenance events.
     */
    public void logDatabaseMaintenance(String operation, String details) {
        try {
            String eventData = String.format("DB_MAINTENANCE: operation=%s, details=%s",
                    operation, details);
            byte[] dataHash = hashEventData(eventData);

            transparencyLogService.logEvent("ADMIN_DB_MAINTENANCE", dataHash, "{\"operation\":\"" + operation + "\"}");
            log.info("Administrative event logged: {}", eventData);

        } catch (Exception e) {
            log.error("Failed to log database maintenance", e);
        }
    }

    /**
     * Log security policy updates.
     */
    public void logPolicyUpdate(String domain, String policyType, String changedBy) {
        try {
            String eventData = String.format("POLICY_UPDATE: domain=%s, type=%s, by=%s, timestamp=%d",
                    domain, policyType, changedBy, System.currentTimeMillis());
            byte[] dataHash = hashEventData(eventData);

            transparencyLogService.logEvent("ADMIN_POLICY_UPDATE", dataHash,
                    "{\"domain\":\"" + domain + "\",\"by\":\"" + changedBy + "\"}");
            log.info("Administrative event logged: {}", eventData);

        } catch (Exception e) {
            log.error("Failed to log policy update", e);
        }
    }

    /**
     * Log server binding modifications (revocations, updates).
     */
    public void logServerBindingChange(String domain, String action, String reason) {
        try {
            String eventData = String.format("SERVER_BINDING_CHANGE: domain=%s, action=%s, reason=%s",
                    domain, action, reason);
            byte[] dataHash = hashEventData(eventData);

            transparencyLogService.logEvent("ADMIN_SERVER_BINDING_CHANGE", dataHash,
                    "{\"domain\":\"" + domain + "\",\"action\":\"" + action + "\"}");
            log.info("Administrative event logged: {}", eventData);

        } catch (Exception e) {
            log.error("Failed to log server binding change", e);
        }
    }

    /**
     * Log nonce cache operations (purges, manual invalidations).
     */
    public void logNonceOperation(String operation, int affectedCount) {
        try {
            String eventData = String.format("NONCE_OPERATION: operation=%s, affected=%d",
                    operation, affectedCount);
            byte[] dataHash = hashEventData(eventData);

            transparencyLogService.logEvent("ADMIN_NONCE_OPERATION", dataHash,
                    "{\"operation\":\"" + operation + "\",\"affected\":" + affectedCount + "}");
            log.info("Administrative event logged: {}", eventData);

        } catch (Exception e) {
            log.error("Failed to log nonce operation", e);
        }
    }

    /**
     * Log transparency log operations (manual Merkle root generation, integrity
     * checks).
     */
    public void logTransparencyLogOperation(String operation, String details) {
        try {
            String eventData = String.format("TRANSPARENCY_LOG_OP: operation=%s, details=%s",
                    operation, details);
            byte[] dataHash = hashEventData(eventData);

            transparencyLogService.logEvent("ADMIN_TRANSPARENCY_LOG_OP", dataHash,
                    "{\"operation\":\"" + operation + "\"}");
            log.info("Administrative event logged: {}", eventData);

        } catch (Exception e) {
            log.error("Failed to log transparency log operation", e);
        }
    }

    /**
     * Log access control changes (endpoint enabling/disabling, rate limit changes).
     */
    public void logAccessControlChange(String resource, String action, String changedBy) {
        try {
            String eventData = String.format("ACCESS_CONTROL_CHANGE: resource=%s, action=%s, by=%s",
                    resource, action, changedBy);
            byte[] dataHash = hashEventData(eventData);

            transparencyLogService.logEvent("ADMIN_ACCESS_CONTROL_CHANGE", dataHash,
                    "{\"resource\":\"" + resource + "\",\"action\":\"" + action + "\"}");
            log.info("Administrative event logged: {}", eventData);

        } catch (Exception e) {
            log.error("Failed to log access control change", e);
        }
    }

    /**
     * Log emergency operations (system shutdown, lockdown activation).
     */
    public void logEmergencyOperation(String operation, String reason, String initiatedBy) {
        try {
            String eventData = String.format("EMERGENCY_OPERATION: operation=%s, reason=%s, by=%s, timestamp=%d",
                    operation, reason, initiatedBy, System.currentTimeMillis());
            byte[] dataHash = hashEventData(eventData);

            transparencyLogService.logEvent("ADMIN_EMERGENCY_OPERATION", dataHash,
                    "{\"operation\":\"" + operation + "\",\"reason\":\"" + reason + "\"}");
            log.error("EMERGENCY OPERATION LOGGED: {}", eventData);

        } catch (Exception e) {
            log.error("Failed to log emergency operation", e);
        }
    }

    private byte[] hashEventData(String eventData) throws Exception {
        MessageDigest digest = MessageDigest.getInstance("SHA-256");
        return digest.digest(eventData.getBytes(StandardCharsets.UTF_8));
    }
}
