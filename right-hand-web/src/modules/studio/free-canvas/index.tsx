import { useEffect } from 'react'
import { STUDIO_TEMPLATES } from '@/config/studio-meta'
import { StudioWorkspace } from '@/components/studio/studio-workspace'
import { useStudioUiStore } from '@/stores/studio-ui'

const scopeKey = 'local_free'
const seedKey = 'right_hand:local_canvas_seeded:v1'

export default function StudioPage() {
  const hydrated = useStudioUiStore((state) => state.hydrated)
  const loading = useStudioUiStore((state) => state.loading)
  const currentScopeKey = useStudioUiStore((state) => state.scopeKey)
  const nodeCount = useStudioUiStore((state) => state.nodes.length)

  useEffect(() => {
    if (!hydrated || loading || currentScopeKey !== scopeKey || nodeCount > 0) return
    if (window.localStorage.getItem(seedKey)) return
    useStudioUiStore.getState().applyTemplate(STUDIO_TEMPLATES[0])
    window.localStorage.setItem(seedKey, 'true')
  }, [currentScopeKey, hydrated, loading, nodeCount])

  return (
    <StudioWorkspace
      scopeKey={scopeKey}
      displayTitle="Right-Hand 自由画布"
      studioMode="free"
      projectId={null}
      episodeId={null}
    />
  )
}
