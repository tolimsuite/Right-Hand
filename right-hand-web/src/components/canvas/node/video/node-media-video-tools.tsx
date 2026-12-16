'use client'

import {useTranslation} from '@/locales'
import {requestNodeToolFocus} from '@/utils/studio/canvas-focus'

import {type ReactNode, useCallback, useState} from 'react'
import {StudioChromeIcon, type StudioChromeIconName} from '@/components/studio/theme/studio-chrome-icon'
import {
    AudioOutlined,
    BorderOutlined,
    ClearOutlined,
    HighlightOutlined,
    ScissorOutlined,
    SoundOutlined,
    ThunderboltOutlined,
    ToolOutlined
} from '@ant-design/icons'
import {message} from 'antd'
import {useUiStore} from '@/stores/canvas/ui'
import {useUserStore} from '@/stores/canvas/user'
import {acknowledgeDepthIntro, createDepthNodeData, hasSeenDepthIntro} from '@/utils/studio/video-depth'
import {VideoDepthIntro} from './video-depth-intro'
import type {CanvasNode, VideoAudioTool, VideoSubtitleMode} from '@/types'
import {placeNodeWithoutOverlap, toNodeRect} from '@/utils/studio/node-placement'
import {createVideoClipRange} from '@/utils/studio/video-clip'
import {videoOperationPromptLead} from '@/utils/studio/video-operation-prompt'
import {nodeToComposerRef} from '@/utils/studio/reference-picker'
import {type CanvasDropdownItem, CanvasDropdownPopover} from '../../chrome/canvas-dropdown-menu'
import {CanvasToolbarButton} from '../../chrome/canvas-toolbar-button'
import {runVideoAudioOperation} from '@/hooks/studio/use-video-audio-operation'
import {videoAudioToolDefinition} from '@/utils/studio/video-audio-tool'
import {VideoSubjectEditor} from './video-subject-editor'
import type {VideoSubjectEdit, VideoSubjectMode} from '@/types/video-subject'
import {SUBJECT_MODES, subjectEditPrompt, subjectEditRefs} from '@/utils/studio/video-subject'
import {useVideoOperation} from '@/hooks/studio/use-video-operation'
import {useCanvasProjectRuntime} from '@/components/studio/free/canvas-project-runtime-context'
import {runCanvasVideoAudioSeparation} from '@/hooks/studio/run-canvas-video-audio-separation'
import {confirmCanvasVideoToolQuote} from '@/hooks/studio/quote-canvas-video-tool-selection'
import {canvasResourceMatchesNodeMedia} from '@/utils/canvas/canvas-current-result-resource'

type VideoToolMenu = 'remove' | 'edit' | 'reshoot' | 'motion' | 'subject'
const SUBJECT_ICONS: Record<VideoSubjectMode, StudioChromeIconName> = {
    remove: 'subjectRemove',
    modify: 'subjectModify',
    replace: 'subjectReplace',
    matting: 'subjectMatting'
}
const audioSubmissionKeys = new Set<string>()

