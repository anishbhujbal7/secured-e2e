import React from 'react';
import { Sidebar } from '../components/layout/Sidebar';

export const DashboardLayout = ({ children }: { children: React.ReactNode }) => {
    return (
        <div className="flex h-screen w-full bg-background overflow-hidden text-text-primary font-sans">
            {/* Section 1: Sidebar */}
            <Sidebar />

            {/* Section 2 & 3 Container */}
            <main className="flex-1 flex overflow-hidden h-full relative">
                {/* Background Decorative Blurs */}
                <div className="absolute top-[20%] right-[-5%] w-[30%] h-[30%] bg-primary/5 rounded-full blur-[100px] pointer-events-none" />
                <div className="absolute bottom-[-10%] left-[-5%] w-[30%] h-[30%] bg-accent/5 rounded-full blur-[100px] pointer-events-none" />

                {children}
            </main>
        </div>
    );
};
