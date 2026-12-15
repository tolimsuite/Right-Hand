import {describe, expect, it} from 'vitest'
import type {StoryboardPanel} from '@/types/creation'
import type {FlowBinding as StudioFlowBinding} from '@/types'
import {isLocalStudioFlowBinding, replaceLocalStoryboardScript} from './flow-local-draft'

function binding(serverId?: number): StudioFlowBinding {
    return {
        role: 'item',
        step: 'storyboard-script',
        entityType: 'storyboard',
        projectId: 0,
        episodeId: 0,
        bindingKey: 'flow:storyboard:1:0:0',
        ...(serverId == null ? {} : {serverId})
    }
}

function panel(id: string, scriptContent: string): StoryboardPanel {
    return {id, title: id, scriptContent}
}

describe('studio flow local draft', () => {
    it('treats bindings without a server id as local', () => {
        expect(isLocalStudioFlowBinding(undefined)).toBe(true)
        expect(isLocalStudioFlowBinding(binding())).toBe(true)
    })

    it('treats bindings with a server id as server-backed', () => {
        expect(isLocalStudioFlowBinding(binding(42))).toBe(false)
    })

    it('updates only the matching local storyboard panel', () => {
        const panels = [panel('local-storyboard-1', 'old one'), panel('local-storyboard-2', 'old two')]

        const next = replaceLocalStoryboardScript(panels, 'local-storyboard-1', 'new one')

        expect(next[0]?.scriptContent).toBe('new one')
        expect(next[1]).toBe(panels[1])
        expect(panels[0]?.scriptContent).toBe('old one')
    })

    it('leaves panels untouched when no local storyboard id is bound', () => {
        const panels = [panel('local-storyboard-1', 'old one')]

        expect(replaceLocalStoryboardScript(panels, undefined, 'new one')).toBe(panels)
    })
})
