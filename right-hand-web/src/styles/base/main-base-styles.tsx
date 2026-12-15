import { createGlobalStyle } from '@/styles/antd-style'
import { registerGlobalStyle } from '@/styles/global-style-registry'

const OwnStyles = createGlobalStyle`
:root {
  --primary-50: var(--ui-raised, #f0f4f8);
  --primary-100: var(--ui-raised, #e2e8f0);
  --primary-200: var(--ui-raised, #cbd5e1);
  --primary-300: var(--ui-raised, #94a3b8);
  --primary-400: var(--ui-raised, #64748b);
  --primary-500: var(--ui-raised, #475569);
  --primary-600: var(--ui-hover, #334155);
  --primary-700: var(--ui-raised, #1e293b);
  --primary-800: var(--ui-surface, #0f172a);
  --primary-900: var(--ui-bg, #060a12);
  --accent-50: var(--ui-soft, rgba(74, 231, 253, 0.06));
  --accent-100: var(--ui-soft, rgba(74, 231, 253, 0.1));
  --accent-200: var(--ui-soft, rgba(74, 231, 253, 0.16));
  --accent-300: var(--ui-raised, rgba(74, 231, 253, 0.28));
  --accent-400: var(--ui-raised, rgba(74, 231, 253, 0.42));
  --accent-500: var(--ui-raised, #4ae7fd);
  --accent-600: var(--ui-raised, #00abd8);
  --accent-700: var(--ui-raised, #007ea8);
  --accent-800: var(--ui-hover, #005f7a);
  --accent-900: var(--ui-hover, #004052);
  --gray-50: var(--ui-raised, #f8fafc);
  --gray-100: var(--ui-raised, #f1f5f9);
  --gray-200: var(--ui-raised, #e2e8f0);
  --gray-300: var(--ui-raised, #cbd5e1);
  --gray-400: var(--ui-raised, #94a3b8);
  --gray-500: var(--ui-raised, #64748b);
  --gray-600: var(--ui-raised, #475569);
  --gray-700: var(--ui-hover, #334155);
  --gray-800: var(--ui-raised, #1e293b);
  --gray-900: var(--ui-surface, #0f172a);
  --dark-bg: var(--ui-bg, #060a12);
  --dark-surface: var(--ui-surface, rgba(18, 22, 30, 0.92));
  --dark-border: var(--ui-hair, rgba(74, 231, 253, 0.28));
  --dark-text: var(--ui-text, #e6edf3);
  --dark-text-muted: var(--ui-muted, #8e97a5);
  --gradient-primary: var(--ui-primary, linear-gradient(270deg, #0e59fa 0%, #00abd8 100%));
  --home-grad-btn: var(--ui-primary, linear-gradient(90deg, #0e59fa 0%, #00abd8 100%));
  --gradient-accent: var(--ui-primary, linear-gradient(270deg, #2563eb 0%, #4ae7fd 100%));
  --gradient-warm: var(--ui-primary, linear-gradient(270deg, #0e59fa 0%, #00abd8 100%));
  --gradient-dark: var(--ui-surface, linear-gradient(165deg, #001731 0%, #0d0d0f 42%, #121212 100%));
  --gradient-glass: var(--ui-surface, linear-gradient(135deg, rgba(255, 255, 255, 0.1) 0%, rgba(255, 255, 255, 0.05) 100%));
  --gradient-warm-glow: var(--ui-surface, linear-gradient(135deg, rgba(14, 89, 250, 0.2) 0%, rgba(0, 171, 216, 0.12) 100%));
  --shadow-sm: 0 1px 3px 0 var(--ui-soft, rgba(0, 0, 0, 0.08));
  --shadow-md: 0 4px 12px -2px var(--ui-soft, rgba(0, 0, 0, 0.1)), 0 2px 6px -1px var(--ui-soft, rgba(0, 0, 0, 0.06));
  --shadow-lg: 0 10px 24px -4px var(--ui-soft, rgba(0, 0, 0, 0.12)), 0 6px 12px -3px var(--ui-soft, rgba(0, 0, 0, 0.08));
  --shadow-xl: 0 20px 40px -8px var(--ui-soft, rgba(0, 0, 0, 0.15)), 0 10px 20px -5px var(--ui-soft, rgba(0, 0, 0, 0.1));
  --shadow-2xl: 0 25px 50px -12px var(--ui-bg, rgba(0, 0, 0, 0.25));
  --shadow-glow: 0 0 40px var(--ui-soft, rgba(14, 89, 250, 0.22));
  --shadow-warm: 0 8px 32px var(--ui-soft, rgba(0, 171, 216, 0.18));
  --spacing-xs: 0.25rem;
  --spacing-sm: 0.5rem;
  --spacing-md: 1rem;
  --spacing-lg: 1.5rem;
  --spacing-xl: 2rem;
  --spacing-2xl: 3rem;
  --spacing-3xl: 4rem;
  --radius-m: 8px;
  --radius-sm: 0.5rem;
  --radius-md: 0.75rem;
  --radius-lg: 1rem;
  --radius-xl: 1.5rem;
  --radius-2xl: 2rem;
  --radius-full: 9999px;
  --transition-fast: 150ms cubic-bezier(0.4, 0, 0.2, 1);
  --transition-base: 200ms cubic-bezier(0.4, 0, 0.2, 1);
  --transition-slow: 300ms cubic-bezier(0.4, 0, 0.2, 1);
  --transition-bounce: 400ms cubic-bezier(0.68, -0.55, 0.265, 1.55);
  --border-hand-drawn: 2px solid;
  --border-hand-drawn-color: var(--gray-300);
}
* {
  margin: 0;
  padding: 0;
  box-sizing: border-box;
}
html {
  scroll-behavior: smooth;
}
.ant-modal-confirm-title{
  color:var(--ui-text, #FFFFFF)  !important;
}
.ant-modal-confirm-content{
  color:var(--ui-text, #FFFFFF)  !important;
}
body {
  font-family: -apple-system, BlinkMacSystemFont, 'Segoe UI', 'Inter', 'SF Pro Display', Roboto, 'Helvetica Neue', Arial,
    sans-serif;
  background: var(--ui-bg, #060a12);
  color: var(--ui-text, #e6edf3);
  line-height: 1.7;
  -webkit-font-smoothing: antialiased;
  -moz-osx-font-smoothing: grayscale;
  letter-spacing: -0.01em;
}
[v-cloak] {
  display: none !important;
}
html.layout-home-shell,
html.layout-home-shell body,
html.home-page-shell,
html.home-page-shell body {
  background: var(--ui-bg, #060a12);
  color: var(--ui-text, #e6edf3);
}
.container-spacious {
  max-width: 1400px;
  margin: 0 auto;
  padding: var(--spacing-xl) var(--spacing-md);
}
.page-enter-active,
.page-leave-active {
  transition: all var(--transition-slow);
}
.page-enter-from {
  opacity: 0;
  transform: translateY(20px) scale(0.98);
}
.page-leave-to {
  opacity: 0;
  transform: translateY(-20px) scale(0.98);
}
.glass-card {
  background: var(--ui-raised, rgba(255, 255, 255, 0.9));
  backdrop-filter: blur(20px);
  -webkit-backdrop-filter: blur(20px);
  border: 1px solid var(--gray-200);
  box-shadow: var(--shadow-lg);
  border-radius: var(--radius-xl);
  transition: all var(--transition-base);
}
.glass-card:hover {
  box-shadow: var(--shadow-xl);
  border-color: var(--accent-300);
}
.glass-card-dark {
  background: var(--ui-bg, rgba(13, 17, 23, 0.85));
  backdrop-filter: blur(20px);
  -webkit-backdrop-filter: blur(20px);
  border: 1px solid var(--dark-border);
  box-shadow: var(--shadow-xl);
  border-radius: var(--radius-xl);
  transition: all var(--transition-base);
}
.glass-card-dark:hover {
  border-color: var(--accent-500);
  box-shadow: var(--shadow-warm);
}
.btn-gradient {
  background: var(--gradient-primary);
  border: none;
  color: white;
  padding: 0.875rem 2.5rem;
  border-radius: var(--radius-lg);
  font-weight: 600;
  cursor: pointer;
  transition: all var(--transition-base);
  box-shadow: var(--shadow-md);
  letter-spacing: 0.02em;
}
.btn-gradient:hover {
  transform: translateY(-2px);
  box-shadow: var(--shadow-lg);
  background: var(--gradient-accent);
}
.btn-gradient:active {
  transform: translateY(0);
}
.btn-accent {
  background: var(--gradient-accent);
  box-shadow: var(--shadow-warm);
}
`

registerGlobalStyle('styles/base/main-base-styles', OwnStyles)
