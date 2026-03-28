import React, { useState } from 'react';
import Sidebar from './components/Sidebar';
import Dashboard from './components/Dashboard';
import Servers from './components/Servers';
import Security from './components/Security';
import AuditLogs from './components/AuditLogs';
import GeoMap from './components/GeoMap';
import TransparencyLogs from './components/TransparencyLogs';
import Analytics from './components/Analytics';
import NonceMonitor from './components/NonceMonitor';

function App() {
  const [activeTab, setActiveTab] = useState('dashboard');

  return (
    <div className="flex h-screen bg-notion-bg text-notion-text overflow-hidden">
      <Sidebar activeTab={activeTab} setActiveTab={setActiveTab} />

      <main className="flex-1 overflow-auto">
        {activeTab === 'dashboard' && <Dashboard />}
        {activeTab === 'servers' && <Servers />}
        {activeTab === 'security' && <Security />}
        {activeTab === 'nonces' && <NonceMonitor />}
        {activeTab === 'analytics' && <Analytics />}
        {activeTab === 'logs' && <AuditLogs />}
        {activeTab === 'transparency' && <TransparencyLogs />}
        {activeTab === 'map' && <GeoMap />}
      </main>
    </div>
  );
}

export default App;
