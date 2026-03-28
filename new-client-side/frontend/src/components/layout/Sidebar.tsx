import React from 'react';
import { MessageSquare, Users, FileText, LogOut, Shield } from 'lucide-react';
import { cn } from '../../utils/cn';
import { useUIStore } from '../../store/useUIStore';
import type { DashboardView } from '../../store/useUIStore';
import { useAuthStore } from '../../store/useAuthStore';

export const Sidebar = () => {
    const { activeView, setActiveView } = useUIStore();
    const { logout } = useAuthStore();

    const navItems: { id: DashboardView; icon: React.ReactNode; label: string }[] = [
        { id: 'chats', icon: <MessageSquare size={20} />, label: 'Chats' },
        { id: 'groups', icon: <Users size={20} />, label: 'Groups' },
        { id: 'invoice', icon: <FileText size={20} />, label: 'Invoice' },
    ];

    return (
        <div className="w-20 lg:w-64 h-full bg-sidebar flex flex-col items-center lg:items-stretch py-6 border-r border-white/5 z-30">
            {/* Brand Logo */}
            <div className="px-6 mb-10 flex items-center gap-3">
                <div className="p-2 rounded-xl bg-primary/10 text-primary ring-1 ring-primary/20">
                    <Shield size={24} />
                </div>
                <span className="hidden lg:block font-bold text-lg tracking-tight text-text-primary">VBSC PORTAL</span>
            </div>

            {/* Navigation */}
            <nav className="flex-1 px-3 space-y-2">
                {navItems.map((item) => (
                    <button
                        key={item.id}
                        onClick={() => setActiveView(item.id)}
                        className={cn(
                            "w-full flex items-center gap-4 px-4 py-3 rounded-xl transition-all duration-200 group relative",
                            activeView === item.id
                                ? "bg-primary/10 text-primary shadow-[inset_0_0_20px_rgba(99,102,241,0.05)]"
                                : "text-text-muted hover:text-text-primary hover:bg-white/5"
                        )}
                    >
                        <div className={cn(
                            "transition-transform duration-200",
                            activeView === item.id ? "scale-110" : "group-hover:scale-110"
                        )}>
                            {item.icon}
                        </div>
                        <span className="hidden lg:block font-medium text-sm">{item.label}</span>

                        {/* Active Indicator */}
                        {activeView === item.id && (
                            <div className="absolute left-0 w-1 h-6 bg-primary rounded-r-full" />
                        )}
                    </button>
                ))}
            </nav>

            {/* Footer Info / Logout */}
            <div className="px-3 space-y-2 mt-auto">
                <button
                    onClick={logout}
                    className="w-full flex items-center gap-4 px-4 py-3 rounded-xl text-text-muted hover:text-danger hover:bg-danger/10 transition-all duration-200 group"
                >
                    <div className="group-hover:animate-pulse">
                        <LogOut size={20} />
                    </div>
                    <span className="hidden lg:block font-medium text-sm">Logout</span>
                </button>

                <div className="hidden lg:block px-4 py-4 mt-4 glass rounded-xl border border-white/5">
                    <p className="text-[10px] text-text-muted uppercase font-bold tracking-widest mb-1">Protection</p>
                    <p className="text-[10px] text-success flex items-center gap-1 font-medium">
                        <span className="h-1.5 w-1.5 rounded-full bg-success shadow-[0_0_5px_#22c55e]" />
                        Active Session
                    </p>
                </div>
            </div>
        </div>
    );
};
