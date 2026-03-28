import React, { useEffect, useState } from 'react';
import { AreaChart, Area, XAxis, YAxis, Tooltip, ResponsiveContainer, PieChart, Pie, Cell, BarChart, Bar } from 'recharts';
import { Activity, ShieldAlert, Zap, Lock, Info, CheckCircle } from 'lucide-react';
import api from '../api';
import Card from './Card';

export default function Analytics() {
    const [data, setData] = useState(null);
    const [loading, setLoading] = useState(true);

    const fetchAnalytics = async () => {
        try {
            const res = await api.get('/admin/analytics/summary');
            setData(res.data);
        } catch (err) {
            console.error(err);
        } finally {
            setLoading(false);
        }
    };

    useEffect(() => {
        fetchAnalytics();
        const interval = setInterval(fetchAnalytics, 10000);
        return () => clearInterval(interval);
    }, []);

    if (loading && !data) return <div className="p-8 text-notion-muted">Aggregating analytics...</div>;

    const COLORS = ['#2383E2', '#DF5452', '#D9730D', '#4DAB9A'];

    const mismatchData = Object.entries(data.policyMismatches || {}).map(([name, value]) => ({ name, value }));
    const cryptoData = Object.entries(data.cryptoFailures || {}).map(([name, value]) => ({ name, value }));

    return (
        <div className="p-8 max-w-7xl mx-auto space-y-8">
            <header className="mb-8">
                <h1 className="text-3xl font-bold mb-1">Policy Analytics</h1>
                <p className="text-notion-muted text-sm">Deep insights into protocol usage and cryptographic health.</p>
            </header>

            {/* Main Trend */}
            <Card className="h-[400px]">
                <h3 className="text-xs font-bold uppercase text-notion-muted tracking-widest mb-6 flex items-center gap-2">
                    <Activity className="w-4 h-4 text-blue-400" /> Request Volume (Last 24h)
                </h3>
                <ResponsiveContainer width="100%" height="85%">
                    <AreaChart data={data.volumeTrends}>
                        <defs>
                            <linearGradient id="colorSuccess" x1="0" y1="0" x2="0" y2="1">
                                <stop offset="5%" stopColor="#2383E2" stopOpacity={0.1} />
                                <stop offset="95%" stopColor="#2383E2" stopOpacity={0} />
                            </linearGradient>
                        </defs>
                        <XAxis
                            dataKey="time"
                            type="number"
                            domain={['dataMin', 'dataMax']}
                            tickFormatter={t => new Date(t).getHours() + ':00'}
                            stroke="#9B9A97" fontSize={10} tickLine={false} axisLine={false}
                        />
                        <YAxis stroke="#9B9A97" fontSize={10} tickLine={false} axisLine={false} />
                        <Tooltip
                            contentStyle={{ backgroundColor: '#191919', border: '1px solid #2F3437', borderRadius: '8px' }}
                            labelFormatter={t => new Date(t).toLocaleString()}
                        />
                        <Area type="monotone" dataKey="success" stroke="#2383E2" fillOpacity={1} fill="url(#colorSuccess)" strokeWidth={2} />
                        <Area type="monotone" dataKey="failure" stroke="#DF5452" fill="transparent" strokeWidth={2} strokeDasharray="4 4" />
                    </AreaChart>
                </ResponsiveContainer>
            </Card>

            <div className="grid grid-cols-1 lg:grid-cols-2 gap-8">
                {/* Policy Violations */}
                <Card>
                    <h3 className="text-xs font-bold uppercase text-notion-muted tracking-widest mb-8 flex items-center gap-2">
                        <ShieldAlert className="w-4 h-4 text-orange-400" /> Policy & Replay Violations
                    </h3>
                    <div className="h-64 flex items-center justify-center">
                        {mismatchData.length > 0 ? (
                            <ResponsiveContainer width="100%" height="100%">
                                <PieChart>
                                    <Pie data={mismatchData} innerRadius={60} outerRadius={80} paddingAngle={5} dataKey="value">
                                        {mismatchData.map((entry, index) => (
                                            <Cell key={`cell-${index}`} fill={COLORS[index % COLORS.length]} />
                                        ))}
                                    </Pie>
                                    <Tooltip />
                                </PieChart>
                            </ResponsiveContainer>
                        ) : (
                            <div className="text-center space-y-2">
                                <CheckCircle className="w-12 h-12 text-green-500/20 mx-auto" />
                                <p className="text-xs text-notion-muted">No policy violations detected.</p>
                            </div>
                        )}
                    </div>
                </Card>

                {/* Crypto Failures */}
                <Card>
                    <h3 className="text-xs font-bold uppercase text-notion-muted tracking-widest mb-8 flex items-center gap-2">
                        <Lock className="w-4 h-4 text-red-500" /> Cryptographic Failures
                    </h3>
                    <div className="h-64">
                        {cryptoData.length > 0 ? (
                            <ResponsiveContainer width="100%" height="100%">
                                <BarChart data={cryptoData} layout="vertical">
                                    <XAxis type="number" hide />
                                    <YAxis dataKey="name" type="category" stroke="#9B9A97" fontSize={10} width={120} />
                                    <Tooltip contentStyle={{ backgroundColor: '#191919', border: 'none' }} />
                                    <Bar dataKey="value" fill="#DF5452" radius={[0, 4, 4, 0]} />
                                </BarChart>
                            </ResponsiveContainer>
                        ) : (
                            <div className="flex h-full items-center justify-center italic text-xs text-notion-muted">
                                Trust index established. No signature failures.
                            </div>
                        )}
                    </div>
                </Card>
            </div>

            <Card className="bg-notion-hover/20 border-dashed">
                <div className="flex items-start gap-4">
                    <Info className="w-5 h-5 text-notion-blue mt-1" />
                    <div className="space-y-1">
                        <h4 className="text-sm font-bold">Privacy Guarantee</h4>
                        <p className="text-xs text-notion-muted leading-relaxed">
                            These metrics are aggregated and anonymized. The Vault does not store per-client identifiers or plaintext public keys for analytics purposes, adhering to the Zero-Knowledge Visibility principle.
                        </p>
                    </div>
                </div>
            </Card>
        </div>
    );
}
