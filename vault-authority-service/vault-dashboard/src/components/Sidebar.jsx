import React from 'react';
import { LayoutDashboard, Server, Shield, Activity, Lock, Globe, Zap, RefreshCw } from 'lucide-react';
import { clsx } from 'clsx';

export default function Sidebar({ activeTab, setActiveTab }) {
    const items = [
        { id: 'dashboard', label: 'Overview', icon: LayoutDashboard },
        { id: 'servers', label: 'Servers', icon: Server },
        { id: 'security', label: 'Security', icon: Shield },
        { id: 'nonces', label: 'Replay Defense', icon: RefreshCw },
        { id: 'analytics', label: 'Analytics', icon: Zap },
        { id: 'logs', label: 'Audit Logs', icon: Activity },
        { id: 'transparency', label: 'Transparency', icon: Lock },
        { id: 'map', label: 'Global Map', icon: Globe },
    ];

    return (
        <div className="w-64 h-screen bg-notion-sidebar border-r border-notion-border flex flex-col p-4">
            <div className="flex items-center gap-3 mb-8 px-2">
                <div className="w-8 h-8 bg-notion-muted rounded-md flex items-center justify-center">
                    <Lock className="w-5 h-5 text-notion-bg" />
                </div>
                <h1 className="font-semibold text-notion-text text-lg tracking-tight">Vault Authority</h1>
            </div>

            <nav className="space-y-1">
                {items.map((item) => {
                    const Icon = item.icon;
                    const isActive = activeTab === item.id;
                    return (
                        <button
                            key={item.id}
                            onClick={() => setActiveTab(item.id)}
                            className={clsx(
                                "w-full flex items-center gap-3 px-3 py-1.5 rounded-sm text-sm font-medium transition-colors",
                                isActive
                                    ? "bg-notion-hover text-notion-text"
                                    : "text-notion-muted hover:bg-notion-hover hover:text-notion-text"
                            )}
                        >
                            <Icon className="w-4 h-4" />
                            {item.label}
                        </button>
                    );
                })}
            </nav>

            <div className="mt-auto px-2">
                <div className="flex items-center gap-2 text-xs text-notion-muted">
                    <div className="w-2 h-2 rounded-full bg-green-500 animate-pulse"></div>
                    System Online
                </div>
            </div>
        </div>
    );
}
