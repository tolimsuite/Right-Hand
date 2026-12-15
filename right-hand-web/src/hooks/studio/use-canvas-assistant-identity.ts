'use client'

import { useCallback, useEffect, useState } from 'react'
import { useCanvasGatewayIdentity } from './use-canvas-gateway-identity'
import { canvasAssistantTransport } from '@/utils/canvas/canvas-assistant-transport'
import { assistantErrorMessage } from '@/utils/assistant/assistant-request-coordinator'

import { readAssistantActorIdentity } from '@/utils/assistant/assistant-actor-identity'

export function useCanvasAssistantIdentity() {
  const { identity, connected } = useCanvasGatewayIdentity()
  const [revision, setRevision] = useState(0)
  const retry = useCallback(() => setRevision(value => value + 1), [])
  const [profile, setProfile] = useState<{ identity: string; actorId: string; error?: string } | null>(null)
  useEffect(() => {
    let active = true
    if (!connected) return
    void readAssistantActorIdentity(canvasAssistantTransport, identity, revision > 0).then((actorId) => {
      if (!active || identity !== canvasAssistantTransport.identityKey()) return
      setProfile({ identity, actorId })
    }).catch((error) => { if (active && identity === canvasAssistantTransport.identityKey()) setProfile({ identity, actorId: '', error: assistantErrorMessage(error) }) })
    return () => { active = false }
  }, [identity, revision, connected])
  return { identity, connected, retry, actorId: connected && profile?.identity === identity ? profile.actorId : '', error: !connected ? '当前工作区未连接助手服务' : profile?.identity === identity ? profile.error : undefined }
}
