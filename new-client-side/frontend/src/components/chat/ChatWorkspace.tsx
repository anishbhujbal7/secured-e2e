import { useEffect, useRef } from 'react';
import { useMessengerStore } from '../../store/useMessengerStore';
import { useAuthStore } from '../../store/useAuthStore';
import { MessageBubble } from './MessageBubble';
import { MessageComposer } from './MessageComposer';
import { Phone, Video, MoreVertical, Shield, User } from 'lucide-react';
import { Button } from '../ui/Button';

export const ChatWorkspace = () => {
    const { activeChat, messages, loading, sendMessage, clients } = useMessengerStore();
    const user = useAuthStore((state: any) => state.user);
    const scrollRef = useRef<HTMLDivElement>(null);

    const peer = clients.find(c => c.username === activeChat);

    useEffect(() => {
        if (scrollRef.current) {
            scrollRef.current.scrollTop = scrollRef.current.scrollHeight;
        }
    }, [messages]);

    const handleSendMessage = async (text: string) => {
        if (!activeChat || !user) return;

        try {
            await sendMessage(activeChat, text);
        } catch (error) {
            console.error('Failed to send message:', error);
            // Could show error toast here
        }
    };

    if (!activeChat) return null;

    return (
        <div className="flex-1 flex flex-col h-full bg-background relative overflow-hidden animate-in fade-in duration-300">
            {/* Header */}
            <header className="h-20 border-bottom border-white/5 flex items-center justify-between px-6 bg-sidebar/20 backdrop-blur-xl z-10 shrink-0">
                <div className="flex items-center gap-4">
                    <div className="relative">
                        <div className="h-10 w-10 rounded-2xl bg-active flex items-center justify-center text-text-primary font-bold border border-white/5">
                            {activeChat.substring(0, 2).toUpperCase()}
                        </div>
                        {peer?.connected && (
                            <div className="absolute -bottom-1 -right-1 h-3.5 w-3.5 bg-success rounded-full ring-2 ring-sidebar" />
                        )}
                    </div>
                    <div>
                        <h2 className="text-sm font-bold text-text-primary tracking-tight">{activeChat}</h2>
                        <p className="text-[10px] text-text-muted flex items-center gap-1.5 uppercase font-bold tracking-widest mt-0.5">
                            <Shield size={10} className="text-success" /> Verified Peer Identity
                        </p>
                    </div>
                </div>

                <div className="flex items-center gap-2">
                    <Button variant="ghost" size="icon" className="text-text-muted cursor-not-allowed opacity-40"><Phone size={18} /></Button>
                    <Button variant="ghost" size="icon" className="text-text-muted cursor-not-allowed opacity-40"><Video size={18} /></Button>
                    <div className="h-6 w-px bg-white/5 mx-2" />
                    <Button variant="ghost" size="icon" className="text-text-muted hover:text-text-primary"><MoreVertical size={18} /></Button>
                </div>
            </header>

            {/* Messages Scroll Area */}
            <div
                ref={scrollRef}
                className="flex-1 overflow-y-auto p-6 space-y-2 custom-scrollbar"
            >
                {messages.length === 0 && !loading && (
                    <div className="h-full flex flex-col items-center justify-center space-y-4 opacity-30 grayscale">
                        <User size={64} strokeWidth={1} />
                        <div className="text-center">
                            <p className="text-sm font-medium">No encrypted pulses recorded</p>
                            <p className="text-[10px] uppercase font-bold tracking-[0.2em] mt-1">Establish Handshake to Begin</p>
                        </div>
                    </div>
                )}

                {messages.map((msg, idx) => (
                    <MessageBubble key={`${msg.timestamp}-${idx}`} message={msg} />
                ))}

                {loading && (
                    <div className="flex justify-start animate-pulse">
                        <div className="h-12 w-32 glass rounded-2xl rounded-tl-none" />
                    </div>
                )}
            </div>

            {/* Composer */}
            <MessageComposer onSend={handleSendMessage} disabled={loading} />
        </div>
    );
};
