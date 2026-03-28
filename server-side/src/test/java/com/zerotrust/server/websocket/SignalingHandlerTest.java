package com.zerotrust.server.websocket;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.zerotrust.server.model.AuthMessage;
import com.zerotrust.server.model.ChatMessage;
import com.zerotrust.server.repository.ClientRepository;
import com.zerotrust.server.service.AuditService;
import com.zerotrust.server.service.MessageRoutingService;
import com.zerotrust.server.service.SessionRegistry;
import com.zerotrust.server.service.VaultAuthorityService;
import com.zerotrust.server.validation.MessageValidator;
import org.junit.jupiter.api.Test;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.web.socket.TextMessage;
import org.springframework.web.socket.WebSocketSession;

import java.util.Optional;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicBoolean;

import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

import static org.junit.jupiter.api.Assertions.*;

class SignalingHandlerTest {

        private final ObjectMapper objectMapper = new ObjectMapper();

        @Test
        void testHandleAuthMessage() throws Exception {
                // Arrange
                SessionRegistry sessionRegistry = mock(SessionRegistry.class);
                MessageRoutingService messageRoutingService = mock(MessageRoutingService.class);
                ClientRepository clientRepository = mock(ClientRepository.class);
                MessageValidator messageValidator = mock(MessageValidator.class);
                AuditService auditService = mock(AuditService.class);
                VaultAuthorityService vaultAuthorityService = mock(VaultAuthorityService.class);
                WebSocketSession session = mock(WebSocketSession.class);

                SignalingHandler handler = new SignalingHandler(sessionRegistry, messageRoutingService,
                                clientRepository,
                                objectMapper,
                                messageValidator,
                                auditService,
                                vaultAuthorityService);
                ReflectionTestUtils.setField(handler, "authTimeoutSeconds", 10);

                AuthMessage authMsg = new AuthMessage();
                authMsg.setType("AUTH");
                authMsg.setClientId("user1");
                authMsg.setAttestation("valid-attestation");
                String payload = objectMapper.writeValueAsString(authMsg);

                when(vaultAuthorityService.verifyAttestation(anyString(), anyString())).thenReturn(true);

                when(session.getId()).thenReturn("session1");
                when(session.getAttributes()).thenReturn(new ConcurrentHashMap<>());
                when(session.isOpen()).thenReturn(true);
                when(clientRepository.findByClientId(anyString())).thenReturn(Optional.empty());
                when(messageRoutingService.getOfflineMessageCount(anyString())).thenReturn(1L);

                final AtomicBoolean registerCalled = new AtomicBoolean(false);
                doAnswer(inv -> {
                        registerCalled.set(true);
                        return null;
                }).when(sessionRegistry).registerSession(anyString(), any());

                final AtomicBoolean saveCalled = new AtomicBoolean(false);
                doAnswer(inv -> {
                        saveCalled.set(true);
                        return null;
                }).when(clientRepository).save(any());

                final AtomicBoolean offlineCalled = new AtomicBoolean(false);
                doAnswer(inv -> {
                        offlineCalled.set(true);
                        return null;
                }).when(messageRoutingService).deliverOfflineMessages(anyString());

                // Act
                handler.handleTextMessage(session, new TextMessage(payload));

                // Assert
                assertTrue(registerCalled.get(), "registerSession should have been called");
                assertTrue(saveCalled.get(), "clientRepository.save should have been called");
                assertTrue(offlineCalled.get(), "deliverOfflineMessages should have been called");
                verify(session, atLeastOnce()).sendMessage(any(TextMessage.class));
        }

