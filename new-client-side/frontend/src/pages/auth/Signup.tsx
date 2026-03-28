import { useState } from 'react';
import { useNavigate } from 'react-router-dom';
import { AuthLayout } from '../../layouts/AuthLayout';
import { Button } from '../../components/ui/Button';
import { Input } from '../../components/ui/Input';
import { User, Globe, Mail, Lock } from 'lucide-react';
import api from '../../services/api';

export const SignupPage = () => {
    const [isLoading, setIsLoading] = useState(false);
    const [error, setError] = useState('');
    const [formData, setFormData] = useState({ username: '', email: '', domain: 'localhost', password: '' });
    const navigate = useNavigate();

    const handleSignup = async (e: React.FormEvent) => {
        e.preventDefault();
        setError('');
        setIsLoading(true);

        try {
            const response: any = await api.post('/auth/register', {
                username: formData.username,
                password: formData.password,
                domain: formData.domain,
                email: formData.email
            });

            if (response.status === 'SUCCESS') {
                alert(`Registration successful! Your Identity ID is: ${response.user.identityId}\n\nPlease log in with your username and password.`);
                navigate('/login');
            } else {
                setError(response.message || 'Registration failed');
            }
        } catch (err: any) {
            console.error('Registration error:', err);
            setError(err.message || 'Registration failed. Please try again.');
        } finally {
            setIsLoading(false);
        }
    };

    return (
        <AuthLayout title="Mantle Identity" subtitle="Register a new zero-trust identity">
            <form onSubmit={handleSignup} className="space-y-6">
                {error && (
                    <div className="p-3 rounded-lg bg-red-500/10 border border-red-500/30 text-red-500 text-sm">
                        {error}
                    </div>
                )}
                <Input
                    label="Desired Username"
                    placeholder="e.g. bob"
                    value={formData.username}
                    onChange={e => setFormData({ ...formData, username: e.target.value })}
                    icon={<User size={18} />}
                    required
                />
                <Input
                    label="Email (Optional)"
                    type="email"
                    placeholder="bob@example.com"
                    value={formData.email}
                    onChange={e => setFormData({ ...formData, email: e.target.value })}
                    icon={<Mail size={18} />}
                />
                <Input
                    label="Domain"
                    value={formData.domain}
                    onChange={e => setFormData({ ...formData, domain: e.target.value })}
                    icon={<Globe size={18} />}
                    required
                />
                <Input
                    label="Privacy Credentials (Password)"
                    type="password"
                    placeholder="••••••••"
                    value={formData.password}
                    onChange={e => setFormData({ ...formData, password: e.target.value })}
                    icon={<Lock size={18} />}
                    required
                />
                <Button type="submit" fullWidth isLoading={isLoading}>
                    Request Attestation
                </Button>

                <div className="text-center">
                    <button
                        type="button"
                        onClick={() => navigate('/login')}
                        className="text-xs text-text-muted hover:text-primary transition-colors font-medium"
                    >
                        Already have an identity? Log In
                    </button>
                </div>
            </form>
        </AuthLayout>
    );
};
