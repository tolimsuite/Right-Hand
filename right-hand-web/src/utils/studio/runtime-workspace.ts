import type {CanvasRuntimeMember, CanvasRuntimeOutputKind, CanvasRuntimeStatus} from '@/types/canvas-runtime-api'
import type {NodeKind as StudioNodeKind} from '@/types'
import {translate as translateGlobal} from '@/locales'

export type StudioRuntimeWorkspaceView = 'run' | 'library'

const NODE_KIND_OUTPUT: Partial<Record<StudioNodeKind, CanvasRuntimeOutputKind>> = {
    text: 'TEXT',
    image: 'IMAGE',
    video: 'VIDEO'
}

const NODE_KIND_LABEL_KEY: Partial<Record<StudioNodeKind, string>> = {
    text: 'components.utils.studio.runtime.workspace.8bf3cf59',
    image: 'components.utils.studio.runtime.workspace.8fbee908',
    video: 'components.utils.studio.runtime.workspace.65b3e815'
}

const STATUS_KEY: Record<CanvasRuntimeStatus, string> = {
    CREATED: 'components.utils.studio.runtime.workspace.56e8794f',
    RUNNING: 'components.utils.studio.runtime.workspace.c2f177c4',
    WAITING_INPUT: 'components.utils.studio.runtime.workspace.e1c59eaa',
    SUCCEEDED: 'components.utils.studio.runtime.workspace.5e7b376a',
    FAILED: 'components.utils.studio.runtime.workspace.eb208cd0',
    CANCELED: 'components.utils.studio.runtime.workspace.212e800b'
}

export function studioRuntimeOutputKind(kind: StudioNodeKind): CanvasRuntimeOutputKind | null {
    return NODE_KIND_OUTPUT[kind] ?? null
}

export function studioRuntimeNodeKindLabel(kind: StudioNodeKind): string {
    const key = NODE_KIND_LABEL_KEY[kind]
    return key ? translateGlobal(key) : translateGlobal('components.utils.studio.runtime.workspace.41c2c9c0')
}

export function compatibleCanvasRuntimeMembers(
    members: CanvasRuntimeMember[],
    outputKind: CanvasRuntimeOutputKind
): CanvasRuntimeMember[] {
    return members.filter((item) => item.outputKind === outputKind)
}

export function studioRuntimeStatusCopy(status: string): string {
    const key = STATUS_KEY[status as CanvasRuntimeStatus]
    return key ? translateGlobal(key) : status
}

export function studioRuntimeMemberTypeCopy(type: string): string {
    if (type === 'SKILL') return 'Skill'
    if (type === 'AGENT') return 'Agent'
    return type
}

export function studioRuntimeRunLabel(run: {
    memberType?: string | null
    memberCode?: string | null
    status: string
    runId?: string | number | null
}): string {
    const title =
        run.memberCode ||
        studioRuntimeMemberTypeCopy(
            String(run.memberType || translateGlobal('components.utils.studio.runtime.workspace.79630067'))
        )
    const id = run.runId == null || String(run.runId).trim() === '' ? '' : ` · ${run.runId}`
    return `${title} · ${studioRuntimeStatusCopy(run.status)}${id}`
}
