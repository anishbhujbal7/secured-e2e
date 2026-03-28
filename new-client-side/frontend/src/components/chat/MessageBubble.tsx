import { cn } from '../../utils/cn';
import type { ChatMessage } from '../../types';
import { Shield, Clock } from 'lucide-react';

interface MessageBubbleProps {
    message: ChatMessage;
}

export const MessageBubble = ({ message }: MessageBubbleProps) => {
    const isOutgoing = message.isOutgoing;

    return (
        <div className={cn(
            "flex w-full mb-4 animate-in fade-in slide-in-from-bottom-2 duration-300",
            isOutgoing ? "justify-end" : "justify-start"
        )}>
            <div className={cn(
                "max-w-[70%] group relative",
                isOutgoing ? "items-end" : "items-start"
            )}>
                {/* Peer Name for Incoming */}
                {!isOutgoing && (
                    <span className="text-[10px] text-text-muted font-bold uppercase tracking-widest ml-1 mb-1 block">
                        {message.from}
                    </span>
                )}

                <div className={cn(
                    "px-4 py-3 rounded-2xl shadow-sm text-sm relative overflow-hidden",
                    isOutgoing
                        ? "bg-primary text-white rounded-tr-none"
                        : "glass text-text-primary rounded-tl-none border border-white/5"
                )}>
                    {/* Content */}
                    <p className="leading-relaxed">{message.messageText}</p>

                    {/* Metadata Footer */}
                    <div className={cn(
                        "flex items-center gap-2 mt-2 opacity-50 text-[9px] font-medium",
                        isOutgoing ? "justify-end" : "justify-start"
                    )}>
                        <Clock size={10} />
                        <span>{new Date(message.timestamp).toLocaleTimeString([], { hour: '2-digit', minute: '2-digit' })}</span>
                        {message.encrypted && <Shield size={10} className="text-accent" />}
                    </div>

                    {/* Background Highlight for Secure Messages */}
                    {message.encrypted && (
                        <div className="absolute top-0 right-0 p-1 opacity-10">
                            <Shield size={32} />
                        </div>
                    )}
                </div>
            </div>
        </div>
    );
};
