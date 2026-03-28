import React, { useEffect, useState } from 'react';
import { Shield, Trash2, Globe, AlertTriangle, Zap, Target } from 'lucide-react';
import api from '../api';
import Card from './Card';

export default function Security() {
    const [ips, setIps] = useState([]);
    const [threats, setThreats] = useState([]);

    const fetchIps = async () => {
        try {
            const res = await api.get('/monitor/blacklist/ips');
            setIps(res.data);
        } catch (err) { console.error(err); }
    };

    const fetchThreats = async () => {
        try {
            const res = await api.get('/monitor/threats');
            setThreats(res.data);
        } catch (err) { console.error(err); }
    }

    useEffect(() => {
        fetchIps();
        fetchThreats();
        const interval = setInterval(() => { fetchThreats(); fetchIps(); }, 3000);
        return () => clearInterval(interval);
    }, []);

    const handleBlockIp = async () => {
        const ip = prompt("Enter IP to BLOCK:");
        const reason = prompt("Enter Reason:");
        if (ip) {
            try {
                await api.post('/monitor/block/ip', { ip, reason: reason || "Manual" });
                fetchIps();
            } catch (e) { alert("Error: " + e.message); }
        }
    };

    const handleUnblockIp = async (ip) => {
        if (!confirm(`Unblock IP ${ip}?`)) return;
        try {
            await api.post('/monitor/unblock/ip', { ip });
            fetchIps();
        } catch (e) { alert("Error: " + e.message); }
    }

    return (
        <div className="p-8 max-w-7xl mx-auto space-y-6">
            <header className="flex justify-between items-center mb-8">
                <div>
                    <h1 className="text-3xl font-bold mb-1 flex items-center gap-2">
                        <Shield className="w-8 h-8 text-notion-blue" />
                        Security Center
                    </h1>
                    <p className="text-notion-muted text-sm">Active Defense & Threat Mitigation System</p>
                </div>
                <div className="flex gap-2">
                    <button className="px-4 py-2 bg-notion-card border border-red-500/30 text-red-400 rounded-md text-sm font-medium flex items-center gap-2 animate-pulse">
                        <Target className="w-4 h-4" />
                        Honeypots Active
                    </button>
                    <button onClick={handleBlockIp} className="px-4 py-2 bg-notion-blue text-white rounded-md text-sm font-medium hover:brightness-110 transition-all shadow-sm flex items-center gap-2">
                        <Shield className="w-4 h-4" />
                        Block IP
                    </button>
                </div>
            </header>

            <div className="grid grid-cols-1 lg:grid-cols-2 gap-6">
                {/* Live Threat Log */}
                <section className="space-y-4">
                    <h2 className="text-lg font-semibold flex items-center gap-2">
                        <Zap className="w-5 h-5 text-yellow-500" />
                        Live Attack Log
                    </h2>
                    <Card className="h-[500px] overflow-auto p-0 relative">
                        <table className="w-full text-left text-sm">
                            <thead className="bg-notion-hover text-notion-muted text-xs uppercase sticky top-0">
                                <tr>
                                    <th className="p-3">Time</th>
                                    <th className="p-3">Event</th>
                                    <th className="p-3">Source</th>
                                    <th className="p-3">Details</th>
                                </tr>
                            </thead>
                            <tbody className="divide-y divide-notion-border">
                                {threats.map(t => (
                                    <tr key={t.id} className="hover:bg-notion-hover/50 transition-colors">
                                        <td className="p-3 text-notion-muted whitespace-nowrap">{new Date(t.timestamp).toLocaleTimeString()}</td>
                                        <td className="p-3">
                                            <span className={`inline-flex px-2 py-0.5 rounded text-xs font-bold ${t.severity === 'CRITICAL' ? 'bg-red-500/20 text-red-500' :
                                                    t.severity === 'WARNING' ? 'bg-orange-500/20 text-orange-400' :
                                                        'bg-blue-500/20 text-blue-400'
                                                }`}>
                                                {t.eventType}
                                            </span>
                                        </td>
                                        <td className="p-3 font-mono text-notion-text">{t.sourceIp}</td>
                                        <td className="p-3 text-notion-muted truncate max-w-[200px]" title={t.details}>{t.details}</td>
                                    </tr>
                                ))}
                                {threats.length === 0 && (
                                    <tr><td colSpan="4" className="p-12 text-center text-notion-muted">No active threats detected.</td></tr>
                                )}
                            </tbody>
                        </table>
                    </Card>
                </section>

                {/* IP Blacklist */}
                <section className="space-y-4">
                    <h2 className="text-lg font-semibold flex items-center gap-2">
                        <Globe className="w-5 h-5 text-notion-muted" />
                        Global IP Blacklist
                    </h2>
                    <Card className="h-[500px] overflow-auto p-0">
                        <table className="w-full text-left">
                            <thead className="bg-notion-hover text-xs uppercase text-notion-muted sticky top-0">
                                <tr>
                                    <th className="p-3">IP Address</th>
                                    <th className="p-3">Reason</th>
                                    <th className="p-3 text-right">Action</th>
                                </tr>
                            </thead>
                            <tbody className="divide-y divide-notion-border text-sm">
                                {ips.map(entry => (
                                    <tr key={entry.id} className="hover:bg-notion-hover/50">
                                        <td className="p-3 font-mono text-notion-red">{entry.ipAddress}</td>
                                        <td className="p-3 text-notion-muted">{entry.reason}</td>
                                        <td className="p-3 text-right">
                                            <button onClick={() => handleUnblockIp(entry.ipAddress)} className="text-notion-muted hover:text-red-500 p-1 hover:bg-notion-hover rounded">
                                                <Trash2 className="w-4 h-4" />
                                            </button>
                                        </td>
                                    </tr>
                                ))}
                            </tbody>
                        </table>
                    </Card>
                </section>
            </div>
        </div>
    );
}
