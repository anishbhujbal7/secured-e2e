import { useEffect } from 'react';
import SockJS from 'sockjs-client';
import { Client } from '@stomp/stompjs';
import { useMessengerStore } from '../store/useMessengerStore';
import { useAuthStore } from '../store/useAuthStore';
import type { ChatMessage } from '../types';

export const useWebSocket = () => {
    const { addMessage, fetchClients } = useMessengerStore();
    const { isAuthenticated, user } = useAuthStore();

    useEffect(() => {
        if (!isAuthenticated || !user) return;

        const socket = new SockJS('/ws');
        const stompClient = new Client({
            webSocketFactory: () => socket,
            debug: (str) => console.log('[STOMP]:', str),
            reconnectDelay: 5000,
            heartbeatIncoming: 4000,
            heartbeatOutgoing: 4000,
        });

        stompClient.onConnect = () => {
            console.log('[STOMP]: Connected');

            // Subscribe to personal message topic
            stompClient.subscribe('/topic/messages', (message) => {
                const payload = JSON.parse(message.body);
                console.log('[STOMP]: Received', payload);

                // Add to store if message is addressed to us or from a peer we care about
                // In this MVP, /topic/messages is global for simplicity, 
                // but we filter locally if needed.
                const msg: ChatMessage = {
                    from: payload.from,
                    to: user.username,
                    messageText: payload.messageText,
                    isOutgoing: payload.isOutgoing,
                    timestamp: payload.timestamp,
                    encrypted: true
                };

                addMessage(msg);
            });

            // Subscribe to user status updates
            stompClient.subscribe('/topic/users', () => {
                fetchClients();
            });
        };

        stompClient.onStompError = (frame) => {
            console.error('[STOMP Error]:', frame.headers['message']);
        };

        stompClient.activate();

        return () => {
            stompClient.deactivate();
        };
    }, [isAuthenticated, user, addMessage, fetchClients]);
};
