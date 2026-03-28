package com.zerotrust.server.service;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.web.socket.WebSocketSession;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

/**
 * Unit tests for SessionRegistry - Phase 12
 */
class SessionRegistryTest {

    private SessionRegistry sessionRegistry;
    private WebSocketSession mockSession1;
    private WebSocketSession mockSession2;

    @BeforeEach
    void setUp() {
        sessionRegistry = new SessionRegistry();
        mockSession1 = mock(WebSocketSession.class);
        mockSession2 = mock(WebSocketSession.class);

        when(mockSession1.getId()).thenReturn("session-1");
        when(mockSession1.isOpen()).thenReturn(true);

        when(mockSession2.getId()).thenReturn("session-2");
        when(mockSession2.isOpen()).thenReturn(true);
    }

    @Test
    void testRegisterSession() {
        sessionRegistry.registerSession("user1", mockSession1);

        WebSocketSession retrieved = sessionRegistry.getSession("user1");
        assertNotNull(retrieved);
        assertEquals(mockSession1, retrieved);
    }

    @Test
    void testRemoveSession() {
        sessionRegistry.registerSession("user1", mockSession1);
        sessionRegistry.removeSession("user1");

        WebSocketSession retrieved = sessionRegistry.getSession("user1");
        assertNull(retrieved);
    }

    @Test
    void testIsOnline() {
        sessionRegistry.registerSession("user1", mockSession1);

        assertTrue(sessionRegistry.isOnline("user1"));
        assertFalse(sessionRegistry.isOnline("user2"));
    }

    @Test
    void testIsOnlineWithClosedSession() {
        when(mockSession1.isOpen()).thenReturn(false);
        sessionRegistry.registerSession("user1", mockSession1);

        assertFalse(sessionRegistry.isOnline("user1"));
    }

    @Test
    void testGetActiveSessionCount() {
        assertEquals(0, sessionRegistry.getActiveSessionCount());

        sessionRegistry.registerSession("user1", mockSession1);
        assertEquals(1, sessionRegistry.getActiveSessionCount());

        sessionRegistry.registerSession("user2", mockSession2);
        assertEquals(2, sessionRegistry.getActiveSessionCount());

        sessionRegistry.removeSession("user1");
        assertEquals(1, sessionRegistry.getActiveSessionCount());
    }

    @Test
    void testGetMetadata() {
        sessionRegistry.registerSession("user1", mockSession1);

        SessionRegistry.SessionMetadata metadata = sessionRegistry.getMetadata("user1");
        assertNotNull(metadata);
        assertEquals("session-1", metadata.getSessionId());
    }

    @Test
    void testReplaceSession() {
        sessionRegistry.registerSession("user1", mockSession1);
        sessionRegistry.registerSession("user1", mockSession2);

        WebSocketSession retrieved = sessionRegistry.getSession("user1");
        assertEquals(mockSession2, retrieved);
        assertEquals(1, sessionRegistry.getActiveSessionCount());
    }
}
