import type { StoryboardPanel } from '@/types'
import type { StudioFlowBinding } from '@/types/studio'

export function isLocalStudioFlowBinding(binding: StudioFlowBinding | undefined): boolean {
  return !binding?.serverId
}

export function replaceLocalStoryboardScript(
  panels: StoryboardPanel[],
  storyboardId: string | undefined,
  prompt: string
): StoryboardPanel[] {
  if (storyboardId == null) return panels
  return panels.map((panel) =>
    String(panel.id) === String(storyboardId)
      ? { ...panel, scriptContent: prompt }
      : panel
  )
}
