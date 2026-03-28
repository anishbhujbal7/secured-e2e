import React from 'react';
import { Navigate } from 'react-router-dom';
import { useAuthStore } from '../../store/useAuthStore';
import type { UserRole } from '../../types';

interface RBACProps {
    children: React.ReactNode;
    allowedRoles: UserRole[];
    fallback?: React.ReactNode;
}

export const CanAccess = ({ children, allowedRoles, fallback = null }: RBACProps) => {
    const user = useAuthStore(state => state.user);

    if (!user || !allowedRoles.includes(user.role)) {
        return <>{fallback}</>;
    }

    return <>{children}</>;
};

export const AdminRoute = ({ children }: { children: React.ReactNode }) => {
    const user = useAuthStore(state => state.user);
    const isAuthenticated = useAuthStore(state => state.isAuthenticated);

    if (!isAuthenticated) return <Navigate to="/login" />
    if (user?.role !== 'ADMIN') return <Navigate to="/" />

    return <>{children}</>;
};

export const usePermissions = () => {
    const user = useAuthStore(state => state.user);

    return {
        isAdmin: user?.role === 'ADMIN',
        isUser: user?.role === 'USER',
        role: user?.role,
        hasRole: (roles: UserRole[]) => user ? roles.includes(user.role) : false
    };
};
