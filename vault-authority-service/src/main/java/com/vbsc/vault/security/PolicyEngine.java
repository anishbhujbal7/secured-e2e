package com.vbsc.vault.security;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

import java.util.Base64;

/**
 * PolicyEngine: Validates client attestation requests against server-defined
 * policies.
 */
@Service
@RequiredArgsConstructor
@Slf4j
public class PolicyEngine {

    private final EncryptionEngine encryptionEngine;

    /**
     * Evaluates if a client request meets the server's policy.
     * 
     * @param encryptedPolicy The encrypted policy string from the database.
     * @param clientPublicKey The public key of the requesting client.
     * @return true if the policy is met or if no policy exists.
     */
    public boolean evaluate(byte[] encryptedPolicy, String clientPublicKey) {
        if (encryptedPolicy == null) return true;
        try {
            String policyJson = encryptionEngine.decryptField(encryptedPolicy);
            if (policyJson == null || policyJson.equals("null")) return true;
            
            // Simplified check: since it's a JSON array of strings
            return policyJson.contains("\"" + clientPublicKey + "\"");
        } catch (Exception e) {
            log.error("Policy evaluation failed", e);
            return false;
        }
    }

    /**
     * Negotiates capabilities between Server and Client.
     * Parses the decrypted binding data to find server capabilities and intersects
     * them with the client's.
     *
     * @param bindingDataEnc Encrypted server binding data (contains domain,
     *                       tlsVersions, cipherSuites)
     * @param clientTls      Client supported TLS versions
     * @param clientCiphers  Client supported Cipher suites
     * @return NegotiationResult containing common capabilities or empty lists if
     *         none match.
     */
    public NegotiationResult evaluateCapabilities(byte[] bindingDataEnc, java.util.List<String> clientTls,
            java.util.List<String> clientCiphers) {
        try {
            String bindingJson = encryptionEngine.decryptField(bindingDataEnc);

            // Manual JSON parsing to avoid dependencies (simple intersection)
            // Extract tlsVersions array
            java.util.List<String> serverTls = extractListFromJson(bindingJson, "tlsVersions");
            java.util.List<String> serverCiphers = extractListFromJson(bindingJson, "cipherSuites");

            // Calculate Intersection
            java.util.List<String> negotiatedTls = new java.util.ArrayList<>();
            if (clientTls != null && serverTls != null) {
                for (String client : clientTls) {
                    if (serverTls.contains(client))
                        negotiatedTls.add(client);
                }
            }

            java.util.List<String> negotiatedCiphers = new java.util.ArrayList<>();
            if (clientCiphers != null && serverCiphers != null) {
                for (String client : clientCiphers) {
                    if (serverCiphers.contains(client))
                        negotiatedCiphers.add(client);
                }
            }

            return new NegotiationResult(negotiatedTls, negotiatedCiphers);

        } catch (Exception e) {
            log.error("Failed to evaluate capabilities", e);
            return new NegotiationResult(java.util.Collections.emptyList(), java.util.Collections.emptyList());
        }
    }

    // Simple helper to extract string arrays from JSON like "key":["v1","v2"]
    private java.util.List<String> extractListFromJson(String json, String key) {
        java.util.List<String> result = new java.util.ArrayList<>();
        String searchKey = "\"" + key + "\":[";
        int start = json.indexOf(searchKey);
        if (start == -1)
            return result;

        start += searchKey.length();
        int end = json.indexOf("]", start);
        if (end == -1)
            return result;

        String listContent = json.substring(start, end);
        String[] items = listContent.split(",");
        for (String item : items) {
            String cleaned = item.replace("\"", "").trim();
            if (!cleaned.isEmpty()) {
                result.add(cleaned);
            }
        }
        return result;
    }

    public record NegotiationResult(java.util.List<String> tlsVersions, java.util.List<String> cipherSuites) {
    }
}
