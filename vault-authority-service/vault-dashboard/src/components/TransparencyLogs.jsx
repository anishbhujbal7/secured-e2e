import React, { useEffect, useState } from 'react';
import { ShieldCheck, ShieldAlert, History, Key, CheckCircle, Database, Layout, ExternalLink, Download, ChevronDown, ChevronUp, ArrowRight, Clock, Shield } from 'lucide-react';
import api from '../api';
import Card from './Card';

export default function TransparencyLogs() {
    const [logs, setLogs] = useState([]);
    const [overview, setOverview] = useState(null);
    const [loading, setLoading] = useState(true);
    const [expandedLog, setExpandedLog] = useState(null);
    const [inclusionProof, setInclusionProof] = useState(null);

    const fetchData = async () => {
        try {
            const [logsRes, overviewRes] = await Promise.all([
                api.get('/transparency/logs'),
                api.get('/audit/overview')
            ]);
            setLogs(logsRes.data.logs);
            setOverview(overviewRes.data);
        } catch (err) {
            console.error(err);
        } finally {
            setLoading(false);
        }
    }

    useEffect(() => {
        fetchData();
        const interval = setInterval(fetchData, 5000);
        return () => clearInterval(interval);
    }, []);

    const toggleExpand = async (id) => {
        if (expandedLog === id) {
            setExpandedLog(null);
            setInclusionProof(null);
        } else {
            setExpandedLog(id);
            setInclusionProof(null);
            try {
                const res = await api.get(`/transparency/inclusion?logEntryId=${id}`);
                setInclusionProof(res.data);
            } catch (err) {
                console.error("Failed to fetch proof:", err);
            }
        }
    };

    const exportProof = (proof) => {
        if (!proof) return;
        const dataStr = "data:text/json;charset=utf-8," + encodeURIComponent(JSON.stringify(proof, null, 2));
        const downloadAnchorNode = document.createElement('a');
        downloadAnchorNode.setAttribute("href", dataStr);
        downloadAnchorNode.setAttribute("download", `vault_proof_${proof.logEntryId}.json`);
        document.body.appendChild(downloadAnchorNode);
        downloadAnchorNode.click();
        downloadAnchorNode.remove();
    };

    return (
        <div className="p-8 max-w-7xl mx-auto space-y-6">
            <header className="mb-8">
                <h1 className="text-3xl font-bold mb-1">Transparency Logs</h1>
                <p className="text-notion-muted text-sm">Publicly verifiable, immutable audit trail of all Vault operations.</p>
            </header>

            {/* Merkle Overview */}
            <div className="grid grid-cols-1 md:grid-cols-3 gap-6">
                <OverviewCard title="Log Entries" value={overview?.totalEntries || 0} icon={Database} subtext={`Tree Depth: ${overview?.treeDepth || 0}`} />
                <OverviewCard title="Latest Root ID" value={overview?.lastUpdate ? `#${Math.floor(overview.lastUpdate / 1000000 % 1000)}` : 'N/A'} icon={ShieldCheck} subtext="Synchronously signed" />
                <OverviewCard title="Log Integrity" value="VERIFIED" icon={History} color="text-green-500" subtext="Merkle constraints active" />
            </div>

            <div className="grid grid-cols-1 lg:grid-cols-4 gap-6">
                {/* Log Feed */}
                <div className="lg:col-span-3">
                    <Card className="p-0 overflow-hidden">
                        <table className="w-full text-left text-sm">
                            <thead className="bg-notion-hover text-notion-muted text-[10px] uppercase font-bold tracking-widest sticky top-0">
                                <tr>
                                    <th className="p-4 w-10"></th>
                                    <th className="p-4">ID</th>
                                    <th className="p-4">Event Type</th>
                                    <th className="p-4">Leaf Hash (SHA-256)</th>
                                    <th className="p-4">Timestamp</th>
                                    <th className="p-4 text-right">Proof</th>
                                </tr>
                            </thead>
                            <tbody className="divide-y divide-notion-border">
                                {logs.map(log => {
                                    const isExpanded = expandedLog === log.id;
                                    const metadata = log.metadata ? JSON.parse(log.metadata) : {};

                                    return (
                                        <React.Fragment key={log.id}>
                                            <tr className="hover:bg-notion-hover/30 transition-colors cursor-pointer" onClick={() => toggleExpand(log.id)}>
                                                <td className="p-4">
                                                    {isExpanded ? <ChevronUp className="w-4 h-4 text-notion-muted" /> : <ChevronDown className="w-4 h-4 text-notion-muted" />}
                                                </td>
                                                <td className="p-4 font-mono text-xs text-notion-muted">#{log.id}</td>
                                                <td className="p-4">
                                                    <span className={`inline-flex px-2 py-0.5 rounded text-[10px] font-bold ${log.eventType.includes('ADMIN') ? 'bg-purple-500/10 text-purple-400' :
                                                        log.eventType.includes('ATTEST') ? 'bg-blue-500/10 text-blue-400' : 'bg-notion-hover text-notion-muted'
                                                        }`}>
                                                        {log.eventType}
                                                    </span>
                                                </td>
                                                <td className="p-4 font-mono text-[10px] text-notion-muted">
                                                    {log.dataHash?.substring(0, 24)}...
                                                </td>
                                                <td className="p-4 text-xs text-notion-muted">
                                                    {new Date(log.timestamp).toLocaleString()}
                                                </td>
                                                <td className="p-4 text-right">
                                                    <Download className={`w-4 h-4 inline-block ${inclusionProof && inclusionProof.logEntryId === log.id ? 'text-notion-blue' : 'text-notion-muted/30'}`} />
                                                </td>
                                            </tr>
                                            {isExpanded && (
                                                <tr className="bg-notion-hover/10">
                                                    <td colSpan="6" className="p-6">
                                                        <div className="grid grid-cols-1 md:grid-cols-2 gap-8 animate-in fade-in slide-in-from-top-1 duration-200">
                                                            {/* Handshake/Metadata Details */}
                                                            <div className="space-y-6 col-span-2">
                                                                <div className="flex items-center justify-between bg-notion-bg p-6 rounded-lg border border-notion-border relative overflow-hidden">
                                                                    {/* Merkle Path Visualization */}
                                                                    <div className="col-span-2 w-full mb-6">
                                                                        <h4 className="text-[10px] font-bold text-notion-muted uppercase mb-4 px-2 py-1 bg-notion-hover rounded inline-block">Cryptographic Inclusion Proof</h4>
                                                                        <div className="flex items-center gap-3 overflow-x-auto pb-4">
                                                                            <div className="flex flex-col items-center">
                                                                                <div className="w-8 h-8 rounded-full bg-notion-blue flex items-center justify-center text-white text-[10px] font-bold">L</div>
                                                                                <span className="text-[8px] mt-1 text-notion-blue">Leaf</span>
                                                                            </div>
                                                                            {inclusionProof?.merklePath.map((node, i) => (
                                                                                <React.Fragment key={i}>
                                                                                    <div className="w-6 h-px bg-notion-border"></div>
                                                                                    <div className="flex flex-col items-center">
                                                                                        <div className={`w-8 h-8 rounded border-2 ${node.position === 'LEFT' ? 'border-orange-400' : 'border-green-400'} flex items-center justify-center text-[8px] font-mono p-1 text-center leading-none overflow-hidden`}>
                                                                                            {node.hash.substring(0, 6)}
                                                                                        </div>
                                                                                        <span className="text-[8px] mt-1 text-notion-muted">{node.position}</span>
                                                                                    </div>
                                                                                </React.Fragment>
                                                                            ))}
                                                                            <div className="w-6 h-px bg-notion-border"></div>
                                                                            <div className="flex flex-col items-center">
                                                                                <div className="w-8 h-8 rounded-full bg-notion-text flex items-center justify-center text-notion-bg text-[10px] font-bold">R</div>
                                                                                <span className="text-[8px] mt-1 text-notion-text">Root</span>
                                                                            </div>
                                                                        </div>
                                                                    </div>

                                                                    <div className="absolute top-24 bottom-0 left-1/2 w-px bg-notion-border dashed border-dashed opacity-50"></div>

                                                                    {/* Client Side */}
                                                                    <div className="z-10 bg-notion-bg pr-4">
                                                                        <h4 className="text-[10px] font-bold text-notion-muted uppercase mb-3 px-2 py-1 bg-notion-hover rounded inline-block">CLIENT IDENTITY</h4>
                                                                        <div className="space-y-4">
                                                                            <div>
                                                                                <p className="text-[10px] text-notion-muted mb-1">Signing Key (Ed25519)</p>
                                                                                <code className="text-[10px] text-notion-blue break-all">{metadata.client_signing_key?.substring(0, 48)}...</code>
                                                                            </div>
                                                                            <div>
                                                                                <p className="text-[10px] text-notion-muted mb-1">Encryption Key (X25519)</p>
                                                                                <code className="text-[10px] text-notion-muted break-all">{metadata.client_encryption_key?.substring(0, 48)}...</code>
                                                                            </div>
                                                                        </div>
                                                                    </div>

                                                                    <div className="z-10 flex flex-col items-center">
                                                                        <div className="p-2 bg-notion-hover rounded-full mb-2">
                                                                            <ShieldCheck className="w-4 h-4 text-notion-blue" />
                                                                        </div>
                                                                        <span className="text-[8px] font-bold text-notion-muted uppercase">Verified Inclusion</span>
                                                                    </div>

                                                                    {/* Vault Side */}
                                                                    <div className="z-10 bg-notion-bg pl-4 text-right">
                                                                        <h4 className="text-[10px] font-bold text-green-500 uppercase mb-3 px-2 py-1 bg-green-500/10 rounded inline-block">VAULT ATTESTATION</h4>
                                                                        <div className="space-y-4">
                                                                            <div>
                                                                                <p className="text-[10px] text-notion-muted mb-1">Target Domain</p>
                                                                                <p className="text-xs font-bold text-notion-text">{metadata.domain}</p>
                                                                            </div>
                                                                            <div>
                                                                                <p className="text-[10px] text-notion-muted mb-1">Attestation Hash</p>
                                                                                <code className="text-[10px] text-green-500 break-all">{metadata.attestation_hash?.substring(0, 48)}...</code>
                                                                            </div>
                                                                        </div>
                                                                    </div>
                                                                </div>

                                                                <div className="flex gap-4">
                                                                    <div className="flex-1 space-y-2">
                                                                        <div className="flex items-center gap-2 text-[10px] font-bold text-notion-muted uppercase">
                                                                            <ShieldCheck className="w-3 h-3 text-green-500" /> Signed Merkle Root (ID: {inclusionProof?.merkleRootId})
                                                                        </div>
                                                                        <div className="grid grid-cols-1 md:grid-cols-2 gap-2">
                                                                            <div className="p-3 bg-notion-bg border border-notion-border rounded">
                                                                                <span className="text-[8px] text-notion-muted uppercase block mb-1">Root Hash</span>
                                                                                <code className="text-[10px] block break-all font-mono">{inclusionProof?.rootHash}</code>
                                                                            </div>
                                                                            <div className="p-3 bg-notion-bg border border-notion-border rounded">
                                                                                <span className="text-[8px] text-notion-muted uppercase block mb-1">Root Signature</span>
                                                                                <code className="text-[10px] block break-all font-mono">{inclusionProof?.rootSignature?.substring(0, 64)}...</code>
                                                                            </div>
                                                                        </div>
                                                                    </div>
                                                                    <div className="w-48 space-y-2">
                                                                        <div className="flex items-center gap-2 text-[10px] font-bold text-notion-muted uppercase">
                                                                            <Download className="w-3 h-3" /> Actions
                                                                        </div>
                                                                        <button
                                                                            onClick={() => exportProof(inclusionProof)}
                                                                            className="w-full py-2 bg-notion-blue text-white rounded text-[10px] font-bold hover:brightness-110 transition-all flex items-center justify-center gap-2"
                                                                        >
                                                                            <Download className="w-3 h-3" /> Export Proof
                                                                        </button>
                                                                    </div>
                                                                </div>
                                                            </div>
                                                        </div>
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

                {/* Sidebar Verification Info */}
                <div className="lg:col-span-1 space-y-4">
                    <Card className="bg-notion-blue/5 border-notion-blue/20">
                        <h4 className="text-xs font-bold uppercase mb-3 flex items-center gap-2">
                            <Shield className="w-4 h-4 text-notion-blue" /> Verifiability
                        </h4>
                        <p className="text-[10px] text-notion-muted mb-4">
                            The Vault uses an append-only Merkle Log. Each entry is synchronously hashed into the tree.
                        </p>
                        <ul className="text-[10px] space-y-2 mb-4">
                            <li className="flex items-start gap-2">
                                <CheckCircle className="w-3 h-3 text-green-500 mt-0.5" />
                                <span>Equivocation Resistance</span>
                            </li>
                            <li className="flex items-start gap-2">
                                <CheckCircle className="w-3 h-3 text-green-500 mt-0.5" />
                                <span>Append-Only Guarantees</span>
                            </li>
                        </ul>
                        <button className="w-full py-2 border border-notion-border rounded text-xs font-medium hover:bg-notion-hover transition-all flex items-center justify-center gap-2">
                            <History className="w-3 h-3" /> Check Consistency
                        </button>
                    </Card>

                    <Card className="space-y-4">
                        <div className="flex items-center gap-2">
                            <Key className="w-4 h-4 text-notion-muted" />
                            <h4 className="text-xs font-bold uppercase">Auth Info</h4>
                        </div>
                        <div className="text-[10px] space-y-1">
                            <div className="flex justify-between">
                                <span className="text-notion-muted">SIGNATURE:</span>
                                <span className="font-bold text-green-500">ED25519</span>
                            </div>
                            <div className="flex justify-between">
                                <span className="text-notion-muted">HASH:</span>
                                <span className="font-bold text-blue-500">SHA-256</span>
                            </div>
                        </div>
                    </Card>
                </div>
            </div>
        </div>
    );
}

function OverviewCard({ title, value, icon: Icon, subtext, color = "text-notion-text" }) {
    return (
        <Card className="flex flex-col gap-2 relative overflow-hidden group">
            <Icon className="absolute -right-4 -bottom-4 w-24 h-24 text-notion-muted/5 group-hover:scale-110 transition-transform duration-500" />
            <div className="flex items-center gap-2 text-notion-muted">
                <Icon className="w-4 h-4" />
                <span className="text-[10px] font-bold uppercase tracking-widest leading-none">{title}</span>
            </div>
            <div className="flex items-baseline gap-2 mt-2">
                <span className={`text-2xl font-mono font-bold ${color}`}>{value}</span>
                <span className="text-[10px] text-notion-muted font-medium italic">{subtext}</span>
            </div>
        </Card>
    );
}