export function NodeMediaVideoTools({node}: {node: CanvasNode}) {
    const translate = useTranslation()
    const addNode = useUiStore((state) => state.addNode)
    const addConnection = useUiStore((state) => state.addConnection)
    const selectNodes = useUiStore((state) => state.selectNodes)
    const deriveVideoAudioPair = useUiStore((state) => state.deriveVideoAudioPair)
    const openVideoEditSession = useUiStore((state) => state.openVideoEditSession)
    const openVideoClipSession = useUiStore((state) => state.openVideoClipSession)
    const [menuOpen, setMenuOpen] = useState<VideoToolMenu | null>(null)
    const videoOperation = useVideoOperation()
    const canvasRuntime = useCanvasProjectRuntime()
    const [subjectSession, setSubjectSession] = useState<{source: CanvasNode; mode: VideoSubjectMode} | null>(null)
    const userId = useUserStore((state) => state.user?.id)
    const [introFor, setIntroFor] = useState<{nodeId: string; userId: typeof userId} | null>(null)
    const introOpen = menuOpen === 'motion' && introFor?.nodeId === node.id && introFor.userId === userId

    const focusNode = useCallback((nodeId: string) => {
        window.requestAnimationFrame(() => {
            requestNodeToolFocus(nodeId)
        })
    }, [])

    const createDerivedNode = useCallback(
        (data: Parameters<typeof addNode>[2]) => {
            const occupied = useUiStore.getState().nodes.map((item) => toNodeRect(item))
            const position = placeNodeWithoutOverlap(
                {x: node.position.x + 350, y: node.position.y},
                {width: 320, height: 180},
                occupied
            )
            const targetId = addNode('video', position, data)
            addConnection({source: node.id, target: targetId, sourceHandle: null, targetHandle: null}, 'reference')
            selectNodes([targetId])
            focusNode(targetId)
            return targetId
        },
        [addConnection, addNode, focusNode, node.id, node.position.x, node.position.y, selectNodes]
    )

    const startHd = useCallback(() => {
        if (!node.data.mediaUrl) {
            message.warning(translate('components.canvas.node.video.node.media.video.tools.bf5fd8f3'))
            return
        }
        createDerivedNode({
            title: translate('components.canvas.node.video.node.media.video.tools.f5e34021'),
            subtitle: translate('components.canvas.node.video.node.media.video.tools.9ff1ba15', {
                p0: node.data.title ?? ''
            }),
            zoneId: node.data.zoneId,
            status: 'empty',
            mediaKind: 'video',
            videoPurpose: 'hd',
            composerHidden: false,
            storyboardId: node.data.storyboardId,
            videoToolOptions: {
                sourceNodeId: node.id,
                resolution: '1080',
                interpolationMode: 'none',
                frameRate: 60,
                slowMotionFactor: 1
            },
            resultSummary: translate('components.canvas.node.video.node.media.video.tools.344fda82')
        })
    }, [createDerivedNode, node, translate])

    const startSubtitleRemoval = useCallback(
        (mode: VideoSubtitleMode) => {
            if (!node.data.mediaUrl) {
                message.warning(translate('components.canvas.node.video.node.media.video.tools.bf5fd8f3'))
                return
            }
            setMenuOpen(null)
            selectNodes([node.id])
            openVideoEditSession({nodeId: node.id, mode})
            focusNode(node.id)
        },
        [focusNode, node, openVideoEditSession, selectNodes, translate]
    )

    const startReshoot = useCallback(() => {
        if (!node.data.mediaUrl) {
            message.warning(translate('components.canvas.node.video.node.media.video.tools.bf5fd8f3'))
            return
        }
        setMenuOpen(null)
        const promptContext = videoOperationPromptLead('reshoot', node.data.title)
        createDerivedNode({
            title: translate('components.canvas.node.video.node.media.video.tools.381184c0', {
                p0: node.data.title ?? ''
            }),
            subtitle: translate('components.canvas.node.video.node.media.video.tools.9ff1ba15', {
                p0: node.data.title ?? ''
            }),
            zoneId: node.data.zoneId,
            status: 'empty',
            mediaKind: 'video',
            mediaUrl: node.data.mediaUrl,
            prompt: promptContext,
            composerRefs: [{...nodeToComposerRef(node), channel: 'mention'}],
            videoPurpose: 'reshoot',
            composerHidden: false,
            storyboardId: node.data.storyboardId,
            videoToolOptions: {
                sourceNodeId: node.id,
                promptContext
            },
            resultSummary: translate('components.canvas.node.video.node.media.video.tools.5b9d1a83')
        })
    }, [createDerivedNode, node, translate])

    const startContinuation = useCallback(() => {
        if (!node.data.mediaUrl) {
            message.warning(translate('components.canvas.node.video.node.media.video.tools.bf5fd8f3'))
            return
        }
        setMenuOpen(null)
        selectNodes([node.id])
        openVideoClipSession({
            nodeId: node.id,
            mode: 'continuation',
            range: createVideoClipRange(10),
            snapToSeconds: false,
            loopSelection: false
        })
        focusNode(node.id)
    }, [focusNode, node, openVideoClipSession, selectNodes, translate])

    const startVideoAudioTool = useCallback(
        (operation: VideoAudioTool) => {
            const current = useUiStore.getState().nodes.find((item) => item.id === node.id)
            if (!current?.data.mediaUrl) {
                message.warning(translate('components.canvas.node.video.node.media.video.tools.bf5fd8f3'))
                return
            }
            const label = videoAudioToolDefinition(operation).label
            setMenuOpen(null)
            if (canvasRuntime) {
                const scopeKey = useUiStore.getState().scopeKey
                const requestKey = `${scopeKey}:${current.id}:${operation}`
                if (audioSubmissionKeys.has(requestKey)) return
                audioSubmissionKeys.add(requestKey)
                if (operation === 'separate') {
                    void runCanvasVideoAudioSeparation(current, canvasRuntime)
                        .catch((error) => {
                            message.error(
                                error instanceof Error
                                    ? error.message
                                    : translate('components.canvas.node.video.node.media.video.tools.afdb3db6')
                            )
                        })
                        .finally(() => {
                            audioSubmissionKeys.delete(requestKey)
                        })
                    return
                }
                void (async () => {
                    try {
                        const toolOperation = operation === 'extract_vocals' ? 'VOICE_ONLY' : 'BACKGROUND_ONLY'
                        const modelCode = await confirmCanvasVideoToolQuote(
                            {
                                source: current,
                                targetNodeId: '',
                                operation: toolOperation,
                                label
                            },
                            canvasRuntime
                        )
                        if (!modelCode || useUiStore.getState().scopeKey !== scopeKey) return
                        const occupied = useUiStore.getState().nodes.map(toNodeRect)
                        const position = placeNodeWithoutOverlap(
                            {x: current.position.x + 350, y: current.position.y},
                            {width: 320, height: 180},
                            occupied
                        )
                        const targetNodeId = addNode('voice', position, {
                            title: `${current.data.title}-${operation === 'extract_vocals' ? translate('components.canvas.node.video.node.media.video.tools.89e2af4b') : translate('components.canvas.node.video.node.media.video.tools.85b7c65b')}`,
                            subtitle: translate('components.canvas.node.video.node.media.video.tools.d417a96d', {
                                p0: current.data.title ?? ''
                            }),
                            zoneId: current.data.zoneId,
                            status: 'queued',
                            mediaKind: 'audio',
                            composerHidden: true,
                            storyboardId: current.data.storyboardId,
                            videoToolOptions: {sourceNodeId: current.id},
                            resultSummary: translate('components.canvas.node.video.node.media.video.tools.5dcc4131', {
                                p0: label ?? ''
                            })
                        })
                        addConnection(
                            {
                                source: current.id,
                                target: targetNodeId,
                                sourceHandle: null,
                                targetHandle: null
                            },
                            'reference'
                        )
                        selectNodes([targetNodeId])
                        focusNode(targetNodeId)
                        await videoOperation.run({
                            source: current,
                            targetNodeId,
                            operation: toolOperation,
                            label,
                            modelCode
                        })
                    } catch (error) {
                        message.error(
                            error instanceof Error
                                ? error.message
                                : translate('components.canvas.node.video.node.media.video.tools.e1ac3a92')
                        )
                    } finally {
                        audioSubmissionKeys.delete(requestKey)
                    }
                })()
                return
            }
            const targets = deriveVideoAudioPair(current.id, operation)
            if (!targets) {
                message.error(translate('components.canvas.node.video.node.media.video.tools.de9aba94'))
                return
            }
            focusNode(targets.videoNodeId)
            void runVideoAudioOperation({
                source: current,
                targets,
                operation,
                label
            })
        },
        [
            addConnection,
            addNode,
            canvasRuntime,
            deriveVideoAudioPair,
            focusNode,
            node.id,
            selectNodes,
            videoOperation,
            translate
        ]
    )

    const confirmSubjects = async (edit: VideoSubjectEdit): Promise<boolean> => {
        const immediate = edit.mode === 'remove' || edit.mode === 'matting'
        const definition = SUBJECT_MODES[edit.mode]
        const source = subjectSession?.source
        if (!source) return false
        const scopeKey = useUiStore.getState().scopeKey
        let modelCode: string | undefined
        if (immediate && canvasRuntime) {
            try {
                const selected = await confirmCanvasVideoToolQuote(
                    {
                        source,
                        targetNodeId: '',
                        operation: definition.operation,
                        label: definition.label,
                        clipRange: edit.range,
                        subjectEdits: edit.marks,
                        prompt: subjectEditPrompt(edit)
                    },
                    canvasRuntime
                )
                if (!selected) return false
                modelCode = selected
            } catch (error) {
                message.error(
                    error instanceof Error
                        ? error.message
                        : translate('components.canvas.node.video.node.media.video.tools.5170c04a')
                )
                return false
            }
        }
        const state = useUiStore.getState()
        if (
            state.scopeKey !== scopeKey ||
            state.nodes.find((item) => item.id === source.id)?.data.mediaUrl !== edit.sourceVideoUrl
        ) {
            message.warning(translate('components.canvas.node.video.node.media.video.tools.eab38deb'))
            return false
        }
        const sourceResource = canvasRuntime
            ?.nodeResources(source.id)
            .find((resource) => resource.mediaType === 'VIDEO' && canvasResourceMatchesNodeMedia(resource, source.data))
        setSubjectSession(null)
        const targetNodeId = createDerivedNode({
            title: `${source.data.title}-${definition.label}`,
            status: immediate ? 'generating' : 'empty',
            mediaKind: 'video',
            ...(modelCode ? {model: modelCode} : {}),
            videoPurpose: 'subject_edit',
            videoSubjectEdit: edit,
            prompt: subjectEditPrompt(edit).replace(edit.sourceTitle, `@${edit.sourceTitle}`),
            composerHidden: false,
            composerRefs: subjectEditRefs(edit),
            storyboardId: source.data.storyboardId,
            videoToolOptions: {
                sourceNodeId: source.id,
                sourceVideoUrl: edit.sourceVideoUrl,
                clipRange: edit.range,
                ...(sourceResource ? {sourceResourceId: String(sourceResource.resourceId)} : {})
            },
            resultSummary: immediate
                ? translate('components.canvas.node.video.node.media.video.tools.5dcc4131', {
                      p0: definition.label ?? ''
                  })
                : translate('components.canvas.node.video.node.media.video.tools.ca09076c')
        })
        if (immediate)
            return videoOperation.run({
                source,
                targetNodeId,
                operation: definition.operation,
                label: definition.label,
                modelCode,
                clipRange: edit.range,
                subjectEdits: edit.marks,
                prompt: subjectEditPrompt(edit)
            })
        return true
    }

    const toolPopover = (
        key: VideoToolMenu,
        label: string,
        icon: ReactNode,
        items: CanvasDropdownItem[],
        onSelect: (itemKey: string) => void
    ) => (
        <CanvasDropdownPopover
            open={menuOpen === key}
            activeKey={key === 'motion' && introOpen ? 'deep' : undefined}
            onOpenChange={(open) => {
                setMenuOpen(open ? key : null)
                setIntroFor(null)
            }}
            placement="bottom"
            ariaLabel={label}
            items={items}
            onSelect={onSelect}
            trigger={<CanvasToolbarButton showLabel label={label} icon={icon} active={menuOpen === key} />}
        />
    )

    return (
        <>
            {subjectSession && (
                <VideoSubjectEditor
                    key={`${subjectSession.source.id}:${subjectSession.mode}`}
                    source={subjectSession.source}
                    mode={subjectSession.mode}
                    onClose={() => setSubjectSession(null)}
                    onConfirm={confirmSubjects}
                />
            )}
            <CanvasToolbarButton
                showLabel
                label={translate('components.canvas.node.video.node.media.video.tools.f5e34021')}
                icon={<StudioChromeIcon name="videoUpscale" fallback={<ThunderboltOutlined aria-hidden />} />}
                disabled={!node.data.mediaUrl}
                onClick={startHd}
            />
            {toolPopover(
                'remove',
                translate('components.canvas.node.video.node.media.video.tools.140548c1'),
                <StudioChromeIcon name="subtitleRemove" fallback={<ClearOutlined aria-hidden />} />,
                [
                    {
                        key: 'auto',
                        label: translate('components.canvas.node.video.node.media.video.tools.cdcd0e3e'),
                        icon: <StudioChromeIcon name="subtitleRemove" fallback={<ClearOutlined />} />
                    },
                    {
                        key: 'region',
                        label: translate('components.canvas.node.video.node.media.video.tools.638d6986'),
                        icon: <StudioChromeIcon name="subtitleRegion" fallback={<BorderOutlined />} />
                    }
                ],
                (key) => startSubtitleRemoval(key as VideoSubtitleMode)
            )}
            {toolPopover(
                'motion',
                translate('components.canvas.node.video.node.media.video.tools.b9554126'),
                <StudioChromeIcon name="videoDepth" fallback={<BorderOutlined aria-hidden />} />,
                [
                    {
                        key: 'deep',
                        label: translate('components.canvas.node.video.node.media.video.tools.ec43c3ef'),
                        icon: <StudioChromeIcon name="videoDepth" fallback={<BorderOutlined />} />,
                        disabled: !node.data.mediaUrl,
                        keepOpenOnSelect: true,
                        renderTrigger: (button) => (
                            <VideoDepthIntro
                                key={`${userId ?? 'anonymous'}:${node.id}:${introOpen}`}
                                open={introOpen}
                                sourceUrl={node.data.mediaUrl || ''}
                                onClose={() => {
                                    setIntroFor(null)
                                    setMenuOpen(null)
                                }}
                                onConfirm={() => {
                                    const current = useUiStore.getState().nodes.find((item) => item.id === node.id)
                                    if (!current?.data.mediaUrl) {
                                        message.warning(
                                            translate('components.canvas.node.video.node.media.video.tools.c57ac56d')
                                        )
                                        return
                                    }
                                    acknowledgeDepthIntro(userId)
                                    setIntroFor(null)
                                    setMenuOpen(null)
                                    createDerivedNode(createDepthNodeData(current))
                                }}
                            >
                                {button}
                            </VideoDepthIntro>
                        )
                    },
                    {
                        key: 'trim',
                        label: translate('components.canvas.node.video.node.media.video.tools.4dfe79b9'),
                        icon: <StudioChromeIcon name="videoTrim" fallback={<ScissorOutlined />} />
                    },
                    {
                        key: 'crop',
                        label: translate('components.canvas.node.video.node.media.video.tools.a3b0a88a'),
                        icon: <StudioChromeIcon name="videoCrop" fallback={<BorderOutlined />} />
                    }
                ],
                (key) => {
                    if (key === 'deep') {
                        const current = useUiStore.getState().nodes.find((item) => item.id === node.id)
                        if (!current?.data.mediaUrl) return
                        if (!hasSeenDepthIntro(userId)) {
                            setIntroFor({nodeId: node.id, userId})
                            return
                        }
                        setMenuOpen(null)
                        createDerivedNode(createDepthNodeData(current))
                        return
                    }
                    if (key !== 'trim' && key !== 'crop') return
                    if (!node.data.mediaUrl) return
                    selectNodes([node.id])
                    openVideoClipSession({
                        nodeId: node.id,
                        mode: key,
                        range: createVideoClipRange(10),
                        snapToSeconds: false,
                        loopSelection: false,
                        cropRect: {x: 0.1, y: 0.1, w: 0.8, h: 0.8}
                    })
                    focusNode(node.id)
                }
            )}
            {toolPopover(
                'edit',
                translate('components.canvas.node.video.node.media.video.tools.ecef2650'),
                <StudioChromeIcon name="audioVideoSeparate" fallback={<ToolOutlined aria-hidden />} />,
                [
                    {
                        key: 'separate',
                        label: translate('components.canvas.node.video.node.media.video.tools.d9486f8a'),
                        icon: <StudioChromeIcon name="audioVideoSeparate" fallback={<ToolOutlined />} />
                    },
                    {
                        key: 'extract_vocals',
                        label: translate('components.canvas.node.video.node.media.video.tools.58105263'),
                        icon: <StudioChromeIcon name="vocals" fallback={<AudioOutlined />} />
                    },
                    {
                        key: 'extract_background_audio',
                        label: translate('components.canvas.node.video.node.media.video.tools.1040e91c'),
                        icon: <StudioChromeIcon name="backgroundAudio" fallback={<SoundOutlined />} />
                    }
                ],
                (key) => startVideoAudioTool(key as VideoAudioTool)
            )}
            {toolPopover(
                'reshoot',
                translate('components.canvas.node.video.node.media.video.tools.1e8b6b9d'),
                <StudioChromeIcon name="reshoot" fallback={<ScissorOutlined aria-hidden />} />,
                [
                    {
                        key: 'reshoot',
                        label: translate('components.canvas.node.video.node.media.video.tools.1e8b6b9d'),
                        icon: <StudioChromeIcon name="reshoot" fallback={<ScissorOutlined />} />
                    },
                    {
                        key: 'continuation',
                        label: translate('components.canvas.node.video.node.media.video.tools.bea74b17'),
                        icon: <StudioChromeIcon name="continuation" fallback={<ScissorOutlined />} />
                    }
                ],
                (key) => (key === 'continuation' ? startContinuation() : startReshoot())
            )}
            {toolPopover(
                'subject',
                translate('components.canvas.node.video.node.media.video.tools.d558ec3b'),
                <StudioChromeIcon name="subjectEdit" fallback={<HighlightOutlined />} />,
                Object.entries(SUBJECT_MODES).map(([key, value]) => ({
                    key,
                    label: value.label,
                    icon: (
                        <StudioChromeIcon
                            name={SUBJECT_ICONS[key as VideoSubjectMode]}
                            fallback={<HighlightOutlined />}
                        />
                    ),
                    disabled: !node.data.mediaUrl
                })),
                (key) => {
                    const current = useUiStore.getState().nodes.find((item) => item.id === node.id)
                    if (!current?.data.mediaUrl) return
                    setMenuOpen(null)
                    setSubjectSession({source: structuredClone(current), mode: key as VideoSubjectMode})
                }
            )}
        </>
    )
}

export default NodeMediaVideoTools
