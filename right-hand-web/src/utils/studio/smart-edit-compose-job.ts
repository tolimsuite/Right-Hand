import {translate as translateGlobal} from '@/locales'
import type {
    CanvasSmartEditComposeClip,
    CanvasSmartEditComposeJob,
    CanvasSmartEditComposeSubmit
} from '@/types/canvas-api'
import type {
    CanvasNode,
    SmartEditAudioClip,
    SmartEditComposeTicket,
    SmartEditOutputMode,
    SmartEditState,
    SmartEditVideoClip
} from '@/types'
import type {CanvasProjectWorkspaceRuntime} from '@/hooks/studio/use-canvas-project-workspace'
import {
    canvasSmartEditComposeCancel,
    canvasSmartEditComposeList,
    canvasSmartEditComposeSubmit
} from '@/utils/business/canvas'
import {useUiStore} from '@/stores/canvas/ui'
import {notifySmartEdit, useSmartEdit} from '@/stores/canvas/smart-edit'
import {downloadMediaFileWithToast} from '@/utils/media-file-download'
import {createId} from './graph'
import {smartEditExportFingerprint, smartEditMediaClips, timelineDurationSeconds} from './smart-edit'
import {smartEditDecodedClips} from './smart-edit-compose-route'
import {smartEditOutputSize} from './smart-edit-export'

type ComposeRuntime = Pick<CanvasProjectWorkspaceRuntime, 'project' | 'canMutate' | 'saveNow'>
type OutputResource = {resourceId: string; resourceUrl: string}

export function placeSmartEditOutput(
    nodeId: string,
    mode: SmartEditOutputMode,
    resource: OutputResource,
    edit: SmartEditState
) {
    const store = useUiStore.getState()
    const node = store.nodes.find((item) => item.id === nodeId)
    if (!node) return
    const patch = {
        mediaKind: 'video' as const,
        mediaUrl: resource.resourceUrl,
        canvasResourceIds: [
            ...new Set([
                resource.resourceId,
                ...smartEditMediaClips(edit.timeline).flatMap((clip) =>
                    clip.sourceResourceId ? [clip.sourceResourceId] : []
                )
            ])
        ],
        canvasPrimaryResourceId: resource.resourceId,
        status: 'success' as const,
        errorMessage: undefined
    }
    store.updateNodeData(nodeId, patch)
    if (mode !== 'canvas') return
    const resultId = store.addNode(
        'video',
        {x: node.position.x + 380, y: node.position.y},
        {
            ...patch,
            canvasResourceIds: [resource.resourceId],
            title: translateGlobal('components.utils.studio.smart.edit.compose.job.a877cbd1', {
                p0: node.data.title ?? ''
            }),
            generationOptions: {aspectRatio: node.data.generationOptions?.aspectRatio || '16:9'}
        }
    )
    store.addConnection({source: nodeId, target: resultId, sourceHandle: null, targetHandle: null}, 'reference')
}

export function buildSmartEditComposeRequest(node: CanvasNode, projectId: string): CanvasSmartEditComposeSubmit {
    const edit = node.data.smartEdit!
    const aspectRatio = node.data.generationOptions?.aspectRatio || '16:9'
    const hidden = edit.hiddenTracks || []
    const decoded = new Set(smartEditDecodedClips(edit.timeline, hidden))
    const base = (clip: SmartEditAudioClip) => ({
        clipId: clip.id,
        sourceResourceId: clip.sourceResourceId!,
        timelineStartSeconds: clip.timelineStartSeconds,
        rangeStartSeconds: clip.range.startSeconds,
        rangeEndSeconds: clip.range.endSeconds,
        volume: clip.volume
    })
    const visual = (clip: SmartEditVideoClip): CanvasSmartEditComposeClip => ({
        ...base(clip),
        track: clip.track,
        ...(clip.overlayRect ? {overlayRect: clip.overlayRect} : {}),
        ...(clip.transitionOut ? {transitionOut: clip.transitionOut} : {})
    })
    const clips: CanvasSmartEditComposeClip[] = [
        ...[...edit.timeline.videoClips, ...edit.timeline.overlayClips].filter((clip) => decoded.has(clip)).map(visual),
        ...edit.timeline.audioClips
            .filter((clip) => decoded.has(clip))
            .map((clip) => ({
                ...base(clip),
                track: 'audio' as const
            }))
    ]
    return {
        projectId,
        nodeId: node.id,
        operationId: createId('compose'),
        fingerprint: smartEditExportFingerprint(edit, node.data.generationOptions?.aspectRatio),
        aspectRatio,
        ...smartEditOutputSize(aspectRatio),
        durationSeconds: timelineDurationSeconds(edit.timeline),
        hiddenTracks: hidden,
        clips,
        subtitles: hidden.includes('subtitle') ? [] : edit.timeline.subtitles,
        texts: hidden.includes('text') ? [] : edit.timeline.texts
    }
}

export type SmartEditComposeDecision = 'pending' | 'write' | 'download' | 'failed' | 'cancelled'

export function smartEditComposeDecision(
    job: Pick<CanvasSmartEditComposeJob, 'status' | 'resourceId' | 'resourceUrl'>,
    ticket: SmartEditComposeTicket,
    currentFingerprint: string
): SmartEditComposeDecision {
    if (job.status === 'queued' || job.status === 'running') return 'pending'
    if (job.status === 'cancelled') return 'cancelled'
    if (job.status !== 'succeeded' || !job.resourceId || !job.resourceUrl) return 'failed'
    return ticket.fingerprint === currentFingerprint ? 'write' : 'download'
}

