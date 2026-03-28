package com.zerotrust.server.service;

import com.zerotrust.server.model.ChatMessage;
import com.zerotrust.server.model.MessageEntity;
import com.zerotrust.server.repository.MessageRepository;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.web.socket.TextMessage;
import org.springframework.web.socket.WebSocketSession;

import java.util.Arrays;
import java.util.Collections;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

/**
 * Unit tests for MessageRoutingService - Phase 14
 */
@ExtendWith(MockitoExtension.class)
class MessageRoutingServiceTest {

    @Mock
    private SessionRegistry sessionRegistry;

    @Mock
    private MessageRepository messageRepository;

    @Mock
    private ObjectMapper objectMapper;

    @Mock
    private WebSocketSession webSocketSession;

    @Mock
    private AuditService auditService;

    @InjectMocks
    private MessageRoutingService messageRoutingService;

    private ChatMessage testMessage;

    @BeforeEach
    void setUp() {
        testMessage = ChatMessage.builder()
                .from("user1")
                .to("user2")
                .payload("test-payload")
                .build();
        testMessage.setType("MESSAGE");
    }

    @Test
    void testRouteMessageToOnlineClient() throws Exception {
        // Arrange
        when(sessionRegistry.isOnline("user2")).thenReturn(true);
        when(sessionRegistry.getSession("user2")).thenReturn(webSocketSession);
        when(webSocketSession.isOpen()).thenReturn(true);
        when(objectMapper.writeValueAsString(any())).thenReturn("{\"type\":\"MESSAGE\"}");

        // Act
        messageRoutingService.routeMessage(testMessage);

        // Assert
        verify(sessionRegistry).isOnline("user2");
        verify(webSocketSession).sendMessage(any(TextMessage.class));
        verify(messageRepository, never()).save(any(MessageEntity.class));
    }

    @Test
    void testRouteMessageToOfflineClient() {
        // Arrange
        when(sessionRegistry.isOnline("user2")).thenReturn(false);

        // Act
        messageRoutingService.routeMessage(testMessage);

        // Assert
        verify(sessionRegistry).isOnline("user2");
        verify(messageRepository).save(any(MessageEntity.class));
    }

    @Test
    void testDeliverOfflineMessages() throws Exception {
        // Arrange
        MessageEntity message1 = MessageEntity.builder()
                .id(1L)
                .sender("user1")
                .receiver("user2")
                .payload("payload1")
                .delivered(false)
                .build();

        MessageEntity message2 = MessageEntity.builder()
                .id(2L)
                .sender("user3")
                .receiver("user2")
                .payload("payload2")
                .delivered(false)
                .build();

        List<MessageEntity> offlineMessages = Arrays.asList(message1, message2);

        when(messageRepository.findByReceiverAndDeliveredFalseOrderByTimestampAsc("user2"))
                .thenReturn(offlineMessages);
        when(sessionRegistry.getSession("user2")).thenReturn(webSocketSession);
        when(webSocketSession.isOpen()).thenReturn(true);
        when(objectMapper.writeValueAsString(any())).thenReturn("{\"type\":\"MESSAGE\"}");

        // Act
        messageRoutingService.deliverOfflineMessages("user2");

        // Assert
        verify(webSocketSession, times(2)).sendMessage(any(TextMessage.class));
        verify(messageRepository, times(2)).markAsDelivered(anyLong());
        verify(messageRepository).deleteDeliveredMessages();
    }

    @Test
    void testDeliverOfflineMessagesNoMessages() {
        // Arrange
        when(messageRepository.findByReceiverAndDeliveredFalseOrderByTimestampAsc("user2"))
                .thenReturn(Collections.emptyList());

        // Act
        messageRoutingService.deliverOfflineMessages("user2");

        // Assert
        verify(sessionRegistry, never()).getSession(anyString());
        verify(messageRepository, never()).markAsDelivered(anyLong());
    }

    @Test
    void testGetOfflineMessageCount() {
        // Arrange
        when(messageRepository.countByReceiverAndDeliveredFalse("user2")).thenReturn(5L);

        // Act
        long count = messageRoutingService.getOfflineMessageCount("user2");

        // Assert
        assertEquals((long) 5, (long) count);
        verify(messageRepository).countByReceiverAndDeliveredFalse("user2");
    }

    @Test
    void testRouteMessageByUsername() {
        // Setup: alice@localhost -> clientId mapping
        when(sessionRegistry.getClientIdByUsername("alice@localhost"))
                .thenReturn("client-alice-123");
        when(sessionRegistry.isOnline("client-alice-123")).thenReturn(true);
        when(sessionRegistry.getSession("client-alice-123")).thenReturn(webSocketSession);
        when(webSocketSession.isOpen()).thenReturn(true);

        ChatMessage message = ChatMessage.builder()
                .from("bob")
                .to("alice@localhost")  // Username instead of clientId
                .payload("encrypted-data")
                .build();
        message.setType("MESSAGE");

        messageRoutingService.routeMessage(message);

        // Verify message was routed to resolved clientId
        verify(sessionRegistry).getSession("client-alice-123");
    }
}
