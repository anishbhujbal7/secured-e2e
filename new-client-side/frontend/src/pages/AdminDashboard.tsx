import { ShieldAlert, Users, Server, Activity } from 'lucide-react';
import { Button } from '../components/ui/Button';
import { useNavigate } from 'react-router-dom';

export const AdminDashboard = () => {
    const navigate = useNavigate();

    const stats = [
        { label: 'Active Sessions', value: '12', icon: <Activity size={16} /> },
        { label: 'Total Clients', value: '45', icon: <Users size={16} /> },
        { label: 'System Health', value: 'Optimal', icon: <Server size={16} /> },
    ];

    return (
        <div className="min-h-screen bg-background flex flex-col items-center justify-center p-6 space-y-8 animate-in fade-in duration-700">
            <div className="relative">
                <div className="h-24 w-24 rounded-full bg-danger/10 flex items-center justify-center text-danger border border-danger/20 shadow-[0_0_30px_rgba(239,68,68,0.2)]">
                    <ShieldAlert size={48} />
                </div>
                <div className="absolute top-0 right-0 h-4 w-4 bg-success rounded-full ring-4 ring-background animate-pulse" />
            </div>

            <div className="text-center space-y-2">
                <h1 className="text-3xl font-bold tracking-tight text-text-primary">Admin Central Authority</h1>
                <p className="text-text-muted max-w-md mx-auto">
                    Authorized personnel only. This terminal provides core oversight and management for the Zero-Trust mesh network.
                </p>
            </div>

            <div className="grid grid-cols-1 md:grid-cols-3 gap-4 w-full max-w-4xl">
                {stats.map((stat, idx) => (
                    <div key={idx} className="glass p-6 rounded-2xl border border-white/5 flex flex-col items-center text-center space-y-2">
                        <div className="p-2 rounded-lg bg-white/5 text-primary">
                            {stat.icon}
                        </div>
                        <p className="text-[10px] uppercase font-bold tracking-widest text-text-muted">{stat.label}</p>
                        <p className="text-xl font-bold text-text-primary">{stat.value}</p>
                    </div>
                ))}
            </div>

            <div className="flex gap-4">
                <Button variant="danger" size="lg" className="rounded-2xl">EMERGENCY LOCKDOWN</Button>
                <Button variant="outline" size="lg" className="rounded-2xl" onClick={() => navigate('/')}>RETURN TO DASHBOARD</Button>
            </div>

            <div className="text-[10px] text-text-muted uppercase font-bold tracking-[0.3em] opacity-30">
                System Logs Syncing...
            </div>
        </div>
    );
};
