package com.example.client.controller;

import com.example.client.model.UserEntity;
import com.example.client.repository.UserRepository;
import lombok.Data;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.ResponseEntity;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.web.bind.annotation.*;

import java.util.Map;
import java.util.Optional;

/**
 * Authentication controller for user login and registration
 */
@Slf4j
@RestController
@RequestMapping("/api/auth")
@RequiredArgsConstructor
@CrossOrigin(origins = {"http://localhost:5173", "http://localhost:5174"}, allowCredentials = "true")
public class AuthController {

    private final UserRepository userRepository;
    private final BCryptPasswordEncoder passwordEncoder = new BCryptPasswordEncoder();

    @Data
    public static class LoginRequest {
        private String username;
        private String password;
        private String domain;
    }

    @Data
    public static class RegisterRequest {
        private String username;
        private String password;
        private String domain;
        private String email; // Optional
    }

    @Data
    public static class AuthResponse {
        private String status;
        private String message;
        private UserData user;
    }

    @Data
    public static class UserData {
        private String username;
        private String domain;
        private String identityId;
        private String role;
    }

    /**
     * POST /api/auth/login
     * Authenticate user with username and password
     */
    @PostMapping("/login")
    public ResponseEntity<AuthResponse> login(@RequestBody LoginRequest request) {
        log.info("Login attempt: username={}, domain={}", request.getUsername(), request.getDomain());

        // Validate input
        if (request.getUsername() == null || request.getPassword() == null || request.getDomain() == null) {
            return ResponseEntity.badRequest().body(createErrorResponse("Missing required fields"));
        }

        // Find user
        Optional<UserEntity> userOpt = userRepository.findByUsernameAndDomain(
                request.getUsername(), request.getDomain());

        if (userOpt.isEmpty()) {
            log.warn("Login failed: User not found - {}@{}", request.getUsername(), request.getDomain());
            return ResponseEntity.status(401).body(createErrorResponse("Invalid username or password"));
        }

        UserEntity user = userOpt.get();

        // Verify password
        if (!passwordEncoder.matches(request.getPassword(), user.getPasswordHash())) {
            log.warn("Login failed: Invalid password for {}@{}", request.getUsername(), request.getDomain());
            return ResponseEntity.status(401).body(createErrorResponse("Invalid username or password"));
        }

        // Success
        log.info("Login successful: {}@{}, identityId={}", 
                user.getUsername(), user.getDomain(), user.getIdentityId());

        AuthResponse response = new AuthResponse();
        response.setStatus("SUCCESS");
        response.setMessage("Login successful");
        response.setUser(createUserData(user));

        return ResponseEntity.ok(response);
    }

    /**
     * POST /api/auth/register
     * Register a new user
     */
    @PostMapping("/register")
    public ResponseEntity<AuthResponse> register(@RequestBody RegisterRequest request) {
        log.info("Registration attempt: username={}, domain={}", request.getUsername(), request.getDomain());

        // Validate input
        if (request.getUsername() == null || request.getPassword() == null || request.getDomain() == null) {
            return ResponseEntity.badRequest().body(createErrorResponse("Missing required fields"));
        }

        // Check if user already exists
        if (userRepository.existsByUsernameAndDomain(request.getUsername(), request.getDomain())) {
            log.warn("Registration failed: User already exists - {}@{}", 
                    request.getUsername(), request.getDomain());
            return ResponseEntity.status(409).body(createErrorResponse("Username already exists in this domain"));
        }

        // Create new user
        UserEntity user = UserEntity.builder()
                .username(request.getUsername())
                .domain(request.getDomain())
                .passwordHash(passwordEncoder.encode(request.getPassword()))
                .build();

        user = userRepository.save(user);

        log.info("Registration successful: {}@{}, identityId={}", 
                user.getUsername(), user.getDomain(), user.getIdentityId());

        AuthResponse response = new AuthResponse();
        response.setStatus("SUCCESS");
        response.setMessage("Registration successful");
        response.setUser(createUserData(user));

        return ResponseEntity.ok(response);
    }

    /**
     * GET /api/auth/verify
     * Verify if a user session is valid (for future use)
     */
    @GetMapping("/verify")
    public ResponseEntity<Map<String, Object>> verify(@RequestParam String identityId) {
        Optional<UserEntity> user = userRepository.findByIdentityId(identityId);
        
        if (user.isPresent()) {
            return ResponseEntity.ok(Map.of(
                    "valid", true,
                    "username", user.get().getFullUsername()
            ));
        }
        
        return ResponseEntity.ok(Map.of("valid", false));
    }

    private AuthResponse createErrorResponse(String message) {
        AuthResponse response = new AuthResponse();
        response.setStatus("ERROR");
        response.setMessage(message);
        return response;
    }

    private UserData createUserData(UserEntity user) {
        UserData userData = new UserData();
        userData.setUsername(user.getUsername());
        userData.setDomain(user.getDomain());
        userData.setIdentityId(user.getIdentityId());
        userData.setRole("USER"); // Default role
        return userData;
    }
}
