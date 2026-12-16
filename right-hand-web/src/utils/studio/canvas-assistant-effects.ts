import {translate as translateGlobal} from '@/locales'
import type {AssistantTargetRef} from '@/types/assistant-effects'
import type {CanvasProjectWorkspaceRuntime} from '@/hooks/studio/use-canvas-project-workspace'
import {useUiStore} from '@/stores/canvas/ui'

export function createCanvasAssistantEffectLocator(
    getRuntime: () => CanvasProjectWorkspaceRuntime | null,
    scopeKey: string,
    isCurrent: () => boolean
) {
    let refreshInFlight: Promise<void> | null = null
    const inFlight = new Map<string, Promise<void>>()
    const locate = async (ref: AssistantTargetRef, isRequestCurrent: () => boolean): Promise<void> => {
        const requireScope = () => {
            const runtime = getRuntime(),
                state = useUiStore.getState()
            if (
                !isCurrent() ||
                !isRequestCurrent() ||
                !runtime ||
                ref.kind !== 'FREE_CANVAS' ||
                state.scopeKey !== scopeKey ||
                ref.projectId !== String(runtime.project?.projectId) ||
                ref.workspaceId !== String(runtime.project?.workspace.workspaceId) ||
                typeof ref.version !== 'string' ||
                !ref.version.trim()
            )
                throw new Error(translateGlobal('components.utils.studio.canvas.assistant.effects.be1e9d1f'))
            return {runtime, state}
        }
        let {runtime, state} = requireScope()
        if (ref.kind !== 'FREE_CANVAS') return
        if (!state.nodes.some((node) => node.id === ref.objectId)) {
            if (state.dirtyRevision > 0)
                throw new Error(translateGlobal('components.utils.studio.canvas.assistant.effects.730add37'))
            const selection = JSON.stringify(state.selectedNodeIds)
            if (!refreshInFlight)
                refreshInFlight = runtime.refreshWorkspace().finally(() => {
                    refreshInFlight = null
                })
            await refreshInFlight
            ;({runtime, state} = requireScope())
            if (state.dirtyRevision > 0 || JSON.stringify(state.selectedNodeIds) !== selection)
                throw new Error(translateGlobal('components.utils.studio.canvas.assistant.effects.985ebcd9'))
        }
        if (!state.nodes.some((node) => node.id === ref.objectId))
            throw new Error(translateGlobal('components.utils.studio.canvas.assistant.effects.92e9597d'))
        state.selectNodes([ref.objectId])
        window.requestAnimationFrame(() => {
            try {
                const current = requireScope().state
                if (
                    current.nodes.some((node) => node.id === ref.objectId) &&
                    current.selectedNodeIds.includes(ref.objectId)
                )
                    window.dispatchEvent(new CustomEvent('canvas:focus-node', {detail: {nodeId: ref.objectId}}))
            } catch {}
        })
    }
    return (ref: AssistantTargetRef, isRequestCurrent = () => true): Promise<void> => {
        const key = JSON.stringify(ref),
            existing = inFlight.get(key)
        if (existing) return existing
        const pending = locate(ref, isRequestCurrent).finally(() => {
            if (inFlight.get(key) === pending) inFlight.delete(key)
        })
        inFlight.set(key, pending)
        return pending
    }
}
