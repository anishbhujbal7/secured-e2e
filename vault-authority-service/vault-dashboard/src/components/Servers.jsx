import React, { useEffect, useState } from 'react';
import { MoreHorizontal, ShieldBan, ShieldCheck, CheckCircle, XCircle, ChevronDown, ChevronUp, Clock, Lock, Shield } from 'lucide-react';
import api from '../api';
import Card from './Card';

export default function Servers() {
    const [servers, setServers] = useState([]);
    const [loading, setLoading] = useState(true);
    const [expandedServer, setExpandedServer] = useState(null);
    const [serverDetails, setServerDetails] = useState({});

    const fetchServers = async () => {
        try {
            const res = await api.get('/monitor/servers');
            setServers(res.data);
        } catch (err) {
            console.error(err);
        } finally {
            setLoading(false);
        }
    };

    const fetchDetail = async (hash) => {
        if (serverDetails[hash]) return;
        try {
            const res = await api.get(`/monitor/servers/detail?domainHash=${encodeURIComponent(hash)}`);
            setServerDetails(prev => ({ ...prev, [hash]: res.data }));
        } catch (err) {
            console.error(err);
        }
    };

    useEffect(() => {
        fetchServers();
        const interval = setInterval(fetchServers, 10000);
        return () => clearInterval(interval);
    }, []);

    const toggleExpand = (hash) => {
        if (expandedServer === hash) {
            setExpandedServer(null);
        } else {
            setExpandedServer(hash);
            fetchDetail(hash);
        }
    };

    return (
        <div className="p-8 max-w-7xl mx-auto space-y-6">
            <header className="mb-8 flex justify-between items-end">
                <div>
                    <h1 className="text-3xl font-bold mb-1">Server Registry</h1>
                    <p className="text-notion-muted text-sm">Inventory of all servers vouched for by this Vault.</p>
                </div>
                <div className="flex gap-2">
                    <button onClick={async () => {
                        const domain = prompt("Enter domain to BLOCK:");
                        if (domain) {
                            try {
                                await api.post('/monitor/block/server', { domain, reason: "Manual Block" });
                                alert("Blocked.");
                                fetchServers();
                            } catch (e) { alert("Error: " + e.message); }
                        }
                    }} className="px-3 py-1.5 border border-red-500/30 text-red-500 rounded text-xs font-bold hover:bg-red-500/5 transition-colors">
                        BLOCK DOMAIN
                    </button>
                </div>
            </header>

            <Card className="overflow-hidden p-0 relative">
                <table className="w-full text-left text-sm">
                    <thead className="bg-notion-hover text-notion-muted text-xs uppercase sticky top-0">
                        <tr>
                            <th className="p-4 w-10"></th>
                            <th className="p-4">Domain Fingerprint</th>
                            <th className="p-4">Status</th>
                            <th className="p-4">Registered</th>
                            <th className="p-4">Expires</th>
                        </tr>
                    </thead>
                    <tbody className="divide-y divide-notion-border">
                        {servers.map(server => {
                            const isExpanded = expandedServer === server.domainHash;
                            const details = serverDetails[server.domainHash];

                            return (
                                <React.Fragment key={server.id}>
                                    <tr className="hover:bg-notion-hover/50 transition-colors cursor-pointer" onClick={() => toggleExpand(server.domainHash)}>
                                        <td className="p-4">
                                            {isExpanded ? <ChevronUp className="w-4 h-4 text-notion-muted" /> : <ChevronDown className="w-4 h-4 text-notion-muted" />}
                                        </td>
                                        <td className="p-4 font-mono text-xs text-notion-blue">{server.domainHash}</td>
                                        <td className="p-4">
                                            <span className={`inline-flex items-center gap-1 px-2 py-0.5 rounded text-[10px] font-bold ${server.status === 'ACTIVE' ? 'bg-green-500/10 text-green-500 border border-green-500/20' : 'bg-red-500/10 text-red-500 border border-red-500/20'}`}>
                                                {server.status}
                                            </span>
                                        </td>
                                        <td className="p-4 text-notion-muted">{new Date(server.createdAt).toLocaleDateString()}</td>
                                        <td className="p-4 text-notion-muted">{new Date(server.expiresAt).toLocaleDateString()}</td>
                                    </tr>
                                    {isExpanded && (
                                        <tr className="bg-notion-hover/30">
                                            <td colSpan="5" className="p-6">
                                                {!details ? <div className="text-xs text-notion-muted animate-pulse">Decrypting server metadata...</div> : (
                                                    <div className="grid grid-cols-1 md:grid-cols-2 gap-8 animate-in fade-in slide-in-from-top-2 duration-300">
                                                        <div className="space-y-6">
                                                            <div className="space-y-3">
                                                                <h4 className="text-[10px] uppercase font-bold text-notion-muted flex items-center gap-2">
                                                                    <Shield className="w-3 h-3 text-notion-blue" /> Policy Metadata
                                                                </h4>
                                                                <div className="bg-notion-bg p-4 rounded border border-notion-border">
                                                                    <pre className="text-[10px] text-notion-text overflow-auto font-mono">
                                                                        {JSON.stringify(JSON.parse(details.policy || '{}'), null, 2)}
                                                                    </pre>
                                                                </div>
                                                            </div>
                                                            <div className="space-y-2">
                                                                <h4 className="text-[10px] uppercase font-bold text-notion-muted">Public Key ID</h4>
                                                                <code className="text-[10px] block p-2 bg-notion-bg border border-notion-border rounded break-all">
                                                                    {details.publicKeyFingerprint}
                                                                </code>
                                                            </div>
                                                        </div>
                                                        <div className="space-y-3">
                                                            <h4 className="text-[10px] uppercase font-bold text-notion-muted flex items-center gap-2">
                                                                <Clock className="w-3 h-3 text-orange-400" /> Lifecycle Timeline
                                                            </h4>
                                                            <div className="relative pl-4 space-y-6 before:absolute before:left-[19px] before:top-2 before:bottom-2 before:w-px before:bg-notion-border">
                                                                {details.timeline?.map((event, idx) => (
                                                                    <div key={idx} className="relative flex items-start gap-4">
                                                                        <div className={`absolute left-[-1px] w-1.5 h-1.5 rounded-full mt-1.5 ${idx === 0 ? 'bg-green-500 ring-4 ring-green-500/10' : 'bg-notion-muted'}`}></div>
                                                                        <div>
                                                                            <p className="text-xs font-bold leading-none mb-1">{event.type.replace(/_/g, ' ')}</p>
                                                                            <div className="flex items-center gap-2 text-[10px] text-notion-muted">
                                                                                <span>{new Date(event.timestamp).toLocaleString()}</span>
                                                                                {event.logId && <span className="px-1.5 py-0.5 bg-notion-bg border border-notion-border rounded text-[8px]">LOG #{event.logId}</span>}
                                                                            </div>
                                                                        </div>
                                                                    </div>
                                                                ))}
                                                            </div>
                                                        </div>
                                                    </div>
                                                )}
                                            </td>
                                        </tr>
                                    )}
                                </React.Fragment>
                            );
                        })}
                    </tbody>
                </table>
            </Card>
        </div>
    );
}

function ActionCard({ title, icon: Icon, color, action }) {
    return (
        <button onClick={action} className="flex items-center gap-3 p-4 bg-notion-card border border-notion-border rounded-md hover:bg-notion-hover transition-all w-64 text-left">
            <div className={`p-2 rounded-md bg-notion-bg ${color}`}>
                <Icon className="w-5 h-5" />
            </div>
            <span className="font-medium text-sm">{title}</span>
        </button>
    )
}
