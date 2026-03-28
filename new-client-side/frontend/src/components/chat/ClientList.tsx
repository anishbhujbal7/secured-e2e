import { useEffect, useState } from 'react';
import { Search, RefreshCw, Filter } from 'lucide-react';
import { useMessengerStore } from '../../store/useMessengerStore';
import { useAuthStore } from '../../store/useAuthStore';
import { ClientItem } from './ClientItem';
import { Input } from '../ui/Input';
import { Button } from '../ui/Button';

export const ClientList = () => {
    const { clients, activeChat, setActiveChat, fetchClients, loading } = useMessengerStore();
    const [search, setSearch] = useState('');

    useEffect(() => {
        fetchClients();
        // Poll for status updates every 10 seconds
        const interval = setInterval(fetchClients, 10000);
        return () => clearInterval(interval);
    }, [fetchClients]);

    const auth = useAuthStore((state: any) => state.user);
    const filteredClients = clients.filter(c =>
        (c.username !== auth?.username && (auth?.identityId ? c.username !== auth.identityId : true)) &&
        (c.username.toLowerCase().includes(search.toLowerCase()) ||
            c.domain.toLowerCase().includes(search.toLowerCase()))
    );

    return (
        <div className="w-80 h-full border-r border-white/5 flex flex-col bg-sidebar/30 backdrop-blur-sm z-20">
            {/* Search & Action Header */}
            <div className="p-4 space-y-4">
                <div className="flex items-center justify-between px-1">
                    <h2 className="text-lg font-bold text-text-primary tracking-tight">Messages</h2>
                    <Button variant="ghost" size="icon" onClick={() => fetchClients()} disabled={loading} className="rounded-full h-8 w-8">
                        <RefreshCw size={14} className={loading ? 'animate-spin' : ''} />
                    </Button>
                </div>
                <Input
                    placeholder="Filter identities..."
                    icon={<Search size={16} />}
                    value={search}
                    onChange={(e) => setSearch(e.target.value)}
                    className="bg-sidebar border-none focus:ring-0"
                />
            </div>

            {/* Client Entries */}
            <div className="flex-1 overflow-y-auto px-2 pb-4 space-y-1 custom-scrollbar">
                {loading && clients.length === 0 ? (
                    <div className="flex flex-col items-center justify-center h-40 space-y-2 opacity-40">
                        <div className="h-6 w-6 border-2 border-primary border-t-transparent rounded-full animate-spin" />
                        <p className="text-[10px] uppercase font-bold tracking-widest">Scanning Network...</p>
                    </div>
                ) : filteredClients.length > 0 ? (
                    filteredClients.map((client) => (
                        <ClientItem
                            key={`${client.username}-${client.domain}`}
                            client={client}
                            isActive={activeChat === client.username}
                            onClick={() => setActiveChat(client.username)}
                        />
                    ))
                ) : (
                    <div className="text-center py-12 px-6">
                        <p className="text-sm text-text-muted italic">No clients found matching "{search}"</p>
                    </div>
                )}
            </div>

            {/* Bottom Status / Filter Toggle */}
            <div className="p-3 border-t border-white/5 bg-active/10 flex items-center justify-between">
                <div className="flex gap-2">
                    <div className="h-1.5 w-1.5 rounded-full bg-success" />
                    <span className="text-[10px] text-text-muted font-bold uppercase tracking-tighter">Discovery Active</span>
                </div>
                <Filter size={12} className="text-text-muted cursor-not-allowed" />
            </div>
        </div>
    );
};
