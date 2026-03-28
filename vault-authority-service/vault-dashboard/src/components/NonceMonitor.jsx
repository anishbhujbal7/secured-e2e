import React, { useEffect, useState } from 'react';
import { Shield, AlertTriangle, Clock, RefreshCw, BarChart2, ShieldCheck } from 'lucide-react';
import { BarChart, Bar, XAxis, YAxis, Tooltip, ResponsiveContainer, Cell } from 'recharts';
import api from '../api';
import Card from './Card';

export default function NonceMonitor() {
    const [stats, setStats] = useState(null);
    const [loading, setLoading] = useState(true);

    const fetchStats = async () => {
        try {
            const res = await api.get('/monitor/monitoring/nonces');
            setStats(res.data);
        } catch (err) {
            console.error(err);
        } finally {
            setLoading(false);
        }
    };

    useEffect(() => {
        fetchStats();
        const interval = setInterval(fetchStats, 5000);
        return () => clearInterval(interval);
    }, []);

    if (loading && !stats) return <div className="p-8 text-notion-muted">Establishing secure telemetry...</div>;

    const safeStats = stats || {};

    const chartData = [
        { name: 'Reuse Attempts', value: safeStats.clientNonceReuseAttempts || 0, color: '#DF5452' },
        { name: 'Expirations', value: safeStats.serverNonceExpirations || 0, color: '#D9730D' },
        { name: 'Rejections', value: safeStats.rejectionCounts || 0, color: '#FBC02D' },
        { name: 'Active', value: safeStats.activeNonces || 0, color: '#2383E2' }
    ];

    return (
        <div className="p-8 max-w-7xl mx-auto space-y-8">
            <header className="mb-8">
                <h1 className="text-3xl font-bold mb-1">Replay Defense</h1>
                <p className="text-notion-muted text-sm">Real-time monitoring of nonces and protocol freshless challenges.</p>
            </header>

            <div className="grid grid-cols-1 md:grid-cols-3 gap-6">
                <StatusCard title="Active Nonces" value={safeStats.activeNonces || 0} icon={Clock} subtext="Stored in memory (TTL: 15m)" />
                <StatusCard title="Replay Deflections" value={safeStats.clientNonceReuseAttempts || 0} icon={ShieldCheck} color="text-green-500" subtext="Client-side replays blocked" />
                <StatusCard title="Security Rejections" value={safeStats.rejectionCounts || 0} icon={AlertTriangle} color="text-red-500" subtext="Invalid challenges detected" />
            </div>

            <div className="grid grid-cols-1 lg:grid-cols-3 gap-8">
                <Card className="lg:col-span-2 h-[400px]">
                    <h3 className="text-xs font-bold uppercase text-notion-muted tracking-widest mb-8">Nonce Lifecycle Activity</h3>
                    <ResponsiveContainer width="100%" height="85%">
                        <BarChart data={chartData}>
                            <XAxis dataKey="name" stroke="#9B9A97" fontSize={10} tickLine={false} axisLine={false} />
                            <YAxis stroke="#9B9A97" fontSize={10} tickLine={false} axisLine={false} />
                            <Tooltip contentStyle={{ backgroundColor: '#191919', border: 'none' }} />
                            <Bar dataKey="value" radius={[4, 4, 0, 0]}>
                                {chartData.map((entry, index) => (
                                    <Cell key={`cell-${index}`} fill={entry.color} />
                                ))}
                            </Bar>
                        </BarChart>
                    </ResponsiveContainer>
                </Card>

                <Card className="space-y-6">
                    <h3 className="text-xs font-bold uppercase text-notion-muted tracking-widest flex items-center gap-2">
                        <RefreshCw className="w-4 h-4 text-blue-400" /> Cleanup Engine
                    </h3>
                    <div className="space-y-4">
                        <div className="p-4 bg-notion-bg rounded-md border border-notion-border space-y-2">
                            <p className="text-xs font-medium">Memory Management</p>
                            <p className="text-[10px] text-notion-muted leading-relaxed">
                                Self-cleaning scheduler runs every 60 seconds to prune expired nonces and maintain a low memory footprint.
                            </p>
                        </div>
                        <div className="space-y-2">
                            <MetricRow label="Cleanup Cycle" value="60s" />
                            <MetricRow label="Concurrency" value="ConcurrentHashMap" />
                            <MetricRow label="Binding Mode" value="Identity-Bound" />
                        </div>
                    </div>
                </Card>
            </div>
        </div>
    );
}

function StatusCard({ title, value, icon: Icon, color = "text-notion-text", subtext }) {
    return (
        <Card className="flex items-center gap-4 py-6">
            <div className="p-3 bg-notion-hover rounded-xl">
                <Icon className={`w-6 h-6 ${color}`} />
            </div>
            <div>
                <p className="text-[10px] font-bold uppercase text-notion-muted tracking-wider mb-1">{title}</p>
                <div className="flex items-baseline gap-2">
                    <p className="text-xl font-mono font-bold tracking-tight">{value}</p>
                    <p className="text-[10px] text-notion-muted truncate">{subtext}</p>
                </div>
            </div>
        </Card>
    );
}

function MetricRow({ label, value }) {
    return (
        <div className="flex justify-between items-center text-[10px]">
            <span className="text-notion-muted uppercase font-bold">{label}</span>
            <span className="font-mono bg-notion-hover px-2 py-0.5 rounded">{value}</span>
        </div>
    );
}
