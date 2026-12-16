'use client'

import {useTranslation} from '@/locales'
import {useMemo, useRef, useState} from 'react'
import {Button, message, Modal} from 'antd'
import {CloudUploadOutlined, FolderOpenOutlined, PictureOutlined} from '@ant-design/icons'
import {HomeSegmented} from '@/components/home/theme/home-segmented'
import './studio-library-modals-styles'
import {PersonalVoiceLibrary} from '@/components/steps/personal-voice-library'
import {CaptureVideoFrameModal} from '@/components/steps/capture-video-frame-modal'
import type {
    CanvasNode as StudioCanvasNode,
    ComposerRef as StudioComposerRef,
    SavedAsset as StudioSavedAsset
} from '@/types'
import {createTrackedObjectUrl} from '@/utils/object-url'
import {useCanvasProjectRuntime} from '@/components/studio/free/canvas-project-runtime-context'

type LibraryTab = 'image' | 'audio' | 'video' | 'frame' | 'likeness' | 'personalVoice'

const LIBRARY_TAB_ITEMS: Array<{value: LibraryTab; labelKey: string}> = [
    {value: 'image', labelKey: 'components.studio.composer.studio.asset.library.modal.1f7ddfb7'},
    {value: 'video', labelKey: 'components.studio.composer.studio.asset.library.modal.f0387568'},
    {value: 'audio', labelKey: 'components.studio.composer.studio.asset.library.modal.00b02dc2'},
    {value: 'personalVoice', labelKey: 'components.studio.composer.studio.asset.library.modal.db2a8aa5'},
    {value: 'frame', labelKey: 'components.studio.composer.studio.asset.library.modal.57a25da1'},
    {value: 'likeness', labelKey: 'components.studio.composer.studio.asset.library.modal.d291d7b6'}
]