const submittedHere = new Set<string>()
const progressKey = (scopeKey: string, nodeId: string) => `${scopeKey}:${nodeId}`

function setComposeProgress(key: string, value?: number) {
    useSmartEdit.setState((state) => {
        const next = {...state.composeProgress}
        if (value === undefined) delete next[key]
        else next[key] = value
        return {composeProgress: next}
    })
}

function writeEdit(nodeId: string, change: (edit: SmartEditState) => SmartEditState) {
    const store = useUiStore.getState()
    const edit = store.nodes.find((item) => item.id === nodeId)?.data.smartEdit
    if (edit) store.updateNodeData(nodeId, {smartEdit: change(edit)})
}

export async function submitSmartEditCompose(
    runtime: ComposeRuntime,
    scopeKey: string,
    nodeId: string,
    mode: SmartEditOutputMode
) {
    const node = useUiStore.getState().nodes.find((item) => item.id === nodeId)
    const projectId = runtime.project?.projectId
    if (!node?.data.smartEdit || !projectId)
        throw new Error(translateGlobal('components.utils.studio.smart.edit.compose.job.1613236b'))
    if (node.data.smartEdit.compose)
        throw new Error(translateGlobal('components.utils.studio.smart.edit.compose.job.46732c6d'))
    const request = buildSmartEditComposeRequest(node, String(projectId))
    const {jobId} = await canvasSmartEditComposeSubmit(request)
    if (useUiStore.getState().scopeKey !== scopeKey) return
    submittedHere.add(String(jobId))
    writeEdit(nodeId, (edit) => ({...edit, compose: {jobId: String(jobId), mode, fingerprint: request.fingerprint}}))
    setComposeProgress(progressKey(scopeKey, nodeId), 0)
    await runtime.saveNow()
}

export async function cancelSmartEditCompose(runtime: ComposeRuntime, scopeKey: string, nodeId: string) {
    const ticket = useUiStore.getState().nodes.find((item) => item.id === nodeId)?.data.smartEdit?.compose
    const projectId = runtime.project?.projectId
    if (!ticket || !projectId) return
    await canvasSmartEditComposeCancel({projectId, nodeId, jobId: ticket.jobId})
    if (useUiStore.getState().scopeKey !== scopeKey) return
    writeEdit(nodeId, ({compose: _done, ...edit}) => edit)
    setComposeProgress(progressKey(scopeKey, nodeId))
    notifySmartEdit(
        nodeId,
        'info',
        translateGlobal('components.utils.studio.smart.edit.compose.job.78d9ea9a'),
        scopeKey
    )
    await runtime.saveNow()
}

export async function syncSmartEditComposeJobs(runtime: ComposeRuntime, scopeKey: string) {
    const projectId = runtime.project?.projectId
    const pending = () => useUiStore.getState().nodes.filter((node) => node.data.smartEdit?.compose)
    if (!projectId || !pending().length) return
    const {jobs} = await canvasSmartEditComposeList(projectId)
    const workspace = useUiStore.getState()
    if (workspace.scopeKey !== scopeKey) return
    const byId = new Map(jobs.map((job) => [String(job.jobId), job]))
    let changed = false
    for (const node of pending()) {
        const edit = node.data.smartEdit!,
            ticket = edit.compose!,
            key = progressKey(scopeKey, node.id)
        const job = byId.get(ticket.jobId)
        const decision = job
            ? smartEditComposeDecision(
                  job,
                  ticket,
                  smartEditExportFingerprint(edit, node.data.generationOptions?.aspectRatio)
              )
            : 'failed'
        if (decision === 'pending') {
            setComposeProgress(key, Math.max(0, Math.min(99, Math.round(job?.progress ?? 0))))
            continue
        }
        if (!runtime.canMutate) continue
        setComposeProgress(key)
        changed = true
        const result =
            decision === 'write' || decision === 'download'
                ? {
                      jobId: ticket.jobId,
                      resourceId: String(job!.resourceId),
                      resourceUrl: job!.resourceUrl!
                  }
                : undefined
        writeEdit(node.id, ({compose: _done, ...rest}) => (result ? {...rest, composeDownload: result} : rest))
        if (decision === 'write') {
            placeSmartEditOutput(node.id, ticket.mode, result!, edit)
            notifySmartEdit(
                node.id,
                'success',
                ticket.mode === 'canvas'
                    ? translateGlobal('components.utils.studio.smart.edit.compose.job.58de9d84')
                    : translateGlobal('components.utils.studio.smart.edit.compose.job.e8d3b354'),
                scopeKey
            )
            if (ticket.mode === 'local' && submittedHere.has(ticket.jobId))
                void downloadMediaFileWithToast(
                    result!.resourceUrl,
                    `${node.data.title}.mp4`,
                    translateGlobal('components.utils.studio.smart.edit.compose.job.4a1d192f')
                )
        } else if (decision === 'download')
            notifySmartEdit(
                node.id,
                'warning',
                translateGlobal('components.utils.studio.smart.edit.compose.job.d9a78d0f'),
                scopeKey
            )
        else if (decision === 'failed')
            notifySmartEdit(
                node.id,
                'error',
                job?.errorMessage || translateGlobal('components.utils.studio.smart.edit.compose.job.663859dd'),
                scopeKey
            )
        submittedHere.delete(ticket.jobId)
    }
    if (changed) await runtime.saveNow()
}
