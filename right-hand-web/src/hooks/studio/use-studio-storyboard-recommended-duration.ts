'use client'

import { useEffect } from 'react'
import { useStudioUiStore } from '@/stores/studio-ui'
import type { StudioCanvasNode } from '@/types/studio'
import { readRecommendedDurationSeconds } from '@/utils/resolve-video-duration-option'
import { fetchUserStoryboardDetailOnce } from '@/utils/storyboard-detail-once'

export function useStudioStoryboardRecommendedDuration(node: StudioCanvasNode): number | null {
  const storyboardId = Number(node.data.flowBinding?.serverId ?? node.data.storyboardId)
  const prompt = node.data.prompt

  useEffect(() => {
    if (!Number.isSafeInteger(storyboardId) || storyboardId <= 0) return
    let active = true
    const refresh = () => {
      void fetchUserStoryboardDetailOnce(storyboardId, { force: true }).then((row) => {
        if (!active) return
        const store = useStudioUiStore.getState()
        const current = store.nodes.find((item) => item.id === node.id)
        if (!current) return
        const recommendedDurationSeconds = readRecommendedDurationSeconds(row)
        if (
          current.data.recommendedDurationSeconds === recommendedDurationSeconds
          && current.data.recommendedDurationSource === row.recommendedDurationSource
          && current.data.recommendedDurationDescription === row.recommendedDurationDescription
        ) return
        store.updateNodeData(node.id, {
          recommendedDurationSeconds,
          recommendedDurationSource: row.recommendedDurationSource,
          recommendedDurationDescription: row.recommendedDurationDescription
        })
      })
      .catch(() => {
      })
    }
    refresh()
    return () => {
      active = false
    }
  }, [node.id, prompt, storyboardId])

  return node.data.recommendedDurationSeconds ?? null
}
