import {translate as translateGlobal} from '@/locales'
import type {
    AssistantAdoptionAdapter,
    AssistantAdoptionReceipt,
    AssistantAdoptionTarget
} from '@/types/assistant-artifact'
import type {CanvasProjectWorkspaceRuntime} from '@/hooks/studio/use-canvas-project-workspace'
import {useUiStore as useStudioUiStore} from '@/stores/canvas/ui'
import {canvasAssistantSelectionFingerprint, resolveCanvasAssistantContext} from './canvas-assistant-context'

export function createCanvasAssistantAdoption(
    getRuntime: () => CanvasProjectWorkspaceRuntime | null,
    scopeKey: string,
    onReceipt: (receipt: AssistantAdoptionReceipt) => void
): AssistantAdoptionAdapter {
    const supports = (target: AssistantAdoptionTarget) => {
        const runtime = getRuntime(),
            state = useStudioUiStore.getState()
        return (
            target.targetKind === 'FREE_CANVAS' &&
            target.requiredContext.runtimeLeaseKind === 'CANVAS_EDIT_LOCK' &&
            state.scopeKey === scopeKey &&
            String(target.requiredContext.workspaceId) === String(runtime?.project?.workspace.workspaceId) &&
            state.chatContextNodeIds.length === 1 &&
            state.chatContextNodeIds[0] === target.targetObjectId &&
            state.nodes.some(
                (node) =>
                    node.id === target.targetObjectId &&
                    node.data.kind === 'text' &&
                    !node.data.canvasTransient &&
                    !node.data.flowBinding
            )
        )
    }
    return {
        supports,
        capabilityContext: () => {
            const state = useStudioUiStore.getState(),
                runtime = getRuntime()
            const id =
                state.scopeKey === scopeKey && state.chatContextNodeIds.length === 1
                    ? state.chatContextNodeIds[0]
                    : undefined
            return {
                targetKind: 'FREE_CANVAS',
                workspaceId: runtime?.project?.workspace.workspaceId
                    ? String(runtime.project.workspace.workspaceId)
                    : undefined,
                targetObjectId: id
            }
        },
        prepare: async (target) => {
            const runtime = getRuntime()
            if (!runtime || !supports(target))
                throw new Error(translateGlobal('components.utils.studio.canvas.assistant.adoption.2e46dde5'))
            const id = target.targetObjectId,
                fingerprint = canvasAssistantSelectionFingerprint([id])
            await resolveCanvasAssistantContext(runtime, scopeKey, [id])
            const held = await runtime.acquireNodeMutationLease(id)
            let timer: ReturnType<typeof setInterval> | undefined
            let leaseError = false,
                renewing = false,
                released = false
            const release = async () => {
                if (released) return
                released = true
                clearInterval(timer)
                await held.lease.release()
            }
            try {
                const token = held.lease.locks.find((lock) => lock.objectId === id)?.lockToken
                if (!token)
                    throw new Error(translateGlobal('components.utils.studio.canvas.assistant.adoption.372a598e'))
                const dirtyRevision = useStudioUiStore.getState().dirtyRevision
                const assertUnchanged = () => {
                    const current = getRuntime()
                    if (
                        released ||
                        leaseError ||
                        !supports(target) ||
                        !current?.canMutate ||
                        current.isNodeBusy(id) ||
                        useStudioUiStore.getState().dirtyRevision !== dirtyRevision ||
                        current.getNodeVersion(id) !== held.objectVersion ||
                        canvasAssistantSelectionFingerprint([id]) !== fingerprint
                    )
                        throw new Error(translateGlobal('components.utils.studio.canvas.assistant.adoption.1dbeda06'))
                }
                assertUnchanged()
                timer = setInterval(() => {
                    if (renewing) return
                    renewing = true
                    void held.lease
                        .renew()
                        .catch(() => {
                            leaseError = true
                            clearInterval(timer)
                        })
                        .finally(() => {
                            renewing = false
                        })
                }, 5000)
                return {
                    context: {
                        workspaceId: String(runtime.project!.workspace.workspaceId),
                        editSessionId: held.editSessionId,
                        runtimeLeaseId: token
                    },
                    targetRevision: String(held.objectVersion),
                    assertUnchanged,
                    release
                }
            } catch (cause) {
                await release().catch(() => undefined)
                throw cause
            }
        },
        applied: async (result, command) => {
            const runtime = getRuntime(),
                state = useStudioUiStore.getState(),
                receipt = result.receipt
            if (
                result.status !== 'SUCCEEDED' ||
                result.targetKind !== 'FREE_CANVAS' ||
                state.scopeKey !== scopeKey ||
                String(receipt.workspaceId) !== String(runtime?.project?.workspace.workspaceId)
            )
                return translateGlobal('components.utils.studio.canvas.assistant.adoption.9d921922')
            if (
                result.targetObjectId !== command.targetObjectId ||
                receipt.objectId !== command.targetObjectId ||
                receipt.artifactId !== command.artifactId ||
                receipt.contentHash !== command.contentHash ||
                receipt.previousVersion !== command.expectedTargetRevision ||
                receipt.newVersion !== result.targetRevision
            )
                throw new Error(translateGlobal('components.utils.studio.canvas.assistant.adoption.4f956106'))
            onReceipt(result)
            return state.dirtyRevision > 0
                ? translateGlobal('components.utils.studio.canvas.assistant.adoption.3df472af')
                : translateGlobal('components.utils.studio.canvas.assistant.adoption.0a01a6e9')
        }
    }
}
