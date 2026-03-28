/** @type {import('tailwindcss').Config} */
export default {
    content: [
        "./index.html",
        "./src/**/*.{js,ts,jsx,tsx}",
    ],
    theme: {
        extend: {
            colors: {
                background: '#0f172a', // Deep slate
                sidebar: '#1e293b',    // Slate 800
                active: '#334155',     // Slate 700
                primary: '#6366f1',    // Indigo 500
                accent: '#8b5cf6',     // Violet 500
                danger: '#ef4444',     // Red 500
                success: '#22c55e',    // Green 500
                warning: '#f59e0b',    // Amber 500
                text: {
                    primary: '#f8fafc',
                    secondary: '#94a3b8',
                    muted: '#64748b'
                }
            },
            backgroundImage: {
                'gradient-radial': 'radial-gradient(var(--tw-gradient-stops))',
                'glass': 'rgba(255, 255, 255, 0.05)',
            }
        },
    },
    plugins: [],
}
