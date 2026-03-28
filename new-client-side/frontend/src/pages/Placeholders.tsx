export const GroupPanel = () => (
    <div className="flex-1 flex flex-col items-center justify-center space-y-4 p-8 animate-in fade-in zoom-in duration-300">
        <div className="p-4 rounded-full bg-white/5 border border-white/10">
            <p className="text-4xl">👥</p>
        </div>
        <h2 className="text-2xl font-bold">Secure Groups</h2>
        <p className="text-text-secondary text-center max-w-sm">
            Group partitioning is coming soon. The protocol for multi-party attestation is currently being finalized.
        </p>
    </div>
);

export const InvoicePanel = () => (
    <div className="flex-1 flex flex-col items-center justify-center space-y-4 p-8 animate-in fade-in zoom-in duration-300">
        <div className="p-4 rounded-full bg-white/5 border border-white/10">
            <p className="text-4xl">📄</p>
        </div>
        <h2 className="text-2xl font-bold">Encrypted Invoicing</h2>
        <p className="text-text-secondary text-center max-w-sm">
            Verified trust anchors for financial settlements will be available in the next security patch.
        </p>
    </div>
);
