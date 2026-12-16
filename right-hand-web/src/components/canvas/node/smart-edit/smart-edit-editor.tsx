'use client'

import {useTranslation} from '@/locales'
import {type KeyboardEvent, useCallback, useEffect, useMemo, useRef} from 'react'
import {Button, Dropdown, Slider, Tooltip} from 'antd'
import {useTheme} from '@/styles/antd-style'
import {
    CaretRightOutlined,
    DownloadOutlined,
    LoadingOutlined,
    PauseOutlined,
    RedoOutlined,
    ScissorOutlined,
    UndoOutlined
} from '@ant-design/icons'
import type {CanvasNode, SmartEditCommand} from '@/types'
import {useUiStore} from '@/stores/canvas/ui'
import {
    closeSmartEditEditor,
    dispatchSmartEdit,
    notifySmartEdit,
    travelSmartEditHistory,
    useSmartEdit
} from '@/stores/canvas/smart-edit'
import {canSplitSmartEdit, SMART_EDIT_PIXELS_PER_SECOND, smartEditClock} from '@/utils/studio/smart-edit-playback'
import {findSmartEditItem} from '@/utils/studio/smart-edit-commands'
import {readSmartEditMediaDuration} from '@/utils/studio/smart-edit-job'
import {smartEditSources} from '@/utils/studio/smart-edit'
import {createId} from '@/utils/studio/graph'
import {useSmartEditLock} from '@/hooks/studio/use-smart-edit-lock'
import {useSmartEditComposeWatcher, useSmartEditExport} from '@/hooks/studio/use-smart-edit-export'
import {useSmartEditSourceTimeline} from '@/hooks/studio/use-smart-edit-source-timeline'
import {SmartEditShell} from './smart-edit-shell'
import {SmartEditPreview} from './smart-edit-preview'
import {SmartEditTracks} from './smart-edit-tracks'
import {SmartEditInspector} from './smart-edit-inspector'
import './smart-edit-editor-styles'

export default function SmartEditEditorHost({scopeKey, readOnly = false}: {scopeKey: string; readOnly?: boolean}) {
    const nodeId = useSmartEdit((state) => state.nodeId)
    const node = useUiStore((state) => state.nodes.find((item) => item.id === nodeId))
    const selected = useUiStore((state) => state.selectedNodeIds)
    const workspaceScope = useUiStore((state) => state.scopeKey)
    const editorScope = useSmartEdit((state) => state.scopeKey)
    const session = useSmartEdit((state) => state.session)
    const exports = useSmartEditExport(scopeKey)
    useSmartEditComposeWatcher(scopeKey)
    useEffect(() => {
        if (nodeId && (workspaceScope !== scopeKey || !node || !selected.includes(nodeId))) closeSmartEditEditor()
    }, [node, nodeId, scopeKey, selected, workspaceScope])
    useEffect(() => () => closeSmartEditEditor(), [scopeKey])
    if (!node?.data.smartEdit || workspaceScope !== scopeKey || editorScope !== scopeKey) return null
    return (
        <SmartEditEditor
            key={`${scopeKey}:${node.id}:${session}`}
            node={node}
            scopeKey={scopeKey}
            readOnly={readOnly}
            exports={exports}
        />
    )
}

