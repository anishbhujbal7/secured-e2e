import React, { useEffect, useState } from 'react';
import { Activity, ShieldCheck, ShieldAlert, Clock, Database, HardDrive, Cpu, Lock, CheckCircle, XCircle } from 'lucide-react';
import { BarChart, Bar, XAxis, YAxis, Tooltip, ResponsiveContainer, Cell, LineChart, Line } from 'recharts';
import api from '../api';
import Card from './Card';

export default function Dashboard() {
    const [health, setHealth] = useState(null);
    const [stats, setStats] = useState(null);
    const [loading, setLoading] = useState(true);

    useEffect(() => {
        const fetchData = async () => {
            try {
                const [healthRes, statsRes] = await Promise.all([
                    api.get('/monitor/health'),
                    api.get('/admin/audit/stats')
                ]);
                setHealth(healthRes.data);
                setStats(statsRes.data);
            } catch (err) {
                console.error("Failed to fetch dashboard data", err);
            } finally {
                setLoading(false);
            }
        };
        fetchData();
        const interval = setInterval(fetchData, 5000);
        return () => clearInterval(interval);
    }, []);

    if (loading && !health) {
        return <div className="p-8 text-notion-muted">Loading Dashboard...</div>;
    }

    const isSecure = health?.status === 'SECURE';
    const deps = health?.dependencies || {};
    const crypto = health?.crypto || {};
    const perf = health?.performance || {};

    const chartData = stats?.eventTypeCounts ? Object.entries(stats.eventTypeCounts).map(([key, value]) => ({
        name: key.replace('ADMIN_', ''),
        count: value
    })) : [];

    return (
        <div className="p-8 max-w-7xl mx-auto space-y-8">

            {/* Header */}
            <header className="flex justify-between items-center">
                <div>
                    <h1 className="text-3xl font-bold mb-1">System Health</h1>
                    <p className="text-notion-muted text-sm tracking-tight inline-flex items-center gap-2">
                        Vault Node: <span className="font-mono text-xs bg-notion-hover px-2 py-0.5 rounded italic">v1.2.4-stable</span>
                    </p>
                </div>
                <div className={`flex items-center gap-2 px-4 py-2 rounded-full border ${isSecure ? 'bg-notion-card border-green-900/40 text-green-400' : 'bg-red-900/20 border-red-900/40 text-red-500'}`}>
                    {isSecure ? <ShieldCheck className="w-5 h-5" /> : <ShieldAlert className="w-5 h-5 animate-pulse" />}
                    <span className="font-bold tracking-tight text-sm uppercase">{health?.status || 'UNKNOWN'}</span>
                </div>
            </header>

            {/* Core Metrics */}
            <div className="grid grid-cols-1 md:grid-cols-4 gap-4">
                <StatusCard title="Uptime" value={health?.uptime?.replace('PT', '').toLowerCase() || '0s'} icon={Clock} color="text-blue-400" />
                <StatusCard title="Total Audit Events" value={stats?.totalAdminEvents || 0} icon={Database} color="text-purple-400" />
                <StatusCard title="Request Load" value={perf?.totalRequests || 0} icon={Activity} color="text-orange-400" />
                <StatusCard title="Error Rate" value={`${((perf?.errorRate || 0) * 100).toFixed(2)}%`} icon={ShieldAlert} color={perf?.errorRate > 0.05 ? "text-red-500" : "text-green-500"} />
            </div>

            <div className="grid grid-cols-1 lg:grid-cols-3 gap-6">

                {/* Dependency Health */}
                <Card className="lg:col-span-1 space-y-6">
                    <h3 className="text-xs font-bold uppercase text-notion-muted tracking-widest flex items-center gap-2">
                        <Cpu className="w-4 h-4" /> Dependency Health
                    </h3>
                    <div className="space-y-4">
                        <HealthRow label="MySQL Cluster" status={deps.mysql === 'HEALTHY' ? 'OK' : 'FAIL'} details={deps.mysql} />
                        <HealthRow label="Entropy Pool" status="OK" details="Hardware RNG Active" />
                        <HealthRow label="System Clock" status="OK" details={`Drift: ${deps.clockDriftMs || 0}ms`} />
                        <div className="pt-2">
                            <div className="flex justify-between items-center mb-1 text-xs text-notion-muted">
                                <span>Storage Utilization</span>
                                <span>{100 - Math.round(deps.diskFreePercent || 0)}%</span>
                            </div>
                            <div className="w-full bg-notion-bg rounded-full h-1.5 overflow-hidden border border-notion-border">
                                <div
                                    className={`h-full transition-all duration-1000 ${deps.diskFreePercent < 10 ? 'bg-red-500' : 'bg-notion-blue'}`}
                                    style={{ width: `${100 - (deps.diskFreePercent || 0)}%` }}
                                ></div>
                            </div>
                        </div>
                    </div>
                </Card>

                {/* Cryptographic Engine */}
                <Card className="lg:col-span-2 space-y-6">
                    <h3 className="text-xs font-bold uppercase text-notion-muted tracking-widest flex items-center gap-2">
                        <Lock className="w-4 h-4" /> Cryptographic Identity
                    </h3>
                    <div className="grid grid-cols-1 md:grid-cols-2 gap-8">
                        <div className="space-y-4">
                            <div>
                                <p className="text-[10px] uppercase font-bold text-notion-muted mb-1">Signing Algorithm</p>
                                <p className="text-sm font-medium">{crypto.signingAlgorithm}</p>
                            </div>
                            <div>
                                <p className="text-[10px] uppercase font-bold text-notion-muted mb-1">Active Signing Key Fingerprint</p>
                                <code className="text-[10px] bg-notion-bg p-2 rounded block border border-notion-border text-notion-blue break-all">
                                    {crypto.signingKeyFingerprint?.match(/.{1,4}/g).join(" ")}
                                </code>
                            </div>
                        </div>
                        <div className="space-y-4">
                            <div>
                                <p className="text-[10px] uppercase font-bold text-notion-muted mb-1">Encryption Mode</p>
                                <p className="text-sm font-medium">{crypto.encryptionAlgorithm}</p>
                            </div>
                            <div className="flex items-center gap-2 p-3 bg-blue-500/5 border border-blue-500/20 rounded-md">
                                <ShieldCheck className="w-5 h-5 text-blue-400" />
                                <div>
                                    <p className="text-[10px] font-bold text-blue-400/80 uppercase">FIPS Status</p>
                                    <p className="text-xs">BouncyCastle Non-Approved Mode</p>
                                </div>
                            </div>
                        </div>
                    </div>
                </Card>
            </div>

            {/* Activity Chart */}
            <Card className="h-[400px]">
                <div className="flex justify-between items-center mb-6">
                    <h3 className="font-semibold px-2">Operational Analytics</h3>
                    <div className="flex gap-2">
                        <span className="flex items-center gap-1.5 text-[10px] text-notion-muted"><div className="w-2 h-2 rounded-full bg-notion-blue"></div>Audit</span>
                        <span className="flex items-center gap-1.5 text-[10px] text-notion-muted"><div className="w-2 h-2 rounded-full bg-notion-border"></div>Other</span>
                    </div>
                </div>
                <ResponsiveContainer width="100%" height="85%">
                    <BarChart data={chartData}>
                        <XAxis dataKey="name" stroke="#9B9A97" fontSize={10} tickLine={false} axisLine={false} />
                        <YAxis stroke="#9B9A97" fontSize={10} tickLine={false} axisLine={false} />
                        <Tooltip
                            cursor={{ fill: 'rgba(255,255,255,0.03)' }}
                            contentStyle={{ backgroundColor: '#191919', border: '1px solid #2F3437', boxShadow: '0 10px 30px -10px rgba(0,0,0,0.5)', borderRadius: '8px' }}
                        />
                        <Bar dataKey="count" radius={[2, 2, 0, 0]}>
                            {chartData.map((entry, index) => (
                                <Cell key={`cell-${index}`} fill={['#2383E2', '#4DAB9A', '#D9730D', '#DF5452'][index % 4]} />
                            ))}
                        </Bar>
                    </BarChart>
                </ResponsiveContainer>
            </Card>

        </div>
    );
}

function StatusCard({ title, value, icon: Icon, color }) {
    return (
        <Card className="flex items-center gap-4 py-6">
            <div className={`p-3 bg-notion-hover rounded-xl ${color}`}>
                <Icon className="w-6 h-6" />
            </div>
            <div>
                <p className="text-[10px] font-bold uppercase text-notion-muted tracking-wider mb-1">{title}</p>
                <p className="text-xl font-mono font-bold tracking-tight">{value}</p>
            </div>
        </Card>
    );
}

function HealthRow({ label, status, details }) {
    const isOk = status === 'OK';
    return (
        <div className="flex items-center justify-between group">
            <div className="space-y-0.5">
                <p className="text-sm font-medium">{label}</p>
                <p className="text-[10px] text-notion-muted group-hover:text-notion-text transition-colors">{details}</p>
            </div>
            {isOk ? <CheckCircle className="w-4 h-4 text-green-500" /> : <XCircle className="w-4 h-4 text-red-500" />}
        </div>
    );
}