export function StudioAssetLibraryModal({
    open,
    onOpenChange,
    nodes,
    assets,
    projectId,
    episodeId,
    onSelect,
    variant = 'free',
    allowedTabs
}: {
    open: boolean
    onOpenChange: (open: boolean) => void
    nodes: StudioCanvasNode[]
    assets: StudioSavedAsset[]
    projectId: number
    episodeId?: number | null
    onSelect: (ref: StudioComposerRef) => void
    variant?: 'free' | 'flow'
    allowedTabs?: LibraryTab[]
}) {
    const translate = useTranslation()
    const canvasRuntime = useCanvasProjectRuntime()
    const [selectedTab, setTab] = useState<LibraryTab>('image')
    const [captureOpen, setCaptureOpen] = useState(false)
    const [savedOnly, setSavedOnly] = useState(false)
    const fileRef = useRef<HTMLInputElement>(null)
    const tabItems = LIBRARY_TAB_ITEMS.filter((item) =>
        item.value === 'personalVoice'
            ? Boolean(canvasRuntime) && (!allowedTabs?.length || allowedTabs.includes('audio'))
            : !allowedTabs?.length || allowedTabs.includes(item.value)
    ).map((item) => ({
        value: item.value,
        label: translate(item.labelKey)
    }))
    const tab = tabItems.some((item) => item.value === selectedTab) ? selectedTab : tabItems[0].value
    const mediaKind = tab === 'audio' ? 'audio' : tab === 'video' ? 'video' : 'image'
    const candidates = useMemo(() => {
        const savedCandidates = assets.filter((asset) => asset.mediaKind === mediaKind || asset.kind === mediaKind)
        const nodeCandidates = nodes
            .filter((node) => node.data.mediaUrl && node.data.mediaKind === mediaKind)
            .map((node) => ({
                id: node.id,
                title: node.data.title,
                mediaUrl: node.data.mediaUrl!,
                mediaKind: node.data.mediaKind,
                kind: node.data.kind,
                sourceNodeId: node.id,
                createdAt: node.data.createdAt
            }))
        const all = savedOnly ? savedCandidates : [...savedCandidates, ...nodeCandidates]
        return [...new Map(all.map((item) => [`${item.sourceNodeId}:${item.mediaUrl}`, item])).values()]
    }, [assets, mediaKind, nodes, savedOnly])

    const addRef = (ref: StudioComposerRef) => {
        onSelect(ref)
        onOpenChange(false)
    }
    return (
        <>
            <Modal
                open={open}
                title={
                    <span className="studio-asset-library-modal__title">
                        <strong>{translate('components.studio.composer.studio.asset.library.modal.c76e52b5')}</strong>
                        <small>
                            {variant === 'flow'
                                ? translate('components.studio.composer.studio.asset.library.modal.61224314')
                                : translate('components.studio.composer.studio.asset.library.modal.6eacbbe4')}
                        </small>
                    </span>
                }
                footer={null}
                width="min(960px, calc(100vw - 32px))"
                centered
                className="studio-asset-library-modal--canvas dialog-viewport"
                onCancel={() => onOpenChange(false)}
            >
                <div className="studio-asset-library-modal__tab-scroll">
                    <HomeSegmented
                        value={tab}
                        options={tabItems}
                        onChange={setTab}
                        ariaLabel={translate('components.studio.composer.studio.asset.library.modal.b3aedff9')}
                        className="flow-segmented studio-asset-library-modal__tabs"
                    />
                </div>
                <input
                    ref={fileRef}
                    hidden
                    type="file"
                    accept={tab === 'audio' ? 'audio/*' : tab === 'video' ? 'video/*' : 'image/*'}
                    onChange={(event) => {
                        const file = event.target.files?.[0]
                        if (!file) return
                        event.target.value = ''
                        void (async () => {
                            try {
                                const resource = canvasRuntime
                                    ? await canvasRuntime.uploadResource(
                                          file,
                                          mediaKind === 'audio' ? 'AUDIO' : mediaKind === 'video' ? 'VIDEO' : 'IMAGE'
                                      )
                                    : null
                                addRef({
                                    id: `upload:${file.name}:${file.lastModified}`,
                                    kind: tab === 'likeness' ? 'likeness' : 'upload',
                                    ...(resource ? {assetId: String(resource.resourceId)} : {}),
                                    title: file.name,
                                    mediaKind,
                                    previewUrl: resource?.resourceUrl || createTrackedObjectUrl(file)
                                })
                            } catch (error: unknown) {
                                message.error(
                                    (error as Error)?.message ||
                                        translate('components.studio.composer.studio.asset.library.modal.34e94dbe')
                                )
                            }
                        })()
                    }}
                />
                <div className="studio-asset-library-modal__content">
                    {tab === 'personalVoice' ? (
                        open && (
                            <PersonalVoiceLibrary
                                onSelect={(voice) =>
                                    addRef({
                                        id: 'personal-audio:' + voice.id,
                                        kind: 'asset',
                                        personalAudioAssetId: String(voice.id),
                                        mediaKind: 'audio',
                                        title: voice.assetTitle,
                                        previewUrl: voice.audioUrl
                                    })
                                }
                            />
                        )
                    ) : tab === 'likeness' && !candidates.length ? (
                        <div className="studio-asset-library-modal__empty">
                            {translate('components.studio.composer.studio.asset.library.modal.71f8ac8a')}
                        </div>
                    ) : tab === 'frame' ? (
                        <div className="studio-asset-library-modal__empty">
                            {translate('components.studio.composer.studio.asset.library.modal.e8a996bc')}
                        </div>
                    ) : candidates.length ? (
                        <div className="studio-asset-library-modal__grid">
                            {candidates.map((item) => (
                                <button
                                    key={`${item.sourceNodeId}:${item.id}`}
                                    type="button"
                                    onClick={() => {
                                        const canvasSource =
                                            canvasRuntime && nodes.some((node) => node.id === item.sourceNodeId)
                                        addRef({
                                            id: canvasSource ? `node:${item.sourceNodeId}` : `asset:${item.id}`,
                                            kind: canvasSource ? 'node' : 'asset',
                                            ...(canvasSource ? {nodeId: item.sourceNodeId} : {assetId: item.id}),
                                            title: item.title,
                                            mediaKind,
                                            previewUrl: item.mediaUrl
                                        })
                                    }}
                                >
                                    {mediaKind === 'image' ? (
                                        <img src={item.mediaUrl} alt="" />
                                    ) : mediaKind === 'video' ? (
                                        <video src={item.mediaUrl} muted preload="metadata" />
                                    ) : (
                                        <i>♫</i>
                                    )}
                                    <span>{item.title}</span>
                                </button>
                            ))}
                        </div>
                    ) : (
                        <div className="studio-asset-library-modal__empty">
                            {translate('components.studio.composer.studio.asset.library.modal.4f09da93')}
                        </div>
                    )}
                </div>
                {tab !== 'personalVoice' && (
                    <footer className="studio-asset-library-modal__actions">
                        <Button
                            className={savedOnly ? 'is-active' : ''}
                            icon={<FolderOpenOutlined />}
                            onClick={() => setSavedOnly((value) => !value)}
                        >
                            {translate('components.studio.composer.studio.asset.library.modal.fbdc20a7')}
                        </Button>
                        {tab === 'frame' ? (
                            <Button icon={<PictureOutlined />} onClick={() => setCaptureOpen(true)}>
                                {translate('components.studio.composer.studio.asset.library.modal.dbab68e2')}
                            </Button>
                        ) : (
                            <Button icon={<CloudUploadOutlined />} onClick={() => fileRef.current?.click()}>
                                {translate('components.studio.composer.studio.asset.library.modal.d4c70a95')}
                            </Button>
                        )}
                    </footer>
                )}
            </Modal>
            <CaptureVideoFrameModal
                open={captureOpen}
                projectId={projectId}
                episodeId={episodeId}
                onOpenChange={setCaptureOpen}
                onCaptured={(frame) => {
                    addRef({
                        id: `frame:${frame.sourceVideoId ?? 'upload'}:${frame.capturedAtMs}`,
                        kind: 'frame',
                        title: frame.name,
                        mediaKind: 'image',
                        previewUrl: frame.url
                    })
                    setCaptureOpen(false)
                }}
            />
        </>
    )
}
