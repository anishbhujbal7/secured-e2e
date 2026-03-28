import React from 'react';
import { Shield } from 'lucide-react';

export const AuthLayout = ({ children, title, subtitle }: { children: React.ReactNode, title: string, subtitle: string }) => {
    return (
        <div className="min-h-screen bg-background flex items-center justify-center p-4 relative overflow-hidden">
            {/* Decorative Background Elements */}
            <div className="absolute top-[-10%] left-[-10%] w-[40%] h-[40%] bg-primary/10 rounded-full blur-[120px]" />
            <div className="absolute bottom-[-10%] right-[-10%] w-[40%] h-[40%] bg-accent/10 rounded-full blur-[120px]" />

            <div className="w-full max-w-md z-10 space-y-8">
                <div className="flex flex-col items-center text-center space-y-2">
                    <div className="p-3 rounded-2xl bg-primary/10 text-primary mb-2 ring-1 ring-primary/20">
                        <Shield size={40} />
                    </div>
                    <h1 className="text-3xl font-bold text-text-primary tracking-tight">{title}</h1>
                    <p className="text-text-secondary">{subtitle}</p>
                </div>

                <div className="glass rounded-2xl shadow-2xl p-8 border border-white/5">
                    {children}
                </div>

                <p className="text-center text-xs text-text-muted">
                    Vault-Based Secure Communication Protocol <br />
                    Version 1.0.0-PRO
                </p>
            </div>
        </div>
    );
};
