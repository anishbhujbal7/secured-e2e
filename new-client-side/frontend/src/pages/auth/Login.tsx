import { useState } from 'react';
import { useNavigate } from 'react-router-dom';
import { AuthLayout } from '../../layouts/AuthLayout';
import { Button } from '../../components/ui/Button';
import { Input } from '../../components/ui/Input';
import { useAuthStore } from '../../store/useAuthStore';
import { User, Globe, Lock, ShieldCheck, Zap } from 'lucide-react';
import api from '../../services/api';

export const LoginPage = () => {
    const [step, setStep] = useState(1);
    const [formData, setFormData] = useState({ username: '', domain: 'localhost', password: '' });
    const [isLoading, setIsLoading] = useState(false);
    const [error, setError] = useState('');
    const login = useAuthStore(state => state.login);
    const navigate = useNavigate();

    const handleNext = async (e: React.FormEvent) => {
        e.preventDefault();
        setError('');

        if (!formData.username || !formData.password || !formData.domain) {
            setError('Please fill in all fields');
            return;
        }

        setIsLoading(true);

        try {
            // Call backend login API
            const response: any = await api.post('/auth/login', {
                username: formData.username,
                password: formData.password,
                domain: formData.domain
            });

            if (response.status === 'SUCCESS' && response.user) {
                // Store user data with identity ID from backend
                login(
                    response.user.username,
                    response.user.domain,
                    response.user.identityId,
                    response.user.role,
                    'normal'
                );
                setStep(2);
            } else {
                setError(response.message || 'Login failed');
            }
        } catch (err: any) {
            console.error('Login error:', err);
            setError(err.message || 'Login failed. Please check your credentials.');
        } finally {
            setIsLoading(false);
        }
    };

    const handleLogin = async (mode: 'normal' | 'secure') => {
        setIsLoading(true);
        setError('');
        try {
            const authStore = useAuthStore.getState();
            if (!authStore.user) throw new Error('Session details missing');

            // Trigger the actual connection and attestation handshake
            await api.post('/connection/connect', {
                domain: authStore.user.domain,
                clientId: authStore.user.identityId,
                username: authStore.user.username,
                mode: mode
            });

            authStore.loginMode = mode;
            navigate('/');
        } catch (err: any) {
            console.error('Connection failed:', err);
            setError('Failed to establish secure connection. ' + (err.message || ''));
        } finally {
            setIsLoading(false);
        }
    };

    if (step === 2) {
        return (
            <AuthLayout title="Security Mode" subtitle="Choose your connection posture">
                <div className="space-y-4">
                    <button
                        onClick={() => handleLogin('secure')}
                        className="w-full text-left p-4 rounded-xl border border-primary/30 bg-primary/5 hover:bg-primary/10 transition-all group relative overflow-hidden"
                    >
                        <div className="flex items-center gap-4">
                            <div className="p-2 rounded-lg bg-primary/20 text-primary">
                                <ShieldCheck size={24} />
                            </div>
                            <div>
                                <h3 className="font-semibold text-text-primary">Vault-Verified Secure</h3>
                                <p className="text-xs text-text-secondary">dnsPreference=true, Advanced Ciphers</p>
                            </div>
                            <Zap className="absolute right-4 top-1/2 -translate-y-1/2 text-primary/20 group-hover:text-primary/40 transition-colors" size={32} />
                        </div>
                    </button>

                    <button
                        onClick={() => handleLogin('normal')}
                        className="w-full text-left p-4 rounded-xl border border-active bg-active/20 hover:bg-active/40 transition-all"
                    >
                        <div className="flex items-center gap-4">
                            <div className="p-2 rounded-lg bg-text-muted/20 text-text-muted">
                                <Lock size={24} />
                            </div>
                            <div>
                                <h3 className="font-semibold text-text-primary">Normal Persistence</h3>
                                <p className="text-xs text-text-secondary">Standard protocol, Local cache</p>
                            </div>
                        </div>
                    </button>

                    <Button
                        variant="ghost"
                        fullWidth
                        onClick={() => setStep(1)}
                        disabled={isLoading}
                    >
                        Go Back
                    </Button>
                </div>
            </AuthLayout>
        );
    }

    return (
        <AuthLayout title="Identity Login" subtitle="Enter your VBSC credentials">
            <form onSubmit={handleNext} className="space-y-4">
                {error && (
                    <div className="p-3 rounded-lg bg-red-500/10 border border-red-500/30 text-red-500 text-sm">
                        {error}
                    </div>
                )}
                <Input
                    label="Username"
                    placeholder="e.g. alice"
                    value={formData.username}
                    onChange={e => setFormData({ ...formData, username: e.target.value })}
                    icon={<User size={18} />}
                    required
                />
                <Input
                    label="Trust Domain"
                    placeholder="e.g. localhost"
                    value={formData.domain}
                    onChange={e => setFormData({ ...formData, domain: e.target.value })}
                    icon={<Globe size={18} />}
                    required
                />
                <Input
                    label="Credentials (Password)"
                    type="password"
                    placeholder="••••••••"
                    value={formData.password}
                    onChange={e => setFormData({ ...formData, password: e.target.value })}
                    icon={<Lock size={18} />}
                    required
                />
                <Button type="submit" fullWidth isLoading={isLoading} className="mt-2">
                    Continue to Verification
                </Button>

                <div className="text-center">
                    <button
                        type="button"
                        onClick={() => navigate('/signup')}
                        className="text-xs text-text-muted hover:text-primary transition-colors font-medium"
                    >
                        New identity? Request Registration
                    </button>
                </div>
            </form>
        </AuthLayout>
    );
};
