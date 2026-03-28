import React, { useState } from 'react';
import { Send, Paperclip, Smile, Zap } from 'lucide-react';
import { Button } from '../ui/Button';
import { cn } from '../../utils/cn';

interface MessageComposerProps {
    onSend: (text: string) => void;
    disabled?: boolean;
}

export const MessageComposer = ({ onSend, disabled }: MessageComposerProps) => {
    const [text, setText] = useState('');

    const handleSubmit = (e: React.FormEvent) => {
        e.preventDefault();
        if (text.trim() && !disabled) {
            onSend(text.trim());
            setText('');
        }
    };

    return (
        <form
            onSubmit={handleSubmit}
            className="p-4 bg-sidebar/50 border-t border-white/5 backdrop-blur-md"
        >
            <div className="relative flex items-end gap-3 max-w-5xl mx-auto">
                {/* Attachment Placeholder */}
                <Button variant="ghost" size="icon" type="button" className="shrink-0 text-text-muted hover:text-text-primary rounded-xl">
                    <Paperclip size={20} />
                </Button>

                {/* Input Area */}
                <div className="flex-1 relative">
                    <textarea
                        value={text}
                        onChange={(e) => setText(e.target.value)}
                        disabled={disabled}
                        placeholder="Compose secure pulse..."
                        rows={1}
                        onKeyDown={(e) => {
                            if (e.key === 'Enter' && !e.shiftKey) {
                                e.preventDefault();
                                handleSubmit(e);
                            }
                        }}
                        className={cn(
                            "w-full bg-active/40 border-none rounded-2xl px-4 py-3 pb-3 text-sm text-text-primary placeholder:text-text-muted focus:ring-2 focus:ring-primary/20 resize-none transition-all custom-scrollbar",
                            disabled && "opacity-50 cursor-not-allowed"
                        )}
                    />
                    <div className="absolute right-3 bottom-3 flex items-center gap-2 text-text-muted">
                        <Smile size={18} className="cursor-pointer hover:text-text-primary transition-colors" />
                    </div>
                </div>

                {/* Send Action */}
                <Button
                    type="submit"
                    disabled={!text.trim() || disabled}
                    className="shrink-0 rounded-2xl h-[44px] w-[44px] flex items-center justify-center p-0"
                >
                    <Send size={18} className={cn("transition-transform", text.trim() && "translate-x-0.5 -translate-y-0.5")} />
                </Button>
            </div>

            {/* Session Note */}
            <div className="flex justify-center mt-2">
                <p className="text-[9px] text-text-muted uppercase font-bold tracking-widest flex items-center gap-1.5">
                    <Zap size={10} className="text-primary" /> End-to-End Vault Tunnel Active
                </p>
            </div>
        </form>
    );
};
