package com.example.client.db;

import com.example.client.crypto.CryptoService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

import jakarta.annotation.PostConstruct;
import java.security.KeyPair;

@Service
@RequiredArgsConstructor
@Slf4j
public class IdentityService {

    private final IdentityRepository identityRepository;
    private final CryptoService cryptoService;

    private IdentityRepository.IdentityData currentIdentity;

    @PostConstruct
    public void init() throws Exception {
        var existing = identityRepository.getIdentity();
        if (existing.isPresent()) {
            log.info("Loaded existing identity from database.");
            currentIdentity = existing.get();
        } else {
            log.info("No identity found. Generating new Ed25519 and X25519 key pairs...");
            KeyPair signingPair = cryptoService.generateEd25519KeyPair();
            KeyPair encryptionPair = cryptoService.generateX25519KeyPair();
            identityRepository.saveIdentity(signingPair, encryptionPair);
            currentIdentity = new IdentityRepository.IdentityData(signingPair, encryptionPair);
            log.info("New identity generated and saved.");
        }
    }

    public IdentityRepository.IdentityData getIdentity() {
        return currentIdentity;
    }
}
