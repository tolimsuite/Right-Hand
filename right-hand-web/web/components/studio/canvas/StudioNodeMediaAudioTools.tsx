'use client'

import type { StudioCanvasNode } from '@/types/studio'

/** Audio trim/speed/custom-split depend on the retired /user/studio/audio/operation API. */
/** Keep the entry hidden until a real backend editor is restored; never expose dead buttons. */
export function StudioNodeMediaAudioTools(_props: { node: StudioCanvasNode }) {
  return null
}
