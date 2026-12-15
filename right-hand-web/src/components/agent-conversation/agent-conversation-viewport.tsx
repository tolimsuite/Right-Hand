import { theme as antdTheme } from 'antd';
import type { ReactNode } from 'react';

export interface AgentConversationViewportProps {
  label: string;
  children: ReactNode;
}

export function AgentConversationViewport({
  label,
  children,
}: AgentConversationViewportProps) {
  const { token } = antdTheme.useToken();

  return (
    <div
      role="log"
      aria-label={label}
      aria-live="polite"
      aria-relevant="additions text"
      tabIndex={0}
      style={{
        flex: 1,
        minHeight: 0,
        overflowY: 'auto',
        padding: token.padding,
        scrollbarGutter: 'stable',
      }}
    >
      {children}
    </div>
  );
}
