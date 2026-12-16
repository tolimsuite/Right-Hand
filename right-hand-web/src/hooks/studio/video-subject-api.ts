import {translate as translateGlobal} from '@/locales'
import type {ApiEnvelope} from '@/types/business-api'
import type {SubjectCandidate, VideoSubjectDetectData, VideoSubjectDetectRequest} from '@/types/video-subject'
import {request} from '@/utils/api'
import {canvasApiPost} from '@/utils/canvas/canvas-api-client'
import {unwrap} from '@/utils/business/shared'
import {runRequestSingleFlight} from '@/utils/studio/request-single-flight'
import {fetchUserTaskDetailOnce, TASK_SSE_TIMEOUT_MS, waitUserTaskSseTerminal} from '@/hooks/use-task-sse-follow'

function candidatesFrom(raw: unknown): SubjectCandidate[] {
    if (typeof raw === 'string') {
        try {
            return candidatesFrom(JSON.parse(raw))
        } catch {
            return []
        }
    }
    if (!raw || typeof raw !== 'object') return []
    const obj = raw as Record<string, unknown>
    if (!Array.isArray(obj.candidates)) return obj.data ? candidatesFrom(obj.data) : []
    return obj.candidates.filter((candidate): candidate is SubjectCandidate => {
        if (!candidate || typeof candidate !== 'object') return false
        const c = candidate as SubjectCandidate
        return (
            typeof c.id === 'string' &&
            Boolean(c.id) &&
            typeof c.label === 'string' &&
            Boolean(c.label.trim()) &&
            typeof c.thumbnailUrl === 'string' &&
            /^(https?:\/\/|\/)/.test(c.thumbnailUrl) &&
            c.rect &&
            [c.rect.x, c.rect.y, c.rect.w, c.rect.h].every(Number.isFinite) &&
            c.rect.x >= 0 &&
            c.rect.y >= 0 &&
            c.rect.w > 0 &&
            c.rect.h > 0 &&
            c.rect.x + c.rect.w <= 1.000001 &&
            c.rect.y + c.rect.h <= 1.000001
        )
    })
}

export async function detectVideoSubject(body: VideoSubjectDetectRequest): Promise<SubjectCandidate[]> {
    return runRequestSingleFlight(`subject-detect:${JSON.stringify(body)}`, async () => {
        const response = unwrap(
            await request.post<ApiEnvelope<VideoSubjectDetectData>>('/api/user/studio/video/subject/detect', body)
        )
        let candidates = candidatesFrom(response)
        if (!candidates.length && Number(response.taskId) > 0) {
            const taskId = Number(response.taskId)
            const terminal = await waitUserTaskSseTerminal({taskId, timeoutMs: TASK_SSE_TIMEOUT_MS})
            if (terminal.kind === 'sse' && terminal.event.type === 'complete')
                candidates = candidatesFrom(terminal.event.data)
            if (!candidates.length) {
                const detail = await fetchUserTaskDetailOnce(taskId)
                if (detail?.status === 'SUCCEEDED' || detail?.status === 'SUCCESS')
                    candidates = candidatesFrom(detail.resultData)
            }
        }
        if (!candidates.length)
            throw new Error(translateGlobal('components.supporting.hooks.studio.video.subject.api.1e10c0dc'))
        return candidates
    })
}

export async function detectCanvasVideoSubject(
    workspaceId: string,
    frameResourceId: string
): Promise<SubjectCandidate[]> {
    return runRequestSingleFlight(`canvas-subject:${workspaceId}:${frameResourceId}`, async () => {
        const response = unwrap(
            await canvasApiPost<VideoSubjectDetectData>('/api/user/canvas/video/subject/detect', {
                workspaceId,
                frameResourceId
            })
        )
        return candidatesFrom(response)
    })
}
