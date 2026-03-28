import { BrowserRouter, Routes, Route, Navigate } from 'react-router-dom';
import { LoginPage } from './pages/auth/Login';
import { SignupPage } from './pages/auth/Signup';
import { useAuthStore } from './store/useAuthStore';
import { useUIStore } from './store/useUIStore';
import { useMessengerStore } from './store/useMessengerStore';
import { AdminRoute } from './components/auth/RBAC';
import { DashboardLayout } from './layouts/DashboardLayout';
import { GroupPanel, InvoicePanel } from './pages/Placeholders';
import { ClientList } from './components/chat/ClientList';
import { ChatWorkspace } from './components/chat/ChatWorkspace';
import { Shield } from 'lucide-react';

// Dashboard Orchestrator
const Dashboard = () => {
  const activeView = useUIStore(state => state.activeView);
  const activeChat = useMessengerStore(state => state.activeChat);
  const user = useAuthStore(state => state.user);

  return (
    <DashboardLayout>
      {/* Section 2: Discovery Panel (Visible only in chats view) */}
      {activeView === 'chats' && <ClientList />}

      {/* Section 3: Main Workspace */}
      <div className="flex-1 flex overflow-hidden">
        {activeView === 'chats' && (
          activeChat ? (
            <ChatWorkspace />
          ) : (
            <div className="flex-1 flex flex-col items-center justify-center text-center animate-in fade-in duration-500 bg-background/40">
              <div className="h-20 w-20 rounded-3xl bg-primary/10 flex items-center justify-center text-primary mb-6 ring-1 ring-primary/20">
                <Shield size={40} />
              </div>
              <h2 className="text-2xl font-bold mb-2 tracking-tight">Secure Messenger</h2>
              <p className="text-text-secondary text-sm max-w-xs mx-auto mb-8">
                Select a verified client from the left panel to establish a vault-backed session.
              </p>
              <div className="px-3 py-1.5 rounded-full bg-active/30 border border-white/5 inline-flex items-center gap-2">
                <div className="h-1.5 w-1.5 rounded-full bg-success animate-pulse" />
                <span className="text-[10px] text-text-muted font-bold uppercase tracking-widest">{user?.username}@{user?.domain}</span>
              </div>
            </div>
          )
        )}
        {activeView === 'groups' && <GroupPanel />}
        {activeView === 'invoice' && <InvoicePanel />}
      </div>
    </DashboardLayout>
  );
};

const ProtectedRoute = ({ children }: { children: React.ReactNode }) => {
  const isAuthenticated = useAuthStore(state => state.isAuthenticated);
  return isAuthenticated ? <>{children}</> : <Navigate to="/login" />;
};

import { useWebSocket } from './hooks/useWebSocket';

import { AdminDashboard } from './pages/AdminDashboard';

function App() {
  useWebSocket();

  return (
    <BrowserRouter>
      <Routes>
        <Route path="/login" element={<LoginPage />} />
        <Route path="/signup" element={<SignupPage />} />
        <Route
          path="/"
          element={
            <ProtectedRoute>
              <Dashboard />
            </ProtectedRoute>
          }
        />
        <Route
          path="/admin"
          element={
            <AdminRoute>
              <AdminDashboard />
            </AdminRoute>
          }
        />
        <Route path="*" element={<Navigate to="/" />} />
      </Routes>
    </BrowserRouter>
  );
}

export default App;
