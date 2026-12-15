import { ConfigProvider, App as AntdApp, theme } from 'antd';
import type { ReactNode } from 'react';
import '@xyflow/react/dist/style.css';
import 'antd/dist/reset.css';
import './assets/font/font.css';
import './assets/css/root-font-size.css';
import './assets/css/brand-tokens.css';
import './assets/css/main.css';
import './assets/css/home-theme.css';
import './assets/css/home-legacy-page.css';
import './assets/css/home-new-page.css';
import './assets/css/home-new-sidebar.css';
import './assets/css/home-new-compact-viewport.css';
import './assets/css/create-flow-compact-viewport.css';
import './assets/css/compact-viewport-btn-radius.css';
import './assets/css/create-steps-ant-overrides.css';
import './assets/css/app-confirm-modal.css';
import './assets/css/viewport-compact-scale-overrides.css';
import './assets/css/viewport-large-scale-overrides.css';
import './assets/css/viewport-wide-range.css';
import './assets/css/storyboard-step-shared.css';
import './assets/css/scp-step-shared.css';
import './assets/css/shimmer-image.css';
import './assets/css/video-play-btn.css';
import './assets/css/asset-card-cancel-hint.css';
import './assets/css/empty-image-icon.css';
import './assets/css/portal-root.css';
import './assets/css/v10-ui.css';
import './components/studio/studio-base.css';
import './components/studio/studio-panels.css';
import './components/studio/studio-canvas.css';
import './components/studio/director/director-stage.css';
import './components/previz/previz.css';
import './components/previz/previz-workspace.css';
import { StudioNotificationProvider } from './hooks/studio/use-studio-notifications';

export function rootContainer(container: ReactNode) {
  return (
    <ConfigProvider
      theme={{
        algorithm: theme.darkAlgorithm,
        token: {
          borderRadius: 12,
          fontFamily:
            'Inter, "SF Pro Display", "PingFang SC", "Microsoft YaHei", sans-serif',
        },
      }}
    >
        <AntdApp>
          <StudioNotificationProvider>{container}</StudioNotificationProvider>
        </AntdApp>
    </ConfigProvider>
  );
}
