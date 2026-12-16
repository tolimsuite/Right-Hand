'use client'

import {translate as translateGlobal, useTranslation} from '@/locales'
import {type PointerEvent as ReactPointerEvent, type ReactNode, useEffect, useRef, useState} from 'react'
import {message, Modal} from 'antd'
import {
    AimOutlined,
    ArrowUpOutlined,
    BorderOutlined,
    CaretRightOutlined,
    CheckOutlined,
    ClearOutlined,
    CloseOutlined,
    HighlightOutlined,
    PauseOutlined,
    ReloadOutlined
} from '@ant-design/icons'
import type {CanvasNode, ComposerRef, VideoClipRange} from '@/types'
import type {
    SubjectCandidate,
    SubjectPoint,
    SubjectSelection,
    SubjectStroke,
    VideoSubjectEdit,
    VideoSubjectMark,
    VideoSubjectMode,
    VideoSubjectTool
} from '@/types/video-subject'
import {useUiStore} from '@/stores/canvas/ui'
import {useCreationStore} from '@/stores/canvas/creation'
import {resolveVideoFilmstripSource} from '@/utils/media-fetch'
import {createId} from '@/utils/studio/graph'
import {
    clampRectToImage,
    clientPointToNormalized,
    normalizeRect,
    pointToDefaultRect
} from '@/utils/studio/touch-edit-geometry'
import {createVideoClipRange} from '@/utils/studio/video-clip'
import {selectedSubject, SUBJECT_LIMIT, SUBJECT_MODES, subjectEditProblem} from '@/utils/studio/video-subject'
import {detectCanvasVideoSubject, detectVideoSubject} from '@/hooks/studio/video-subject-api'
import {uploadImageToOssWithToast} from '@/utils/oss-upload'
import {useCanvasProjectRuntime} from '@/components/studio/free/canvas-project-runtime-context'
import {StudioVideoClipTimeline} from '@/components/studio/composer/studio-video-clip-timeline'
import {StudioAssetLibraryModal} from '@/components/studio/composer/studio-asset-library-modal'
import {CanvasDropdownPopover} from '../../chrome/canvas-dropdown-menu'
import {CanvasTooltip} from '../../chrome/canvas-tooltip'
import './video-subject-styles'

const boxStyle = (r: {x: number; y: number; w: number; h: number}) => ({
    left: `${r.x * 100}%`,
    top: `${r.y * 100}%`,
    width: `${r.w * 100}%`,
    height: `${r.h * 100}%`
})

function selectionBounds(selection: SubjectSelection) {
    if (selection.tool !== 'brush') return selection.rect
    let left = 1,
        top = 1,
        right = 0,
        bottom = 0,
        found = false
    for (const stroke of selection.strokes) {
        if (stroke.tool !== 'brush') continue
        const radius = stroke.size / 2
        for (const point of stroke.points) {
            found = true
            left = Math.min(left, point.x - radius)
            top = Math.min(top, point.y - radius)
            right = Math.max(right, point.x + radius)
            bottom = Math.max(bottom, point.y + radius)
        }
    }
    if (!found) throw new Error(translateGlobal('components.canvas.node.video.video.subject.editor.0fbd87b3'))
    left = Math.max(0, left)
    top = Math.max(0, top)
    right = Math.min(1, right)
    bottom = Math.min(1, bottom)
    return {x: left, y: top, w: right - left, h: bottom - top}
}

function SubjectButton({
    label,
    icon,
    onClick,
    activeTool = false,
    disabled = false
}: {
    label: string
    icon: ReactNode
    onClick: () => void
    activeTool?: boolean
    disabled?: boolean
}) {
    useTranslation()
    return (
        <CanvasTooltip title={label}>
            <button
                type="button"
                aria-label={label}
                aria-pressed={activeTool}
                className={activeTool ? 'is-active' : ''}
                disabled={disabled}
                onClick={onClick}
            >
                {icon}
            </button>
        </CanvasTooltip>
    )
}

async function captureSubjectFrame(video: HTMLVideoElement): Promise<Blob> {
    const scale = Math.min(1, 1920 / video.videoWidth, 1080 / video.videoHeight)
    const canvas = document.createElement('canvas')
    canvas.width = Math.max(1, Math.round(video.videoWidth * scale))
    canvas.height = Math.max(1, Math.round(video.videoHeight * scale))
    const context = canvas.getContext('2d')
    if (!context) throw new Error(translateGlobal('components.canvas.node.video.video.subject.editor.21fbea51'))
    try {
        context.drawImage(video, 0, 0, canvas.width, canvas.height)
    } catch {
        throw new Error(translateGlobal('components.canvas.node.video.video.subject.editor.f42d9beb'))
    }
    return new Promise<Blob>((resolve, reject) => {
        try {
            canvas.toBlob(
                (value) =>
                    value
                        ? resolve(value)
                        : reject(
                              new Error(translateGlobal('components.canvas.node.video.video.subject.editor.d85b3095'))
                          ),
                'image/jpeg',
                0.85
            )
        } catch {
            reject(new Error(translateGlobal('components.canvas.node.video.video.subject.editor.f42d9beb')))
        }
    })
}

