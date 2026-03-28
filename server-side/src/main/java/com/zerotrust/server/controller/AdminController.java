package com.zerotrust.server.controller;

import com.zerotrust.server.repository.ClientRepository;
import com.zerotrust.server.repository.MessageRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.Map;

/**
 * Admin controller for test data management
 */
@Slf4j
@RestController
@RequestMapping("/api/admin")
@RequiredArgsConstructor
public class AdminController {

    private final ClientRepository clientRepository;
    private final MessageRepository messageRepository;

    @PostMapping("/clear-test-data")
    public ResponseEntity<Map<String, Object>> clearTestData() {
        log.warn("Clearing all test data from database");
        
        long messagesDeleted = messageRepository.count();
        long clientsDeleted = clientRepository.count();
        
        messageRepository.deleteAll();
        clientRepository.deleteAll();
        
        log.info("Deleted {} messages and {} clients", messagesDeleted, clientsDeleted);
        
        return ResponseEntity.ok(Map.of(
            "status", "SUCCESS",
            "messagesDeleted", messagesDeleted,
            "clientsDeleted", clientsDeleted
        ));
    }
}
