/** @type {import('tailwindcss').Config} */
export default {
    content: [
        "./index.html",
        "./src/**/*.{js,ts,jsx,tsx}",
    ],
    theme: {
        extend: {
            colors: {
                notion: {
                    bg: "#191919",
                    sidebar: "#202020",
                    card: "#252525",
                    border: "#2F3437",
                    hover: "#2C3134",
                    text: "#D4D4D4",
                    muted: "#9B9A97",
                    blue: "#2383E2",
                    red: "#DF5452",
                    green: "#4DAB9A",
                    yellow: "#D9730D",
                }
            },
            fontFamily: {
                sans: ['Inter', 'ui-sans-serif', 'system-ui', '-apple-system', 'BlinkMacSystemFont', 'Segoe UI', 'Roboto', 'Helvetica Neue', 'Arial', 'sans-serif'],
            },
        },
    },
    plugins: [],
}
