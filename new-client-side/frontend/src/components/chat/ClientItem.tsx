import { Shield } from 'lucide-react';
import { cn } from '../../utils/cn';
import type { Client } from '../../types';

interface ClientItemProps {
    client: Client;
    isActive: boolean;
    onClick: () => void;
}

export const ClientItem = ({ client, isActive, onClick }: ClientItemProps) => {
    return (
        <button
            onClick={onClick}
            className={cn(
                "w-full flex items-center gap-3 p-3 rounded-xl transition-all duration-200 group relative",
                isActive
                    ? "bg-primary/10 border border-primary/20"
                    : "hover:bg-white/5 border border-transparent"
            )}
        >
            {/* Avatar with Status Blob */}
            <div className="relative">
                <div className={cn(
                    "h-10 w-10 rounded-full flex items-center justify-center text-sm font-bold shadow-lg",
                    isActive ? "bg-primary text-white" : "bg-sidebar border border-active text-text-secondary"
                )}>
                    {client.username.substring(0, 2).toUpperCase()}
                </div>
                {client.connected && (
                    <div className="absolute -bottom-0.5 -right-0.5 h-3 w-3 bg-success rounded-full ring-2 ring-sidebar shadow-[0_0_8px_rgba(34,197,94,0.4)]" />
                )}
            </div>

            {/* Identity Info */}
            <div className="flex-1 text-left min-w-0">
                <div className="flex items-center justify-between">
                    <span className={cn(
                        "font-semibold text-sm truncate uppercase tracking-tight",
                        isActive ? "text-primary" : "text-text-primary"
                    )}>
                        {client.username}
                    </span>
                    <span className="text-[10px] text-text-muted">
                        {client.lastSeen ? new Date(client.lastSeen).toLocaleTimeString([], { hour: '2-digit', minute: '2-digit' }) : 'Offline'}
                    </span>
                </div>
                <p className="text-xs text-text-secondary truncate mt-0.5">
                    {client.domain}
                </p>
            </div>

            {/* Selected Indicator */}
            {isActive && (
                <div className="absolute right-3 top-1/2 -translate-y-1/2 text-primary opacity-50">
                    <Shield size={14} />
                </div>
            )}
        </button>
    );
};
