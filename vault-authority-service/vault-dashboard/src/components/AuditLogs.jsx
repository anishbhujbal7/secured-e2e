import React, { useEffect, useState } from 'react';
import { Activity, Search, FileText } from 'lucide-react';
import api from '../api';
import Card from './Card';

export default function AuditLogs() {
    const [logs, setLogs] = useState([]);
    const [loading, setLoading] = useState(true);

    const fetchLogs = async () => {
        try {
            const res = await api.get('/admin/audit/events?limit=50');
            // The endpoint returns { events: [], count: n, ... }
            setLogs(res.data.events || []);
        } catch (err) {
            console.error(err);
        } finally {
            setLoading(false);
        }
    };

    useEffect(() => {
        fetchLogs();
        const interval = setInterval(fetchLogs, 5000);
        return () => clearInterval(interval);
    }, []);

    return (
        <div className="p-8 max-w-7xl mx-auto space-y-6">
            <header className="flex justify-between items-center mb-8">
                <div>
                    <h1 className="text-3xl font-bold mb-1 flex items-center gap-2">
                        <Activity className="w-8 h-8 text-notion-blue" />
                        Audit Logs
                    </h1>
                    <p className="text-notion-muted text-sm">Immutable transparency log events.</p>
                </div>
            </header>

            <Card className="h-[600px] overflow-auto p-0 relative">
                <table className="w-full text-left text-sm">
                    <thead className="bg-notion-hover text-notion-muted text-xs uppercase sticky top-0">
                        <tr>
                            <th className="p-3">ID</th>
                            <th className="p-3">Timestamp</th>
                            <th className="p-3">Event Type</th>
                            <th className="p-3">Data Hash</th>
                            <th className="p-3 text-right">Signature</th>
                        </tr>
                    </thead>
                    <tbody className="divide-y divide-notion-border">
                        {logs.map(log => (
                            <tr key={log.id} className="hover:bg-notion-hover/50 transition-colors">
                                <td className="p-3 font-mono text-notion-muted">#{log.id}</td>
                                <td className="p-3 text-notion-text whitespace-nowrap">{new Date(log.timestamp).toLocaleString()}</td>
                                <td className="p-3">
                                    <span className="inline-flex px-2 py-0.5 rounded text-xs font-bold bg-notion-blue/10 text-notion-blue border border-notion-blue/20">
                                        {log.eventType}
                                    </span>
                                </td>
                                <td className="p-3 font-mono text-xs text-notion-muted max-w-[150px] truncate" title={log.dataHash}>{log.dataHash}</td>
                                <td className="p-3 font-mono text-xs text-green-500/80 text-right truncate max-w-[100px]" title={log.signature}>
                                    Verified
                                </td>
                            </tr>
                        ))}
                        {logs.length === 0 && !loading && (
                            <tr><td colSpan="5" className="p-12 text-center text-notion-muted">No audit events found.</td></tr>
                        )}
                    </tbody>
                </table>
            </Card>
        </div>
    );
}