export function VideoSubjectEditor({
    source,
    mode,
    onClose,
    onConfirm
}: {
    source: CanvasNode
    mode: VideoSubjectMode
    onClose: () => void
    onConfirm: (edit: VideoSubjectEdit) => Promise<boolean>
}) {
    const translate = useTranslation()
    const canvasRuntime = useCanvasProjectRuntime()
    const videoRef = useRef<HTMLVideoElement>(null)
    const overlayRef = useRef<HTMLDivElement>(null)
    const fileRef = useRef<HTMLInputElement>(null)
    const requestVersion = useRef(0)
    const busyRef = useRef(false)
    const alive = useRef(true)
    const confirming = useRef(false)
    const frameRef = useRef(0)
    const frameDetectionRef = useRef<{
        key: string
        promise: Promise<{candidates: SubjectCandidate[]; frameUrl: string}>
    } | null>(null)
    const [tool, setTool] = useState<VideoSubjectTool>('point')
    const [brushSize, setBrushSize] = useState(0.04)
    const [marks, setMarks] = useState<VideoSubjectMark[]>([])
    const [activeId, setActiveId] = useState<string | null>(null)
    const [draft, setDraft] = useState<SubjectSelection | null>(null)
    const draftRef = useRef<SubjectSelection | null>(null)
    const gesture = useRef<{start: SubjectPoint; tool: VideoSubjectTool; stroke?: SubjectStroke} | null>(null)
    const refiningMark = useRef<string | null>(null)
    const [busy, setBusy] = useState(false)
    const [ready, setReady] = useState(false)
    const [opened, setOpened] = useState(false)
    const [playing, setPlaying] = useState(false)
    const [frame, setFrame] = useState(0)
    const [ratio, setRatio] = useState(16 / 9)
    const [range, setRange] = useState<VideoClipRange>(createVideoClipRange(10))
    const [libraryOpen, setLibraryOpen] = useState(false)
    const [uploading, setUploading] = useState(false)
    const [candidateOpen, setCandidateOpen] = useState(false)
    const [replacementOpen, setReplacementOpen] = useState(false)
    const playback = resolveVideoFilmstripSource(source.data.mediaUrl || '')
    const playbackSrc = opened ? playback.src : ''
    const playbackCrossOrigin = opened ? playback.crossOrigin : undefined
    const nodes = useUiStore((state) => state.nodes)
    const assets = useUiStore((state) => state.savedAssets)
    const projectId = useCreationStore((state) => state.currentProjectId)
    const episodeId = useCreationStore((state) => state.currentEpisodeId)
    const scopeKey = useRef(useUiStore.getState().scopeKey)
    const active = marks.find((mark) => mark.id === activeId)
    const candidate = active && selectedSubject(active)
    const liveSource = nodes.find((node) => node.id === source.id)
    const sourceValid = liveSource?.data.mediaUrl === source.data.mediaUrl
    const edit: VideoSubjectEdit = {
        mode,
        sourceNodeId: source.id,
        sourceVideoUrl: source.data.mediaUrl!,
        sourceTitle: source.data.title,
        sourceRecordId: Number(source.data.recordId) || undefined,
        range,
        marks
    }
    const problem = !ready
        ? translate('components.canvas.node.video.video.subject.editor.a4f71f86')
        : !sourceValid
          ? translate('components.canvas.node.video.video.subject.editor.227cca01')
          : busy || uploading
            ? translate('components.canvas.node.video.video.subject.editor.a55c0adb')
            : draft
              ? translate('components.canvas.node.video.video.subject.editor.980b4c5f')
              : subjectEditProblem(edit)

    useEffect(() => {
        alive.current = true
        return () => {
            alive.current = false
            requestVersion.current += 1
        }
    }, [])
    useEffect(() => {
        setReady(false)
    }, [opened, source.data.mediaUrl])

    function setSelection(value: SubjectSelection | null) {
        draftRef.current = value
        setDraft(value)
    }

    function patchMark(id: string, patch: Partial<VideoSubjectMark>) {
        setMarks((current) => current.map((mark) => (mark.id === id ? {...mark, ...patch} : mark)))
    }

    function seek(time: number) {
        if (!videoRef.current) return
        videoRef.current.pause()
        videoRef.current.currentTime = Math.max(0, Math.min(range.durationSeconds, time))
        frameRef.current = videoRef.current.currentTime
        setFrame(frameRef.current)
        setActiveId(null)
        setSelection(null)
    }

    function changeRange(next: VideoClipRange) {
        if (busyRef.current) return
        setRange(next)
        seek(next.startSeconds)
    }

    function cancelDraft() {
        requestVersion.current += 1
        busyRef.current = false
        setBusy(false)
        setSelection(null)
        refiningMark.current = null
    }

    async function analyze(selection: SubjectSelection) {
        const refineId = refiningMark.current
        if (busyRef.current || (!refineId && marks.length >= SUBJECT_LIMIT)) return
        videoRef.current?.pause()
        busyRef.current = true
        setBusy(true)
        setSelection(selection)
        const version = ++requestVersion.current
        const frameSeconds = videoRef.current?.currentTime ?? frameRef.current
        frameRef.current = frameSeconds
        setFrame(frameSeconds)
        try {
            let candidates: SubjectCandidate[]
            if (canvasRuntime) {
                const video = videoRef.current
                const workspaceId = canvasRuntime.project?.workspace?.workspaceId
                if (!video || !workspaceId || !video.videoWidth || !video.videoHeight || video.readyState < 2) {
                    throw new Error(translate('components.canvas.node.video.video.subject.editor.0d7e85e6'))
                }
                const key = JSON.stringify([workspaceId, source.id, source.data.mediaUrl, frameSeconds])
                if (frameDetectionRef.current?.key !== key) {
                    const promise = (async () => {
                        const blob = await captureSubjectFrame(video)
                        const frame = await canvasRuntime.uploadResource(
                            new File([blob], 'subject-frame.jpg', {type: 'image/jpeg'}),
                            'IMAGE'
                        )
                        const state = useUiStore.getState()
                        if (
                            !alive.current ||
                            state.scopeKey !== scopeKey.current ||
                            state.nodes.find((node) => node.id === source.id)?.data.mediaUrl !== source.data.mediaUrl
                        ) {
                            throw new Error(translate('components.canvas.node.video.video.subject.editor.bdf08f96'))
                        }
                        return {
                            candidates: await detectCanvasVideoSubject(String(workspaceId), String(frame.resourceId)),
                            frameUrl: frame.resourceUrl
                        }
                    })()
                    frameDetectionRef.current = {key, promise}
                    void promise.catch(() => {
                        if (frameDetectionRef.current?.promise === promise) frameDetectionRef.current = null
                    })
                }
                const detected = await frameDetectionRef.current.promise
                candidates = detected.candidates
                const point = selection.point
                if (point)
                    candidates = candidates.filter(
                        (item) =>
                            point.x >= item.rect.x &&
                            point.y >= item.rect.y &&
                            point.x <= item.rect.x + item.rect.w &&
                            point.y <= item.rect.y + item.rect.h
                    )
                else {
                    const selected = selectionBounds(selection)
                    candidates = candidates.filter((item) => {
                        const box = item.rect
                        return (
                            box.x < selected.x + selected.w &&
                            box.x + box.w > selected.x &&
                            box.y < selected.y + selected.h &&
                            box.y + box.h > selected.y
                        )
                    })
                }
                if (!candidates.length && selection.tool !== 'point') {
                    candidates = [
                        {
                            id: 'manual-selection',
                            label: translate('components.canvas.node.video.video.subject.editor.4b3b6056'),
                            rect: selectionBounds(selection),
                            thumbnailUrl: detected.frameUrl
                        }
                    ]
                }
            } else {
                candidates = await detectVideoSubject({
                    sourceNodeId: source.id,
                    sourceVideoUrl: source.data.mediaUrl!,
                    frameSeconds,
                    selection,
                    ...(Number(projectId) > 0 ? {projectId: Number(projectId)} : {}),
                    ...(episodeId != null ? {episodeId: Number(episodeId)} : {})
                })
            }
            if (!candidates.length)
                throw new Error(translate('components.canvas.node.video.video.subject.editor.80fd3098'))
            const state = useUiStore.getState()
            if (
                !alive.current ||
                version !== requestVersion.current ||
                state.scopeKey !== scopeKey.current ||
                state.nodes.find((node) => node.id === source.id)?.data.mediaUrl !== source.data.mediaUrl
            )
                return
            const previous = marks.find((mark) => mark.id === refineId)
            const mark: VideoSubjectMark = {
                ...previous,
                id: refineId || createId('subject'),
                frameSeconds,
                selection,
                candidates,
                candidateId: candidates[0].id,
                instruction: previous?.instruction || '',
                confirmed: false
            }
            setMarks((current) =>
                refineId ? current.map((item) => (item.id === refineId ? mark : item)) : [...current, mark]
            )
            refiningMark.current = null
            setActiveId(mark.id)
            setSelection(null)
        } catch (error) {
            if (alive.current && version === requestVersion.current)
                message.error(
                    error instanceof Error
                        ? error.message
                        : translate('components.canvas.node.video.video.subject.editor.0f4492d4')
                )
        } finally {
            if (alive.current && version === requestVersion.current) {
                busyRef.current = false
                setBusy(false)
            }
        }
    }

    function down(event: ReactPointerEvent<HTMLDivElement>) {
        if (event.button !== 0 || !ready || busyRef.current || uploading || !sourceValid || videoRef.current?.seeking)
            return
        if ((event.target as HTMLElement).closest('button, input, .subject__region-menu')) return
        videoRef.current?.pause()
        const point = clientPointToNormalized(event.clientX, event.clientY, event.currentTarget.getBoundingClientRect())
        if (tool === 'eraser' && !draftRef.current?.strokes.length) {
            if (active?.selection.tool !== 'brush') {
                message.info(translate('components.canvas.node.video.video.subject.editor.2afc8553'))
                return
            }
            refiningMark.current = active.id
            setSelection(structuredClone(active.selection))
        }
        if (tool !== 'eraser') refiningMark.current = null
        if (tool !== 'eraser' && marks.length >= SUBJECT_LIMIT) {
            message.info(translate('components.canvas.node.video.video.subject.editor.b9da29f7'))
            return
        }
        setActiveId(null)
        event.preventDefault()
        if (tool === 'point') {
            void analyze({
                tool: 'point',
                point,
                rect: clampRectToImage(pointToDefaultRect(point.x, point.y)),
                strokes: []
            })
            return
        }
        event.currentTarget.setPointerCapture(event.pointerId)
        const stroke =
            tool === 'brush' || tool === 'eraser'
                ? ({
                      tool,
                      size: brushSize,
                      points: [point]
                  } as SubjectStroke)
                : undefined
        gesture.current = {start: point, tool, stroke}
        if (tool === 'rectangle') setSelection({tool: 'rectangle', rect: normalizeRect(point, point), strokes: []})
        else {
            const previous = draftRef.current?.tool === 'brush' ? draftRef.current.strokes : []
            if (previous.length >= 128) {
                gesture.current = null
                message.info(translate('components.canvas.node.video.video.subject.editor.aa0f4695'))
                return
            }
            setSelection({tool: 'brush', rect: {x: 0, y: 0, w: 1, h: 1}, strokes: [...previous, stroke!]})
        }
    }

    function move(event: ReactPointerEvent<HTMLDivElement>) {
        const drag = gesture.current
        if (!drag) return
        const point = clientPointToNormalized(event.clientX, event.clientY, event.currentTarget.getBoundingClientRect())
        if (drag.tool === 'rectangle')
            setSelection({
                tool: 'rectangle',
                rect: normalizeRect(drag.start, point),
                strokes: []
            })
        else if (drag.stroke && draftRef.current) {
            const points = drag.stroke.points
            if (points.length >= 4096) return
            const last = points[points.length - 1]
            if (Math.hypot(point.x - last.x, point.y - last.y) < 0.002) return
            drag.stroke = {...drag.stroke, points: [...points, point]}
            setSelection({...draftRef.current, strokes: [...draftRef.current.strokes.slice(0, -1), drag.stroke]})
        }
    }

    function up(event: ReactPointerEvent<HTMLDivElement>) {
        move(event)
        gesture.current = null
        if (event.currentTarget.hasPointerCapture(event.pointerId))
            event.currentTarget.releasePointerCapture(event.pointerId)
        const selection = draftRef.current
        if (selection?.tool === 'rectangle' && (selection.rect.w < 0.01 || selection.rect.h < 0.01)) setSelection(null)
        else if (selection?.tool === 'brush') void analyze(selection)
    }

    async function chooseReplacement(ref: ComposerRef) {
        const id = activeId
        if (!id || ref.mediaKind !== 'image' || !ref.previewUrl) {
            message.warning(translate('components.canvas.node.video.video.subject.editor.6c980889'))
            return
        }
        if (/^(blob:|data:)/.test(ref.previewUrl)) {
            message.warning(translate('components.canvas.node.video.video.subject.editor.462bfc7e'))
            return
        }
        try {
            const resource = canvasRuntime ? await canvasRuntime.resolveResourceReference(ref) : null
            if (canvasRuntime && resource?.mediaType !== 'IMAGE')
                throw new Error(translate('components.canvas.node.video.video.subject.editor.b45e30af'))
            patchMark(id, {
                replacementUrl: resource?.resourceUrl ?? ref.previewUrl,
                replacementNodeId: ref.nodeId,
                replacementResourceId: resource?.resourceId,
                confirmed: false
            })
        } catch (error) {
            message.error(
                error instanceof Error
                    ? error.message
                    : translate('components.canvas.node.video.video.subject.editor.6272be8f')
            )
        }
    }

    async function upload(file: File) {
        const id = activeId
        if (!id || uploading || !/^image\/(jpeg|png|webp)$/.test(file.type)) {
            message.warning(translate('components.canvas.node.video.video.subject.editor.0ecf185c'))
            return
        }
        setUploading(true)
        try {
            if (canvasRuntime) {
                const resource = await canvasRuntime.uploadResource(file, 'IMAGE')
                if (alive.current)
                    patchMark(id, {
                        replacementUrl: resource.resourceUrl,
                        replacementResourceId: resource.resourceId,
                        replacementNodeId: undefined,
                        confirmed: false
                    })
            } else {
                const url = await uploadImageToOssWithToast(file)
                if (url && alive.current)
                    patchMark(id, {
                        replacementUrl: url,
                        replacementNodeId: undefined,
                        confirmed: false
                    })
            }
        } catch (error) {
            message.error(
                error instanceof Error
                    ? error.message
                    : translate('components.canvas.node.video.video.subject.editor.a2701703')
            )
        } finally {
            if (alive.current) setUploading(false)
        }
    }

    return (
        <Modal
            open
            centered
            footer={null}
            closable={false}
            keyboard={false}
            mask={{closable: false}}
            width="min(1200px, 96vw)"
            afterOpenChange={setOpened}
            className="create-flow-modal subject-modal"
            onCancel={onClose}
        >
            <div
                className="subject nodrag nopan nowheel"
                onKeyDown={(event) => {
                    event.stopPropagation()
                    if ((event.target as HTMLElement).closest('input, textarea, [role=menu]')) return
                    if (event.key === 'Escape') {
                        event.preventDefault()
                        if (draft || busy) cancelDraft()
                        else onClose()
                    }
                }}
            >
                <div className="subject__toolbar" role="toolbar" aria-label={SUBJECT_MODES[mode].label}>
                    <SubjectButton
                        label={translate('components.canvas.node.video.video.subject.editor.8588b18e')}
                        icon={<CloseOutlined />}
                        onClick={onClose}
                    />
                    <strong>
                        {SUBJECT_MODES[mode].label}
                        <small>
                            ({marks.filter((mark) => mark.confirmed).length}/{SUBJECT_LIMIT})
                        </small>
                    </strong>
                    <i />
                    {(['point', 'rectangle', 'brush', 'eraser'] as const).map((value, index) => (
                        <SubjectButton
                            key={value}
                            label={
                                [
                                    translate('components.canvas.node.video.video.subject.editor.5ceb67b4'),
                                    translate('components.canvas.node.video.video.subject.editor.5eef35ca'),
                                    translate('components.canvas.node.video.video.subject.editor.e5ddb044'),
                                    translate('components.canvas.node.video.video.subject.editor.a5b362c6')
                                ][index]
                            }
                            icon={
                                [
                                    <AimOutlined key="p" />,
                                    <BorderOutlined key="r" />,
                                    <HighlightOutlined key="b" />,
                                    <ClearOutlined key="e" />
                                ][index]
                            }
                            onClick={() => {
                                setTool(value)
                                if (value !== 'eraser') setActiveId(null)
                                if (value === 'point' || value === 'rectangle') setSelection(null)
                            }}
                            activeTool={tool === value}
                            disabled={busy || uploading}
                        />
                    ))}
                    {(tool === 'brush' || tool === 'eraser') && (
                        <input
                            aria-label={translate('components.canvas.node.video.video.subject.editor.a1d1bb55')}
                            type="range"
                            min="0.008"
                            max="0.15"
                            step="0.002"
                            value={brushSize}
                            onChange={(event) => setBrushSize(Number(event.target.value))}
                        />
                    )}
                    <i />
                    <SubjectButton
                        label={translate('components.canvas.node.video.video.subject.editor.20c3109a')}
                        icon={<ReloadOutlined />}
                        onClick={() => {
                            cancelDraft()
                            setMarks([])
                            setActiveId(null)
                        }}
                        disabled={uploading}
                    />
                </div>
                <div className="subject__stage" style={{width: `min(100%, calc(58vh * ${ratio}))`, aspectRatio: ratio}}>
                    <video
                        ref={videoRef}
                        crossOrigin={playbackCrossOrigin}
                        src={playbackSrc || undefined}
                        playsInline
                        preload="metadata"
                        onLoadedMetadata={(event) => {
                            const video = event.currentTarget
                            if (!Number.isFinite(video.duration) || !video.videoWidth) return
                            setRatio(video.videoWidth / video.videoHeight)
                            setRange(createVideoClipRange(video.duration))
                            setReady(true)
                        }}
                        onError={() => {
                            if (!opened) return
                            setReady(false)
                            message.error(translate('components.canvas.node.video.video.subject.editor.e9ead158'))
                        }}
                        onTimeUpdate={(event) => {
                            const video = event.currentTarget
                            frameRef.current = video.currentTime
                            setFrame(video.currentTime)
                            if (!video.paused && video.currentTime >= range.endSeconds) {
                                video.pause()
                                video.currentTime = range.endSeconds
                            }
                        }}
                        onPlay={() => setPlaying(true)}
                        onPause={() => setPlaying(false)}
                    />
                    <span className="subject__title">▷ {source.data.title}</span>
                    <div
                        ref={overlayRef}
                        className="subject__overlay"
                        onPointerDown={down}
                        onPointerMove={move}
                        onPointerUp={up}
                        onPointerCancel={() => {
                            gesture.current = null
                            setSelection(null)
                        }}
                    >
                        {marks
                            .filter((mark) => Math.abs(mark.frameSeconds - frame) < 0.12)
                            .map((mark) => {
                                const item = selectedSubject(mark)
                                if (!item) return null
                                return (
                                    <div
                                        key={mark.id}
                                        className={`subject__box${activeId === mark.id ? ' is-active' : ''}`}
                                        style={boxStyle(item.rect)}
                                    >
                                        <button
                                            className="subject__badge"
                                            type="button"
                                            aria-label={translate(
                                                'components.canvas.node.video.video.subject.editor.ccfde7ce',
                                                {p0: marks.indexOf(mark) + 1}
                                            )}
                                            onClick={() => {
                                                setActiveId(mark.id)
                                                setCandidateOpen(false)
                                            }}
                                        >
                                            {marks.indexOf(mark) + 1}
                                        </button>
                                        <button
                                            className="subject__delete"
                                            type="button"
                                            aria-label={translate(
                                                'components.canvas.node.video.video.subject.editor.01ce7e8d',
                                                {p0: marks.indexOf(mark) + 1}
                                            )}
                                            onClick={() => {
                                                setMarks((current) => current.filter((entry) => entry.id !== mark.id))
                                                setActiveId(null)
                                            }}
                                        >
                                            <CloseOutlined />
                                        </button>
                                    </div>
                                )
                            })}
                        {draft?.tool === 'rectangle' || draft?.tool === 'point' ? (
                            <div className="subject__draft" style={boxStyle(draft.rect)} />
                        ) : null}
                        {draft?.strokes.length ? (
                            <svg
                                className="subject__paint"
                                viewBox={`0 0 ${ratio * 1000} 1000`}
                                preserveAspectRatio="none"
                            >
                                <defs>
                                    <mask id={`subject-mask-${source.id}`}>
                                        <rect width="100%" height="100%" fill="black" />
                                        {draft.strokes.map((stroke, index) =>
                                            stroke.points.length === 1 ? (
                                                <circle
                                                    key={index}
                                                    cx={stroke.points[0].x * ratio * 1000}
                                                    cy={stroke.points[0].y * 1000}
                                                    r={stroke.size * Math.min(ratio, 1) * 500}
                                                    fill={stroke.tool === 'eraser' ? 'black' : 'white'}
                                                />
                                            ) : (
                                                <polyline
                                                    key={index}
                                                    points={stroke.points
                                                        .map((point) => `${point.x * ratio * 1000},${point.y * 1000}`)
                                                        .join(' ')}
                                                    fill="none"
                                                    stroke={stroke.tool === 'eraser' ? 'black' : 'white'}
                                                    strokeWidth={stroke.size * Math.min(ratio, 1) * 1000}
                                                    strokeLinecap="round"
                                                    strokeLinejoin="round"
                                                />
                                            )
                                        )}
                                    </mask>
                                </defs>
                                <rect
                                    width="100%"
                                    height="100%"
                                    fill="var(--ant-color-primary)"
                                    opacity="0.65"
                                    mask={`url(#subject-mask-${source.id})`}
                                />
                            </svg>
                        ) : null}
                        {busy && (
                            <div className="subject__analysis" role="status">
                                <span className="node-card__loader" />
                                {translate('components.canvas.node.video.video.subject.editor.14eb675c')}
                            </div>
                        )}
                        {draft?.tool === 'rectangle' && !busy && (
                            <div
                                className="subject__draft-actions"
                                style={{
                                    left: `clamp(48px, ${(draft.rect.x + draft.rect.w / 2) * 100}%, calc(100% - 48px))`,
                                    top: `clamp(4px, calc(${(draft.rect.y + draft.rect.h) * 100}% + 8px), calc(100% - 48px))`
                                }}
                            >
                                <SubjectButton
                                    label={translate('components.canvas.node.video.video.subject.editor.ed7bead6')}
                                    icon={<CloseOutlined />}
                                    onClick={() => setSelection(null)}
                                />
                                <SubjectButton
                                    label={translate('components.canvas.node.video.video.subject.editor.b004bd16')}
                                    icon={<CheckOutlined />}
                                    onClick={() => void analyze(draft)}
                                />
                            </div>
                        )}
                        {active && candidate && Math.abs(active.frameSeconds - frame) < 0.12 && (
                            <div
                                className="subject__region-menu"
                                style={{
                                    left: `min(${candidate.rect.x * 100}%, max(0px, calc(100% - 430px)))`,
                                    top: `min(${candidate.rect.y * 100}%, max(0px, calc(100% - 100px)))`
                                }}
                            >
                                <CanvasDropdownPopover
                                    open={candidateOpen}
                                    onOpenChange={setCandidateOpen}
                                    placement="bottomLeft"
                                    ariaLabel={translate('components.canvas.node.video.video.subject.editor.dbced092')}
                                    activeKey={active.candidateId}
                                    items={active.candidates.map((item) => ({
                                        key: item.id,
                                        label: item.label
                                    }))}
                                    onSelect={(id) =>
                                        patchMark(active.id, {
                                            candidateId: id,
                                            confirmed: false
                                        })
                                    }
                                    trigger={<button type="button">♙ {candidate.label}⌄</button>}
                                    getPopupContainer={(trigger) => trigger.closest('.subject') as HTMLElement}
                                />
                                {mode === 'modify' && (
                                    <input
                                        aria-label={translate(
                                            'components.canvas.node.video.video.subject.editor.619c91da'
                                        )}
                                        placeholder={translate(
                                            'components.canvas.node.video.video.subject.editor.9fd06f9f'
                                        )}
                                        maxLength={1000}
                                        value={active.instruction}
                                        onChange={(event) =>
                                            patchMark(active.id, {
                                                instruction: event.target.value,
                                                confirmed: false
                                            })
                                        }
                                    />
                                )}
                                {mode === 'replace' && (
                                    <CanvasDropdownPopover
                                        open={replacementOpen}
                                        onOpenChange={setReplacementOpen}
                                        placement="bottom"
                                        ariaLabel={translate(
                                            'components.canvas.node.video.video.subject.editor.d0eb69b2'
                                        )}
                                        items={[
                                            {
                                                key: 'upload',
                                                label: translate(
                                                    'components.canvas.node.video.video.subject.editor.d4c70a95'
                                                )
                                            },
                                            {
                                                key: 'asset',
                                                label: translate(
                                                    'components.canvas.node.video.video.subject.editor.2cd6400a'
                                                )
                                            }
                                        ]}
                                        onSelect={(key) =>
                                            key === 'upload' ? fileRef.current?.click() : setLibraryOpen(true)
                                        }
                                        trigger={
                                            <button
                                                type="button"
                                                aria-label={translate(
                                                    'components.canvas.node.video.video.subject.editor.d0eb69b2'
                                                )}
                                                disabled={uploading}
                                            >
                                                {active.replacementUrl ? (
                                                    <img
                                                        src={active.replacementUrl}
                                                        alt={translate(
                                                            'components.canvas.node.video.video.subject.editor.df7bd708'
                                                        )}
                                                    />
                                                ) : (
                                                    translate(
                                                        'components.canvas.node.video.video.subject.editor.fc006c4e'
                                                    )
                                                )}
                                            </button>
                                        }
                                        getPopupContainer={(trigger) => trigger.closest('.subject') as HTMLElement}
                                    />
                                )}
                                <SubjectButton
                                    label={translate('components.canvas.node.video.video.subject.editor.5019948e')}
                                    icon={<CheckOutlined />}
                                    onClick={() => {
                                        patchMark(active.id, {confirmed: true})
                                        setActiveId(null)
                                    }}
                                    disabled={
                                        uploading ||
                                        (mode === 'modify' && !active.instruction.trim()) ||
                                        (mode === 'replace' && !active.replacementUrl)
                                    }
                                />
                            </div>
                        )}
                    </div>
                </div>
                <div className="subject__playback">
                    <SubjectButton
                        label={
                            playing
                                ? translate('components.canvas.node.video.video.subject.editor.706a8603')
                                : translate('components.canvas.node.video.video.subject.editor.6b0c37a1')
                        }
                        icon={playing ? <PauseOutlined /> : <CaretRightOutlined />}
                        onClick={() => {
                            const video = videoRef.current
                            if (!video) return
                            if (playing) video.pause()
                            else {
                                setActiveId(null)
                                if (frame < range.startSeconds || frame >= range.endSeconds)
                                    video.currentTime = range.startSeconds
                                void video
                                    .play()
                                    .catch(() =>
                                        message.warning(
                                            translate('components.canvas.node.video.video.subject.editor.4605fd1a')
                                        )
                                    )
                            }
                        }}
                        disabled={!ready || busy || Boolean(draft)}
                    />
                    <input
                        type="range"
                        aria-label={translate('components.canvas.node.video.video.subject.editor.df7b5292')}
                        min="0"
                        max={range.durationSeconds}
                        step="0.01"
                        value={frame}
                        disabled={!ready || busy}
                        onChange={(event) => seek(Number(event.target.value))}
                    />
                    <span>
                        {translate('components.canvas.node.video.video.subject.editor.8e85e49d', {
                            p0: frame.toFixed(2),
                            p1: range.durationSeconds.toFixed(2)
                        })}
                    </span>
                </div>
                <div className="subject__bottom" aria-busy={busy}>
                    <div className="subject__timeline">
                        {opened && ready ? (
                            <StudioVideoClipTimeline
                                videoUrl={source.data.mediaUrl!}
                                value={range}
                                showCount={false}
                                playheadSeconds={frame}
                                onChange={changeRange}
                            />
                        ) : (
                            <div className="subject__timeline-loading" role="status">
                                {translate('components.canvas.node.video.video.subject.editor.7be10f93')}
                            </div>
                        )}
                        <div className="subject__markers">
                            {marks.map((mark, index) => (
                                <button
                                    key={mark.id}
                                    type="button"
                                    aria-label={translate(
                                        'components.canvas.node.video.video.subject.editor.0bd544ab',
                                        {p0: index + 1}
                                    )}
                                    style={{left: `${(mark.frameSeconds / range.durationSeconds) * 100}%`}}
                                    onClick={() => {
                                        if (busy) return
                                        seek(mark.frameSeconds)
                                        setActiveId(mark.id)
                                    }}
                                >
                                    {index + 1}
                                </button>
                            ))}
                        </div>
                    </div>
                    <CanvasTooltip
                        title={
                            problem ||
                            (mode === 'modify' || mode === 'replace'
                                ? translate('components.canvas.node.video.video.subject.editor.e5d5f8ff')
                                : translate('components.canvas.node.video.video.subject.editor.9da05f57'))
                        }
                    >
                        <button
                            className="subject__submit"
                            type="button"
                            aria-label={
                                mode === 'modify' || mode === 'replace'
                                    ? translate('components.canvas.node.video.video.subject.editor.e5d5f8ff')
                                    : translate('components.canvas.node.video.video.subject.editor.9da05f57')
                            }
                            disabled={Boolean(problem)}
                            onClick={() => {
                                if (
                                    problem ||
                                    confirming.current ||
                                    useUiStore.getState().scopeKey !== scopeKey.current
                                )
                                    return
                                confirming.current = true
                                void onConfirm(structuredClone(edit)).finally(() => {
                                    confirming.current = false
                                })
                            }}
                        >
                            {mode === 'modify' || mode === 'replace' ? (
                                translate('components.canvas.node.video.video.subject.editor.276b46df')
                            ) : (
                                <ArrowUpOutlined />
                            )}
                        </button>
                    </CanvasTooltip>
                </div>
                <p className="subject__hint">
                    {translate('components.canvas.node.video.video.subject.editor.76f24328', {
                        p0: (problem || translate('components.canvas.node.video.video.subject.editor.9044b670')) ?? ''
                    })}
                </p>
                <input
                    ref={fileRef}
                    hidden
                    type="file"
                    accept="image/jpeg,image/png,image/webp"
                    onChange={(event) => {
                        const file = event.target.files?.[0]
                        event.target.value = ''
                        if (file) void upload(file)
                    }}
                />
                {libraryOpen && (
                    <StudioAssetLibraryModal
                        open
                        onOpenChange={setLibraryOpen}
                        nodes={nodes}
                        assets={assets}
                        projectId={Number(projectId) || 0}
                        episodeId={episodeId == null ? null : Number(episodeId)}
                        onSelect={(ref) => void chooseReplacement(ref)}
                    />
                )}
            </div>
        </Modal>
    )
}
