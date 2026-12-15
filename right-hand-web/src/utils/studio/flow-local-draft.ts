import type {StoryboardPanel} from '@/types/creation'
import type {FlowBinding as StudioFlowBinding} from '@/types'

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
            ? {...panel, scriptContent: prompt}
            : panel
    )
}