function SmartEditEditor({
    node,
    scopeKey,
    readOnly,
    exports
}: {
    node: CanvasNode
    scopeKey: string
    readOnly: boolean
    exports: ReturnType<typeof useSmartEditExport>
}) {
    const translate = useTranslation()
    const {colorWhite} = useTheme()
    const time = useSmartEdit((state) => state.playheadSeconds)
    const playing = useSmartEdit((state) => state.playing)
    const buffering = useSmartEdit((state) => state.buffering)
    const closing = useSmartEdit((state) => state.closing)
    const session = useSmartEdit((state) => state.session)
    const selected = useSmartEdit((state) => state.selectedClipId)
    const history = useSmartEdit((state) => state.histories[node.id])
    const progress = useSmartEdit((state) => state.exportProgress[`${scopeKey}:${node.id}`])
    const composeProgress = useSmartEdit((state) => state.composeProgress[`${scopeKey}:${node.id}`])
    const lock = useSmartEditLock(node.id, !readOnly)
    const readOnlyContent =
        readOnly || lock.readOnly || Boolean(node.data.smartEdit!.jobId) || progress !== undefined || closing
    const sourceTimeline = useSmartEditSourceTimeline(node, !readOnlyContent)
    const edit = sourceTimeline.edit
    const disabled = readOnlyContent || sourceTimeline.loading || Boolean(sourceTimeline.error)
    const overlayRead = useRef<AbortController | null>(null)
    useEffect(() => {
        if (disabled) overlayRead.current?.abort()
        return () => overlayRead.current?.abort()
    }, [disabled, node.id, scopeKey, session])
    const titleKey = useUiStore((state) => {
        const ids = new Set(
            [...edit.timeline.videoClips, ...edit.timeline.overlayClips, ...edit.timeline.audioClips].map(
                (clip) => clip.sourceNodeId
            )
        )
        return JSON.stringify(
            Object.fromEntries(
                state.nodes
                    .filter((candidate) => ids.has(candidate.id))
                    .map((candidate) => [
                        candidate.id,
                        candidate.data.title ||
                            translate('components.canvas.node.smart.edit.smart.edit.editor.be96c6a3')
                    ])
            )
        )
    })
    const titles = useMemo((): Record<string, string> => JSON.parse(titleKey), [titleKey])
    const item = findSmartEditItem(edit.timeline, selected)
    const videoIndex =
        item && 'track' in item && item.track === 'video'
            ? edit.timeline.videoClips.findIndex((clip) => clip.id === item.id)
            : null
    const command = useCallback(
        (value: SmartEditCommand) => {
            if (!disabled) dispatchSmartEdit(node.id, value)
        },
        [disabled, node.id]
    )
    const togglePlayback = useCallback(
        () =>
            useSmartEdit.setState((state) => ({
                playing: !state.playing,
                playheadSeconds: state.playheadSeconds >= edit.timeline.durationSeconds ? 0 : state.playheadSeconds
            })),
        [edit.timeline.durationSeconds]
    )
    useEffect(() => {
        if (!playing || buffering || sourceTimeline.loading) return
        const started = performance.now(),
            from = useSmartEdit.getState().playheadSeconds
        let frame = 0
        const tick = () => {
            const next = Math.min(edit.timeline.durationSeconds, from + (performance.now() - started) / 1000)
            useSmartEdit.setState({playheadSeconds: next, playing: next < edit.timeline.durationSeconds})
            if (next < edit.timeline.durationSeconds) frame = requestAnimationFrame(tick)
        }
        frame = requestAnimationFrame(tick)
        return () => cancelAnimationFrame(frame)
    }, [buffering, edit.timeline.durationSeconds, playing, sourceTimeline.loading])
    const split = (mode: 'at' | 'keepAfter' | 'keepBefore') => {
        if (item) command({type: 'splitClip', clipId: item.id, atSeconds: time, mode})
    }
    const handleKeyDown = (event: KeyboardEvent<HTMLElement>) => {
        if ((event.target as HTMLElement).closest('input, textarea, select, [contenteditable=true]')) return
        if (event.code === 'Space' && !(event.target as HTMLElement).closest('button,[role=slider]')) {
            event.preventDefault()
            if (!sourceTimeline.loading && !sourceTimeline.error) togglePlayback()
        }
        if ((event.ctrlKey || event.metaKey) && event.key.toLowerCase() === 'z') {
            event.preventDefault()
            if (!disabled) travelSmartEditHistory(node.id, event.shiftKey ? 'redo' : 'undo')
        }
    }
    const add = async (key: string) => {
        if (disabled) return
        if (key === 'subtitle' || key === 'text') {
            const cue = {
                id: createId(key),
                timelineStartSeconds: time,
                durationSeconds: 3,
                text:
                    key === 'text'
                        ? translate('components.canvas.node.smart.edit.smart.edit.editor.9d64c3a8')
                        : translate('components.canvas.node.smart.edit.smart.edit.editor.c3674cb6')
            }
            command(
                key === 'text'
                    ? {
                          type: 'addText',
                          item: {
                              ...cue,
                              fontSize: 48,
                              color: colorWhite,
                              rect: {x: 0.1, y: 0.25, w: 0.8, h: 0.25},
                              animation: 'none'
                          }
                      }
                    : {type: 'addSubtitle', cue}
            )
            useSmartEdit.setState({selectedClipId: cue.id})
            return
        }
        const source = useUiStore.getState().nodes.find((candidate) => candidate.id === key)
        if (!source || source.data.kind !== 'video' || overlayRead.current) return
        const controller = new AbortController()
        overlayRead.current = controller
        try {
            const duration = await readSmartEditMediaDuration(source, controller.signal)
            const workspace = useUiStore.getState(),
                editor = useSmartEdit.getState()
            if (
                controller.signal.aborted ||
                workspace.scopeKey !== scopeKey ||
                editor.nodeId !== node.id ||
                editor.session !== session ||
                workspace.nodes.find((item) => item.id === source.id)?.data.mediaUrl !== source.data.mediaUrl
            )
                return
            command({
                type: 'addVideoClip',
                clip: {
                    id: createId('overlay'),
                    track: 'overlay',
                    sourceNodeId: source.id,
                    sourceUrl: source.data.mediaUrl!,
                    sourceResourceId: source.data.canvasPrimaryResourceId || source.data.canvasResourceIds?.[0],
                    sourceDurationSeconds: duration,
                    timelineStartSeconds: time,
                    range: {startSeconds: 0, endSeconds: duration},
                    volume: 0
                }
            })
        } catch (error) {
            if (!controller.signal.aborted)
                notifySmartEdit(
                    node.id,
                    'error',
                    error instanceof Error
                        ? error.message
                        : translate('components.canvas.node.smart.edit.smart.edit.editor.99bf78a0'),
                    scopeKey
                )
        } finally {
            if (overlayRead.current === controller) overlayRead.current = null
        }
    }
    const sources = smartEditSources(node.id, useUiStore.getState().nodes, useUiStore.getState().edges).filter(
        (source) => source.data.kind === 'video'
    )
    const exportItems = [
        {
            key: 'local',
            label: translate('components.canvas.node.smart.edit.smart.edit.editor.bf3365be')
        },
        {
            key: 'canvas',
            label: translate('components.canvas.node.smart.edit.smart.edit.editor.ff22e439')
        },
        {
            key: 'fcpxml',
            label: translate('components.canvas.node.smart.edit.smart.edit.editor.7f9b86d3')
        },
        ...(edit.composeDownload
            ? [
                  {type: 'divider' as const},
                  {
                      key: 'last',
                      label: translate('components.canvas.node.smart.edit.smart.edit.editor.e8d9259c')
                  }
              ]
            : [])
    ]
    const exportMenu = (
        <Dropdown
            menu={{
                items: exportItems,
                onClick: ({key}) =>
                    key === 'last'
                        ? exports.downloadLast(node.id)
                        : void exports.start(node.id, key as 'local' | 'canvas' | 'fcpxml')
            }}
            disabled={disabled}
        >
            <Button
                size="small"
                aria-label={translate('components.canvas.node.smart.edit.smart.edit.editor.19b494fe')}
                icon={<DownloadOutlined />}
                disabled={disabled}
            >
                {translate('components.canvas.node.smart.edit.smart.edit.editor.19b494fe')}
            </Button>
        </Dropdown>
    )
    const exportControl =
        progress !== undefined ? (
            <Button size="small" onClick={() => exports.cancel(node.id)}>
                {translate('components.canvas.node.smart.edit.smart.edit.editor.652b4a0a', {p0: progress ?? ''})}
            </Button>
        ) : edit.compose ? (
            <Tooltip title={translate('components.canvas.node.smart.edit.smart.edit.editor.e0b899c5')}>
                <Button size="small" disabled={readOnly || lock.readOnly} onClick={() => exports.cancel(node.id)}>
                    {translate('components.canvas.node.smart.edit.smart.edit.editor.652b4a0a', {
                        p0: composeProgress ?? 0
                    })}
                </Button>
            </Tooltip>
        ) : (
            exportMenu
        )
    return (
        <SmartEditShell
            title={node.data.title}
            onKeyDown={handleKeyDown}
            preview={
                sourceTimeline.loading ? (
                    <div className="smart-edit-editor__loading" role="status">
                        <LoadingOutlined spin />
                        <span>{translate('components.canvas.node.smart.edit.smart.edit.editor.6c8d14ef')}</span>
                    </div>
                ) : sourceTimeline.error ? (
                    <div className="smart-edit-editor__loading" role="alert">
                        <span>{sourceTimeline.error}</span>
                        <Button onClick={sourceTimeline.retry}>
                            {translate('components.canvas.node.smart.edit.smart.edit.editor.1693e3db')}
                        </Button>
                    </div>
                ) : (
                    <SmartEditPreview
                        nodeId={node.id}
                        edit={edit}
                        aspectRatio={node.data.generationOptions?.aspectRatio}
                    />
                )
            }
        >
            <section className="smart-edit-editor__dock" tabIndex={-1}>
                {sourceTimeline.loading ||
                sourceTimeline.appending ||
                sourceTimeline.error ||
                sourceTimeline.appendError ? (
                    <div className="smart-edit-editor__notice" role="status">
                        {sourceTimeline.loading || sourceTimeline.appending
                            ? translate('components.canvas.node.smart.edit.smart.edit.editor.e4e6deba')
                            : sourceTimeline.error || sourceTimeline.appendError}
                        {!sourceTimeline.appending && (sourceTimeline.error || sourceTimeline.appendError) ? (
                            <Button size="small" onClick={sourceTimeline.retry}>
                                {translate('components.canvas.node.smart.edit.smart.edit.editor.5894a012')}
                            </Button>
                        ) : null}
                    </div>
                ) : null}
                {lock.message || edit.jobId ? (
                    <div role="status" className="smart-edit-editor__notice">
                        {lock.message || translate('components.canvas.node.smart.edit.smart.edit.editor.783f1b23')}
                    </div>
                ) : null}
                <div className="smart-edit-editor__toolbar">
                    <div className="smart-edit-editor__group">
                        <Tooltip title={translate('components.canvas.node.smart.edit.smart.edit.editor.041da4d4')}>
                            <Button
                                size="small"
                                aria-label={translate('components.canvas.node.smart.edit.smart.edit.editor.041da4d4')}
                                icon={<UndoOutlined />}
                                disabled={disabled || !history?.past.length}
                                onClick={() => travelSmartEditHistory(node.id, 'undo')}
                            />
                        </Tooltip>
                        <Tooltip title={translate('components.canvas.node.smart.edit.smart.edit.editor.57d02f90')}>
                            <Button
                                size="small"
                                aria-label={translate('components.canvas.node.smart.edit.smart.edit.editor.57d02f90')}
                                icon={<RedoOutlined />}
                                disabled={disabled || !history?.future.length}
                                onClick={() => travelSmartEditHistory(node.id, 'redo')}
                            />
                        </Tooltip>
                        <Button
                            size="small"
                            aria-label={translate('components.canvas.node.smart.edit.smart.edit.editor.9827b51d')}
                            icon={<ScissorOutlined />}
                            disabled={disabled || !canSplitSmartEdit(item, time)}
                            onClick={() => split('at')}
                        >
                            {translate('components.canvas.node.smart.edit.smart.edit.editor.9827b51d')}
                        </Button>
                        <Tooltip title={translate('components.canvas.node.smart.edit.smart.edit.editor.511af8ac')}>
                            <Button
                                size="small"
                                aria-label={translate('components.canvas.node.smart.edit.smart.edit.editor.e4d6bc4e')}
                                disabled={disabled || !canSplitSmartEdit(item, time)}
                                onClick={() => split('keepAfter')}
                            >
                                {translate('components.canvas.node.smart.edit.smart.edit.editor.e4d6bc4e')}
                            </Button>
                        </Tooltip>
                        <Tooltip title={translate('components.canvas.node.smart.edit.smart.edit.editor.48b7d689')}>
                            <Button
                                size="small"
                                aria-label={translate('components.canvas.node.smart.edit.smart.edit.editor.79e3a638')}
                                disabled={disabled || !canSplitSmartEdit(item, time)}
                                onClick={() => split('keepBefore')}
                            >
                                {translate('components.canvas.node.smart.edit.smart.edit.editor.79e3a638')}
                            </Button>
                        </Tooltip>
                    </div>
                    <div className="smart-edit-editor__transport">
                        <time>{smartEditClock(time)}</time>
                        <Button
                            size="small"
                            aria-label={
                                playing
                                    ? translate('components.canvas.node.smart.edit.smart.edit.editor.706a8603')
                                    : translate('components.canvas.node.smart.edit.smart.edit.editor.556ae3cc')
                            }
                            disabled={sourceTimeline.loading || Boolean(sourceTimeline.error)}
                            icon={playing ? <PauseOutlined /> : <CaretRightOutlined />}
                            onClick={togglePlayback}
                        />
                        <time>{smartEditClock(edit.timeline.durationSeconds)}</time>
                    </div>
                    <div className="smart-edit-editor__group">
                        <Button
                            size="small"
                            aria-label={translate('components.canvas.node.smart.edit.smart.edit.editor.d7ff38f7')}
                            type={edit.snapping ? 'primary' : 'default'}
                            aria-pressed={edit.snapping}
                            disabled={disabled}
                            onClick={() =>
                                command({
                                    type: 'setSnapping',
                                    enabled: !edit.snapping
                                })
                            }
                        >
                            {translate('components.canvas.node.smart.edit.smart.edit.editor.d7ff38f7')}
                        </Button>
                        <Button
                            size="small"
                            aria-label={translate('components.canvas.node.smart.edit.smart.edit.editor.32a98056')}
                            disabled={disabled || edit.timelineZoom <= 0.25}
                            onClick={() => command({type: 'setTimelineZoom', zoom: edit.timelineZoom - 0.25})}
                        >
                            −
                        </Button>
                        <Slider
                            ariaLabelForHandle={translate(
                                'components.canvas.node.smart.edit.smart.edit.editor.141869b2'
                            )}
                            className="smart-edit-editor__zoom"
                            min={0.25}
                            max={4}
                            step={0.05}
                            value={edit.timelineZoom}
                            disabled={disabled}
                            onChange={(zoom) => command({type: 'setTimelineZoom', zoom})}
                        />
                        <Button
                            size="small"
                            aria-label={translate('components.canvas.node.smart.edit.smart.edit.editor.e17ed891')}
                            disabled={disabled || edit.timelineZoom >= 4}
                            onClick={() => command({type: 'setTimelineZoom', zoom: edit.timelineZoom + 0.25})}
                        >
                            ＋
                        </Button>
                        <Button
                            size="small"
                            disabled={disabled}
                            onClick={(event) => {
                                const width =
                                    event.currentTarget.closest('section')?.querySelector('.smart-edit-tracks__scroll')
                                        ?.clientWidth || 600
                                command({
                                    type: 'setTimelineZoom',
                                    zoom:
                                        width /
                                        (Math.max(10, edit.timeline.durationSeconds + 2) * SMART_EDIT_PIXELS_PER_SECOND)
                                })
                            }}
                        >
                            {translate('components.canvas.node.smart.edit.smart.edit.editor.f700da47')}
                        </Button>
                        {exportControl}
                    </div>
                </div>
                <div className="smart-edit-editor__content">
                    <div className="smart-edit-editor__timeline">
                        <div className="smart-edit-editor__lane-tools">
                            <span>
                                {translate('components.canvas.node.smart.edit.smart.edit.editor.f03b0ab9')}
                                <small>
                                    {translate('components.canvas.node.smart.edit.smart.edit.editor.8af9507a')}
                                </small>
                            </span>
                            <Dropdown
                                disabled={disabled}
                                menu={{
                                    items: [
                                        {
                                            key: 'subtitle',
                                            label: translate(
                                                'components.canvas.node.smart.edit.smart.edit.editor.aa401a9a'
                                            )
                                        },
                                        {
                                            key: 'text',
                                            label: translate(
                                                'components.canvas.node.smart.edit.smart.edit.editor.5e28f644'
                                            )
                                        },
                                        {
                                            key: 'overlay-menu',
                                            label: translate(
                                                'components.canvas.node.smart.edit.smart.edit.editor.ab469bc1'
                                            ),
                                            disabled: !sources.length,
                                            children: sources.map((source) => ({
                                                key: source.id,
                                                label: source.data.title
                                            }))
                                        }
                                    ],
                                    onClick: ({key}) => void add(key)
                                }}
                            >
                                <Button size="small" disabled={disabled}>
                                    {translate('components.canvas.node.smart.edit.smart.edit.editor.7ec981d8')}
                                </Button>
                            </Dropdown>
                        </div>
                        <SmartEditTracks edit={edit} disabled={disabled} titles={titles} command={command} />
                    </div>
                    <SmartEditInspector
                        item={item}
                        disabled={disabled}
                        command={command}
                        videoIndex={videoIndex}
                        videoCount={edit.timeline.videoClips.length}
                    />
                </div>
            </section>
        </SmartEditShell>
    )
}
