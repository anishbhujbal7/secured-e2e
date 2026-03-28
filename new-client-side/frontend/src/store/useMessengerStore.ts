import { create } from 'zustand';
import type { MessengerState, Client, ChatMessage } from '../types';
import api from '../services/api';

interface MessengerStore extends MessengerState {
    fetchClients: () => Promise<void>;
    setActiveChat: (username: string | null) => void;
    fetchHistory: (username: string) => Promise<void>;
    addMessage: (message: ChatMessage) => void;
    sendMessage: (to: string, text: string) => Promise<void>;
    setLoading: (loading: boolean) => void;
}

export const useMessengerStore = create<MessengerStore>((set, get) => ({
    clients: [],
    activeChat: null,
    messages: [],
    loading: false,

    setLoading: (loading) => set({ loading }),

    fetchClients: async () => {
        try {
            const auth = (await import('./useAuthStore')).useAuthStore.getState();
            if (!auth.user?.domain) return;

            set({ loading: true });
            const clients = await api.get(`/connection/users?domain=${auth.user.domain}`) as Client[];
            // Ensure clients is always an array
            set({ clients: Array.isArray(clients) ? clients : [], loading: false });
        } catch (error) {
            console.error('Failed to fetch clients:', error);
            set({ clients: [], loading: false });
        }
    },

    setActiveChat: (username) => {
        set({ activeChat: username });
        if (username) {
            get().fetchHistory(username);
        } else {
            set({ messages: [] });
        }
    },

    fetchHistory: async (username) => {
        try {
            set({ loading: true });
            const messages = await api.get(`/connection/messages?username=${username}`) as ChatMessage[];
            set({ messages, loading: false });
        } catch (error) {
            console.error('Failed to fetch history:', error);
            set({ loading: false });
        }
    },

    addMessage: (message) => set((state) => ({
        messages: [...state.messages, message]
    })),

    sendMessage: async (to, text) => {
        try {
            const auth = (await import('./useAuthStore')).useAuthStore.getState();
            if (!auth.user) throw new Error('Not authenticated');

            // Optimistically add message to UI
            const optimisticMessage: ChatMessage = {
                from: auth.user.username + '@' + auth.user.domain,
                to,
                messageText: text,
                isOutgoing: true,
                timestamp: Date.now(),
                encrypted: false
            };

            get().addMessage(optimisticMessage);

            // Send to backend
            await api.post('/connection/send', {
                to,
                text,
                from: auth.user.username + '@' + auth.user.domain
            });
        } catch (error) {
            console.error('Failed to send message:', error);
            throw error;
        }
    },
}));
