import {
  ConfigProvider,
  Flex,
  Typography,
  theme as antdTheme,
} from 'antd';
import type { ReactNode } from 'react';

export interface AgentConversationPanelProps {
  title: string;
  subtitle?: string;
  status?: ReactNode;
  actions?: ReactNode;
  children: ReactNode;
  footer?: ReactNode;
}

function ConversationPanel({
  title,
  subtitle,
  status,
  actions,
  children,
  footer,
}: AgentConversationPanelProps) {
  const { token } = antdTheme.useToken();

  return (
    <section
      aria-label={title}
      style={{
        display: 'flex',
        flexDirection: 'column',
        height: '100%',
        minHeight: 420,
        overflow: 'hidden',
        color: token.colorText,
        background: token.colorBgContainer,
        border: `1px solid ${token.colorBorderSecondary}`,
        borderRadius: token.borderRadiusLG,
      }}
    >
      <header
        style={{
          display: 'flex',
          alignItems: 'flex-start',
          justifyContent: 'space-between',
          gap: token.marginSM,
          padding: token.padding,
          borderBottom: `1px solid ${token.colorBorderSecondary}`,
          background: token.colorBgElevated,
        }}
      >
        <Flex vertical gap={token.marginXXS}>
          <Typography.Title level={4} style={{ margin: 0 }}>
            {title}
          </Typography.Title>
          {subtitle ? (
            <Typography.Text type="secondary">{subtitle}</Typography.Text>
          ) : null}
        </Flex>
        {actions ? <div>{actions}</div> : null}
      </header>

      {status ? (
        <div
          aria-live="polite"
          style={{
            padding: `${token.paddingSM}px ${token.padding}px`,
            borderBottom: `1px solid ${token.colorBorderSecondary}`,
          }}
        >
          {status}
        </div>
      ) : null}

      <div
        style={{
          display: 'flex',
          flex: 1,
          minHeight: 0,
          flexDirection: 'column',
        }}
      >
        {children}
      </div>

      {footer ? (
        <footer
          style={{
            padding: token.padding,
            borderTop: `1px solid ${token.colorBorderSecondary}`,
            background: token.colorBgElevated,
          }}
        >
          {footer}
        </footer>
      ) : null}
    </section>
  );
}

export function AgentConversationPanel({
  title,
  subtitle,
  status,
  actions,
  children,
  footer,
}: AgentConversationPanelProps) {
  return (
    <ConfigProvider theme={{ algorithm: antdTheme.darkAlgorithm }}>
      <ConversationPanel
        title={title}
        subtitle={subtitle}
        status={status}
        actions={actions}
        footer={footer}
      >
        {children}
      </ConversationPanel>
    </ConfigProvider>
  );
}
