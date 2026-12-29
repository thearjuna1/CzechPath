import colors from 'tailwindcss/colors'

/** @type {import('tailwindcss').Config} */
export default {
  darkMode: 'class',
  content: ['./index.html', './src/**/*.{ts,tsx}'],
  theme: {
    extend: {
      // Design tokens. `cobalt` is the single accent, `slateink` the night sky, `cream` the light ground.
      colors: {
        cobalt: '#5B54E8',
        violetglow: '#8B5CF6',
        aqua: '#22D3EE',
        crimson: '#E11D48',
        amber: '#F59E0B',
        emerald: '#10B981',
        cream: '#F4F5FC',
        slateink: '#0B1026',
        // Dark surfaces stay blue-black instead of neutral grey.
        slate: { ...colors.slate, 800: '#171E42', 900: '#0F1533' },
      },
      fontFamily: {
        sans: ['"Inter Variable"', 'ui-sans-serif', 'system-ui', 'sans-serif'],
        display: ['"Bricolage Grotesque Variable"', '"Inter Variable"', 'ui-sans-serif', 'system-ui', 'sans-serif'],
      },
      boxShadow: {
        card: '0 24px 60px -36px rgba(9, 12, 40, 0.45)',
        glow: '0 10px 36px -12px rgba(110, 100, 255, 0.65)',
      },
    },
  },
  plugins: [],
}