        @Test
        void testHandleChatMessage() throws Exception {
                // Arrange
                SessionRegistry sessionRegistry = mock(SessionRegistry.class);
                MessageRoutingService messageRoutingService = mock(MessageRoutingService.class);
                ClientRepository clientRepository = mock(ClientRepository.class);
                MessageValidator messageValidator = mock(MessageValidator.class);
                AuditService auditService = mock(AuditService.class);
                VaultAuthorityService vaultAuthorityService = mock(VaultAuthorityService.class);
                WebSocketSession session = mock(WebSocketSession.class);

                SignalingHandler handler = new SignalingHandler(sessionRegistry, messageRoutingService,
                                clientRepository,
                                objectMapper,
                                messageValidator,
                                auditService,
                                vaultAuthorityService);
                ReflectionTestUtils.setField(handler, "authTimeoutSeconds", 10);

                // 1. Authenticate first
                AuthMessage authMsg = new AuthMessage();
                authMsg.setType("AUTH");
                authMsg.setClientId("user1");
                authMsg.setAttestation("valid-attestation");
                when(vaultAuthorityService.verifyAttestation(anyString(), anyString())).thenReturn(true);

                when(session.getId()).thenReturn("session1");
                when(session.getAttributes()).thenReturn(new ConcurrentHashMap<>());
                when(session.isOpen()).thenReturn(true);
                when(clientRepository.findByClientId(anyString())).thenReturn(Optional.empty());

                handler.handleTextMessage(session, new TextMessage(objectMapper.writeValueAsString(authMsg)));

                // 2. Send Message
                ChatMessage chatMsg = ChatMessage.builder()
                                .from("user1")
                                .to("user2")
                                .payload("hello")
                                .build();
                chatMsg.setType("MESSAGE");
                String payload = objectMapper.writeValueAsString(chatMsg);

                final AtomicBoolean routeCalled = new AtomicBoolean(false);
                doAnswer(inv -> {
                        routeCalled.set(true);
                        return null;
                }).when(messageRoutingService).routeMessage(any());

                // Act
                handler.handleTextMessage(session, new TextMessage(payload));

                // Assert
                assertTrue(routeCalled.get(), "routeMessage should have been called");
        }

        @Test
        void testHandleMessageBeforeAuth() throws Exception {
                // Arrange
                SessionRegistry sessionRegistry = mock(SessionRegistry.class);
                MessageRoutingService messageRoutingService = mock(MessageRoutingService.class);
                ClientRepository clientRepository = mock(ClientRepository.class);
                MessageValidator messageValidator = mock(MessageValidator.class);
                AuditService auditService = mock(AuditService.class);
                VaultAuthorityService vaultAuthorityService = mock(VaultAuthorityService.class);
                WebSocketSession session = mock(WebSocketSession.class);

                SignalingHandler handler = new SignalingHandler(sessionRegistry, messageRoutingService,
                                clientRepository,
                                objectMapper,
                                messageValidator,
                                auditService,
                                vaultAuthorityService);
                ReflectionTestUtils.setField(handler, "authTimeoutSeconds", 10);

                ChatMessage chatMsg = ChatMessage.builder()
                                .from("user1")
                                .to("user2")
                                .payload("hello")
                                .build();
                chatMsg.setType("MESSAGE");
                String payload = objectMapper.writeValueAsString(chatMsg);

                when(session.getAttributes()).thenReturn(new ConcurrentHashMap<>());
                when(session.getId()).thenReturn("session1");

                final AtomicBoolean routeCalled = new AtomicBoolean(false);
                doAnswer(inv -> {
                        routeCalled.set(true);
                        return null;
                }).when(messageRoutingService).routeMessage(any());

                // Act
                handler.handleTextMessage(session, new TextMessage(payload));

                // Assert
                assertFalse(routeCalled.get(), "routeMessage should NOT have been called");
                verify(session, atLeastOnce()).sendMessage(any(TextMessage.class));
        }

        @Test
        void testHandleValidationFailure() throws Exception {
                // Arrange
                SessionRegistry sessionRegistry = mock(SessionRegistry.class);
                MessageRoutingService messageRoutingService = mock(MessageRoutingService.class);
                ClientRepository clientRepository = mock(ClientRepository.class);
                MessageValidator messageValidator = mock(MessageValidator.class);
                AuditService auditService = mock(AuditService.class);
                VaultAuthorityService vaultAuthorityService = mock(VaultAuthorityService.class);
                WebSocketSession session = mock(WebSocketSession.class);

                SignalingHandler handler = new SignalingHandler(sessionRegistry, messageRoutingService,
                                clientRepository,
                                objectMapper,
                                messageValidator,
                                auditService,
                                vaultAuthorityService);

                AuthMessage authMsg = new AuthMessage();
                authMsg.setType("AUTH");
                authMsg.setClientId(""); // Invalid client ID
                String payload = objectMapper.writeValueAsString(authMsg);

                when(session.getId()).thenReturn("session1");
                doThrow(new IllegalArgumentException("Client ID is required")).when(messageValidator)
                                .validateAuth(any());

                // Act
                handler.handleTextMessage(session, new TextMessage(payload));

                // Assert
                verify(session, atLeastOnce()).sendMessage(argThat(msg -> {
                        if (msg instanceof TextMessage) {
                                String p = ((TextMessage) msg).getPayload();
                                return p.contains("ERROR") && p.contains("Client ID is required");
                        }
                        return false;
                }));
        }
}
