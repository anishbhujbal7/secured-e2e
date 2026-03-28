package com.zerotrust.server.controller;

import com.zerotrust.server.model.UserSummaryDTO;
import com.zerotrust.server.repository.ClientRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;
import java.util.stream.Collectors;

@Slf4j
@RestController
@RequestMapping("/api/chat")
@RequiredArgsConstructor
@org.springframework.web.bind.annotation.CrossOrigin
public class ChatController {

    private final ClientRepository clientRepository;

    @GetMapping("/users")
    public ResponseEntity<List<UserSummaryDTO>> getActiveUsers() {
        log.info("Fetching active users for discovery");
        List<UserSummaryDTO> users = clientRepository.findAll().stream()
                .map(client -> UserSummaryDTO.builder()
                        .username(client.getUsername() != null ? client.getUsername() : client.getClientId())
                        .connected(client.getConnected())
                        .signingPublicKey(client.getSigningPublicKey())
                        .lastSeen(client.getLastSeen())
                        .build())
                .collect(Collectors.toList());
        return ResponseEntity.ok(users);
    }
}
