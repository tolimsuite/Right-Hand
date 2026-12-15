"use client";

import { mainAssistantTransport } from '@/utils/business/assistant';

export function usePrevizAssistantIdentity() {
  const identity = mainAssistantTransport.identityKey();
  return {
    identity,
    connected: false,
    retry: () => {},
    actorId: "",
    error: "当前本地工作区未连接 3D预演 助手服务"
  };
}
