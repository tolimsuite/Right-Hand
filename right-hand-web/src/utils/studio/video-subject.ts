import {translate as translateGlobal} from '@/locales'
import type {VideoOperation} from '@/types/business-api'
import type {ComposerRef} from '@/types'
import type {SubjectCandidate, VideoSubjectEdit, VideoSubjectMark, VideoSubjectMode} from '@/types/video-subject'

export const SUBJECT_MODES: Record<VideoSubjectMode, {label: string; operation: VideoOperation}> = {
    remove: {
        get label() {
            return translateGlobal('components.utils.studio.video.subject.f796f69a')
        },
        operation: 'SUBJECT_REMOVE'
    },
    modify: {
        get label() {
            return translateGlobal('components.utils.studio.video.subject.246283f8')
        },
        operation: 'SUBJECT_MODIFY'
    },
    replace: {
        get label() {
            return translateGlobal('components.utils.studio.video.subject.55b07adf')
        },
        operation: 'SUBJECT_REPLACE'
    },
    matting: {
        get label() {
            return translateGlobal('components.utils.studio.video.subject.ecfd940e')
        },
        operation: 'SUBJECT_MATTING'
    }
}
export const SUBJECT_LIMIT = 4

export function selectedSubject(mark: VideoSubjectMark): SubjectCandidate | undefined {
    return mark.candidates.find((candidate) => candidate.id === mark.candidateId)
}

export function subjectEditProblem(edit: VideoSubjectEdit): string | null {
    if (!edit.marks.length || edit.marks.length > SUBJECT_LIMIT)
        return translateGlobal('components.utils.studio.video.subject.db96d93d')
    if (
        ![edit.range.startSeconds, edit.range.endSeconds, edit.range.durationSeconds].every(Number.isFinite) ||
        edit.range.startSeconds < 0 ||
        edit.range.endSeconds > edit.range.durationSeconds ||
        edit.range.endSeconds <= edit.range.startSeconds
    )
        return translateGlobal('components.utils.studio.video.subject.3b148fda')
    for (const mark of edit.marks) {
        if (!mark.confirmed || !selectedSubject(mark))
            return translateGlobal('components.utils.studio.video.subject.70682e9e')
        if (
            !Number.isFinite(mark.frameSeconds) ||
            mark.frameSeconds < edit.range.startSeconds ||
            mark.frameSeconds > edit.range.endSeconds
        )
            return translateGlobal('components.utils.studio.video.subject.f1380109')
        if (edit.mode === 'modify' && !mark.instruction.trim())
            return translateGlobal('components.utils.studio.video.subject.5285a398')
        if (edit.mode === 'replace' && !mark.replacementUrl)
            return translateGlobal('components.utils.studio.video.subject.f76c4cab')
    }
    return null
}

export function subjectEditPrompt(edit: VideoSubjectEdit): string {
    return (
        translateGlobal('components.utils.studio.video.subject.72fcdda2', {
            p0: edit.sourceTitle ?? '',
            p1: edit.range.startSeconds.toFixed(2) ?? '',
            p2: edit.range.endSeconds.toFixed(2) ?? ''
        }) +
        edit.marks
            .map((mark, index) => {
                const name =
                    selectedSubject(mark)?.label || translateGlobal('components.utils.studio.video.subject.16d5991e')
                if (edit.mode === 'modify')
                    return translateGlobal('components.utils.studio.video.subject.104d6c05', {
                        p0: index + 1,
                        p1: name ?? '',
                        p2: mark.instruction.trim() ?? ''
                    })
                if (edit.mode === 'replace')
                    return translateGlobal('components.utils.studio.video.subject.75d993e3', {
                        p0: index + 1,
                        p1: name ?? ''
                    })
                return translateGlobal('components.utils.studio.video.subject.569eb647', {
                    p0:
                        edit.mode === 'matting'
                            ? translateGlobal('components.utils.studio.video.subject.515c7489')
                            : translateGlobal('components.utils.studio.video.subject.82ae3d75'),
                    p1: index + 1,
                    p2: name ?? ''
                })
            })
            .join(translateGlobal('components.shared.9b091a81'))
    )
}

export function subjectEditRequestPrompt(edit: VideoSubjectEdit, prompt: string): string {
    return (prompt.trim() || subjectEditPrompt(edit)).replace(`@${edit.sourceTitle}`, edit.sourceTitle)
}

export function subjectEditRefs(edit: VideoSubjectEdit): ComposerRef[] {
    const refs: ComposerRef[] = [
        {
            id: `subject-source-${edit.sourceNodeId}`,
            kind: 'node',
            nodeId: edit.sourceNodeId,
            title: edit.sourceTitle,
            mediaKind: 'video',
            previewUrl: edit.sourceVideoUrl
        }
    ]
    edit.marks.forEach((mark, index) => {
        const candidate = selectedSubject(mark)
        if (candidate?.thumbnailUrl)
            refs.push({
                id: `subject-${mark.id}`,
                kind: 'frame',
                title: translateGlobal('components.utils.studio.video.subject.ca202761', {
                    p0: index + 1,
                    p1: candidate.label ?? ''
                }),
                previewUrl: candidate.thumbnailUrl,
                mediaKind: 'image'
            })
        if (mark.replacementUrl)
            refs.push({
                id: `replacement-${mark.id}`,
                kind: 'asset',
                title: translateGlobal('components.utils.studio.video.subject.c323cce2', {p0: index + 1}),
                nodeId: mark.replacementNodeId,
                previewUrl: mark.replacementUrl,
                mediaKind: 'image'
            })
    })
    return refs
}
