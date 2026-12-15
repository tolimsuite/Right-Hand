import type { Metadata, Viewport } from 'next'
import { AntdRegistry } from '@ant-design/nextjs-registry'
import { AntdThemeProvider } from '@/components/app/antd-theme-provider'
import { StudioNotificationProvider } from '@/hooks/studio/use-studio-notifications'
import { AppBootstrap } from '@/components/app/app-bootstrap'
import { AppShellOverlay } from '@/components/app/app-shell-overlay'
import { ViewportScaleEffect } from '@/components/app/viewport-scale-effect'
import OnboardingProvider from '@/components/onboarding/onboarding-provider'
import { STUDIO_FREE_THEME_BOOTSTRAP_SCRIPT } from '@/utils/studio/studio-free-theme'
import { V10_THEME_BOOTSTRAP_SCRIPT } from '@/utils/v10-surface'
import { CreditConsumeHost } from '@/components/common/recharge/credit-consume-host'

import './globals.css'
import 'antd/dist/reset.css'
import '@/assets/css/root-font-size.css'
import '@/assets/css/brand-tokens.css'
import '@/assets/css/main.css'
import '@/assets/css/home-theme.css'
import '@/assets/css/home-legacy-page.css'
import '@/assets/css/home-new-page.css'
import '@/assets/css/home-new-sidebar.css'
import '@/assets/css/home-new-compact-viewport.css'
import '@/assets/css/create-flow-compact-viewport.css'
import '@/assets/css/compact-viewport-btn-radius.css'
import '@/assets/css/create-steps-ant-overrides.css'
import '@/assets/css/app-confirm-modal.css'
import '@/assets/css/viewport-compact-scale-overrides.css'
import '@/assets/css/viewport-large-scale-overrides.css'
import '@/assets/css/viewport-wide-range.css'
import '@/assets/css/storyboard-step-shared.css'
import '@/assets/css/scp-step-shared.css'
import '@/assets/css/shimmer-image.css'
import '@/assets/css/video-play-btn.css'
import '@/assets/css/asset-card-cancel-hint.css'
import '@/assets/css/empty-image-icon.css'
import '@/assets/css/portal-root.css'
import '@/assets/font/font.css'
import '@/assets/css/v10-ui.css'

const baiduSiteVerification = process.env.NEXT_PUBLIC_BAIDU_SITE_VERIFICATION?.trim()

export const metadata: Metadata = {
  title: {
    default: 'Right-Hand',
    template: '%s - Right-Hand'
  },
  description: 'Right-Hand AI 视觉创作画布',
  keywords: ['AI 画布', 'AI 创作', 'Agent', '视觉生成'],
  robots: { index: true, follow: true },
  openGraph: {
    title: 'Right-Hand',
    description: 'Right-Hand AI 视觉创作画布',
    type: 'website',
    locale: 'zh_CN'
  },
  twitter: {
    card: 'summary',
    title: 'Right-Hand',
    description: 'Right-Hand AI 视觉创作画布'
  },
  icons: {
    icon: [
      { url: '/favicon.svg', type: 'image/svg+xml' },
      { url: '/favicon.ico', sizes: 'any' }
    ],
    apple: [{ url: '/apple-touch-icon.png', sizes: '180x180' }]
  },
  ...(baiduSiteVerification
    ? {
        verification: {
          other: {
            'baidu-site-verification': baiduSiteVerification
          }
        }
      }
    : {})
}

export const viewport: Viewport = {
  width: 'device-width',
  initialScale: 1
}

export default function RootLayout({ children }: { children: React.ReactNode }) {
  return (
    <html lang="zh-CN" suppressHydrationWarning>
      <head>
        <script dangerouslySetInnerHTML={{ __html: STUDIO_FREE_THEME_BOOTSTRAP_SCRIPT }} />
        <script dangerouslySetInnerHTML={{ __html: V10_THEME_BOOTSTRAP_SCRIPT }} />
      </head>
      <body>
        <AntdRegistry>
          <AntdThemeProvider>
            <AppBootstrap />
            <ViewportScaleEffect />
            undefined
            <OnboardingProvider />
            <StudioNotificationProvider>
              {children}
            </StudioNotificationProvider>
            <CreditConsumeHost />
            undefined
            <AppShellOverlay />
          </AntdThemeProvider>
        </AntdRegistry>
        <div id="app-portal-root" />
      </body>
    </html>
  )
}
