export type UserRole = 'USER' | 'ADMIN' | 'AUDITOR';

export interface User {
    username: string;
    domain: string;
    role: UserRole;
    identityId?: string;
}

export interface Client {
    username: string;
    domain: string;
    connected: boolean;
    signingPublicKey?: string;
    lastSeen?: number;
}

export interface ChatMessage {
    id?: string;
    from: string;
    to: string;
    messageText: string;
    isOutgoing: boolean;
    timestamp: number;
    encrypted?: boolean;
}

export interface AuthState {
    user: User | null;
    loginMode: 'normal' | 'secure';
    isAuthenticated: boolean;
}

export interface MessengerState {
    clients: Client[];
    activeChat: string | null;
    messages: ChatMessage[];
    loading: boolean;
}
