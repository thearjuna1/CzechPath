/** @type {import('tailwindcss').Config} */
export default {
  darkMode: 'class',
  content: ['./index.html', './src/**/*.{ts,tsx}'],
  theme: {
    extend: {
      colors: {
        cobalt: '#2563EB',
        crimson: '#E11D48',
        amber: '#F59E0B',
        emerald: '#10B981',
        cream: '#FFFBF5',
        slateink: '#0F172A',
      },
      fontFamily: {
        sans: ['Inter', 'ui-sans-serif', 'system-ui', 'sans-serif'],
      },
      boxShadow: {
        card: '0 18px 45px -24px rgba(15, 23, 42, 0.24)',
      },
    },
  },
  plugins: [],
}
