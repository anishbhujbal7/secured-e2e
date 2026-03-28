import { create } from 'zustand';
import type { AuthState, UserRole } from '../types';

interface AuthStore extends AuthState {
    login: (username: string, domain: string, identityId: string, role: UserRole, mode: 'normal' | 'secure') => void;
    logout: () => void;
}

export const useAuthStore = create<AuthStore>((set) => ({
    user: null,
    loginMode: 'normal',
    isAuthenticated: false,
    login: (username, domain, identityId, role, mode) => set({
        user: { username, domain, role, identityId },
        loginMode: mode,
        isAuthenticated: true,
    }),
    logout: () => {
        // Clear session-level trust state if necessary
        set({ user: null, loginMode: 'normal', isAuthenticated: false });
    },
}));
