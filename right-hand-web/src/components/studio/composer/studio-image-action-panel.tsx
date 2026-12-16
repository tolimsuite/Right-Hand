'use client'

import {translate as translateGlobal, useTranslation} from '@/locales'
import {CanvasPopover as StudioCanvasPopover} from '@/components/canvas/chrome/canvas-popover'
import {StudioChromeIcon} from '@/components/studio/theme/studio-chrome-icon'
import {useEffect, useMemo, useState} from 'react'
import {
    AppstoreOutlined,
    BgColorsOutlined,
    EditOutlined,
    GlobalOutlined,
    PictureOutlined,
    ReloadOutlined,
    RotateRightOutlined,
    ThunderboltOutlined
} from '@ant-design/icons'
import {Button, Input, Modal, Select, Tooltip} from 'antd'
import {BillingQuoteHint} from '@/components/share/billing/billing-quote-hint'
import {useBillingQuote} from '@/hooks/use-billing-quote'
import type {ImageActions as StudioImageActions} from '@/hooks/studio/use-image-actions'
import {useUiStore as useStudioUiStore} from '@/stores/canvas/ui'
import type {CanvasNode as StudioCanvasNode} from '@/types'
import type {BillingQuoteRequest} from '@/types/business-api'
import {getComposerPopupContainer as getStudioComposerPopupContainer} from '@/utils/studio/composer-popup-container'
import {StudioComposerChip} from './studio-composer-chip'

type DialogKind = 'edit' | 'multiView' | 'setting' | null
type StudioSettingSubject = 'scene' | 'character' | 'prop'
type StudioSettingLayout = 'single' | 'grid4'

export function StudioImageActionPanel({node, actions}: {node: StudioCanvasNode; actions: StudioImageActions}) {
    const translate = useTranslation()
    const openImageLighting = useStudioUiStore((state) => state.openImageLighting)
    const [dialog, setDialog] = useState<DialogKind>(null)
    const [input, setInput] = useState('')
    const [gridSize, setGridSize] = useState<2 | 3>(3)
    const [submitting, setSubmitting] = useState(false)
    const [panelOpen, setPanelOpen] = useState(false)
    const [settingSubject, setSettingSubject] = useState<StudioSettingSubject>('character')
    const [settingLayout, setSettingLayout] = useState<StudioSettingLayout>('single')

    useEffect(() => {
        const handleHeaderRequest = (event: Event) => {
            const requestedNodeId = (event as CustomEvent<{nodeId?: string}>).detail?.nodeId
            if (requestedNodeId === node.id) setPanelOpen(true)
        }
        window.addEventListener('studio:open-image-tools', handleHeaderRequest)
        return () => window.removeEventListener('studio:open-image-tools', handleHeaderRequest)
    }, [node.id])

    const openDialog = (kind: Exclude<DialogKind, null>, initial: string) => {
        setInput(initial)
        setDialog(kind)
    }

    const submitDialog = async () => {
        setSubmitting(true)
        try {
            const ok =
                dialog === 'multiView'
                    ? await actions.multiView(input)
                    : dialog === 'setting'
                      ? await actions.edit(
                            buildStudioSettingPrompt(input, settingSubject, settingLayout),
                            translate('components.studio.composer.studio.image.action.panel.1f375faa'),
                            node.data.imagePurpose
                        )
                      : await actions.edit(
                            input,
                            translate('components.studio.composer.studio.image.action.panel.8fe324b6'),
                            node.data.imagePurpose
                        )
            if (ok) setDialog(null)
        } finally {
            setSubmitting(false)
        }
    }
    const reason = dialog === 'multiView' ? actions.reasonFor('multiView') : actions.reasonFor('edit')
    const taskPrompt = useMemo(
        () => (dialog === 'setting' ? buildStudioSettingPrompt(input, settingSubject, settingLayout) : input.trim()),
        [dialog, input, settingLayout, settingSubject]
    )
    const quoteRequest = useMemo<BillingQuoteRequest | null>(() => {
        const prompt = taskPrompt
        if (!dialog || !prompt || reason || !node.data.mediaUrl) return null
        if (dialog === 'multiView') {
            const model = actions.pools.multiView[0]
            if (!model || !actions.binding.storyboardId) return null
            return {
                quoteType: 'STORYBOARD_MULTI_VIEW_IMAGE',
                payload: {
                    storyboardId: actions.binding.storyboardId,
                    imageUrl: node.data.mediaUrl,
                    angles: [prompt],
                    modelCode: model.modelCode,
                    aspectRatio: node.data.generationOptions?.aspectRatio || model.defaultAspectRatio || '1:1'
                }
            }
        }
        const model = actions.pools.edit[0]
        if (!model || !actions.binding.storyboardId) return null
        return {
            quoteType: 'STORYBOARD_EDIT_IMAGE',
            payload: {
                storyboardId: actions.binding.storyboardId,
                referenceImage: node.data.mediaUrl,
                prompt,
                modelCode: model.modelCode,
                aspectRatio: node.data.generationOptions?.aspectRatio || model.defaultAspectRatio || '1:1',
                size: model.defaultSizeCode || node.data.generationOptions?.quality || '2K',
                imageCount: 1
            }
        }
    }, [
        actions.binding.storyboardId,
        actions.pools.edit,
        actions.pools.multiView,
        dialog,
        node.data.generationOptions?.aspectRatio,
        node.data.generationOptions?.quality,
        node.data.mediaUrl,
        reason,
        taskPrompt
    ])
    const quote = useBillingQuote(quoteRequest)

    const panelContent = (
        <div className="studio-image-actions">
            <header>
                <strong>{translate('components.studio.composer.studio.image.action.panel.98020ee4')}</strong>
                <span>{translate('components.studio.composer.studio.image.action.panel.2c32333b')}</span>
            </header>
            <ActionButton
                icon={<StudioChromeIcon name="imageEdit" fallback={<EditOutlined />} />}
                label={translate('components.studio.composer.studio.image.action.panel.d50b446b')}
                description={translate('components.studio.composer.studio.image.action.panel.e95a288f')}
                reason={actions.reasonFor('edit')}
                onClick={() => openDialog('edit', node.data.prompt)}
            />
            <ActionButton
                icon={<StudioChromeIcon name="sun" fallback={<BgColorsOutlined />} />}
                label={translate('components.studio.composer.studio.image.action.panel.79337849')}
                description={translate('components.studio.composer.studio.image.action.panel.51479517')}
                reason={
                    node.data.mediaUrl
                        ? null
                        : translate('components.studio.composer.studio.image.action.panel.9657b90a')
                }
                onClick={() => openImageLighting(node.id)}
            />
            <GridActionRow
                gridSize={gridSize}
                busy={actions.localGridBusy}
                reason={actions.reasonFor('grid')}
                onGridSizeChange={setGridSize}
                onRun={() => {
                    void actions.splitGrid(gridSize)
                }}
            />
            <ActionButton
                icon={<StudioChromeIcon name="angle" fallback={<RotateRightOutlined />} />}
                label={translate('components.studio.composer.studio.image.action.panel.681dbb1a')}
                description={translate('components.studio.composer.studio.image.action.panel.8f634b1d')}
                reason={actions.reasonFor('multiView')}
                onClick={() =>
                    openDialog('multiView', translate('components.studio.composer.studio.image.action.panel.fb2194d6'))
                }
            />
            <ActionButton
                icon={<StudioChromeIcon name="imageUpscale" fallback={<ThunderboltOutlined />} />}
                label={translate('components.studio.composer.studio.image.action.panel.70b26cf9')}
                description={translate('components.studio.composer.studio.image.action.panel.a03874bc')}
                reason={actions.reasonFor('upscale')}
                onClick={() => {
                    void actions.upscale()
                }}
            />
            <ActionButton
                icon={<StudioChromeIcon name="imageGlobalLight" fallback={<GlobalOutlined />} />}
                label={translate('components.studio.composer.studio.image.action.panel.a231186a')}
                description={translate('components.studio.composer.studio.image.action.panel.8ed679fe')}
                reason={
                    node.data.mediaUrl
                        ? null
                        : translate('components.studio.composer.studio.image.action.panel.9657b90a')
                }
                onClick={() => openImageLighting(node.id)}
            />
            <ActionButton
                icon={<StudioChromeIcon name="imageSetting" fallback={<PictureOutlined />} />}
                label={translate('components.studio.composer.studio.image.action.panel.1f375faa')}
                description={translate('components.studio.composer.studio.image.action.panel.8f54df01')}
                reason={actions.reasonFor('edit')}
                onClick={() =>
                    openDialog('setting', translate('components.studio.composer.studio.image.action.panel.319e2469'))
                }
            />
            <ActionButton
                icon={<StudioChromeIcon name="imageRegenerate" fallback={<ReloadOutlined />} />}
                label={translate('components.studio.composer.studio.image.action.panel.68a267f5')}
                description={translate('components.studio.composer.studio.image.action.panel.cf41911d')}
                reason={actions.reasonFor('storyboard')}
                onClick={() => {
                    void actions.regenerate()
                }}
            />
        </div>
    )

    return (
        <>
            <StudioCanvasPopover
                open={panelOpen}
                onOpenChange={setPanelOpen}
                trigger="click"
                nodePlacement
                arrow={false}
                getPopupContainer={getStudioComposerPopupContainer}
                classNames={{root: 'studio-composer-popover studio-composer-popover--canvas'}}
                content={panelContent}
            >
                <StudioComposerChip
                    icon={<StudioChromeIcon name="sparkle" fallback={<EditOutlined />} />}
                    label={translate('components.studio.composer.studio.image.action.panel.98020ee4')}
                />
            </StudioCanvasPopover>
            <Modal
                open={Boolean(dialog)}
                title={
                    dialog === 'multiView'
                        ? translate('components.studio.composer.studio.image.action.panel.b9dd3a1f')
                        : dialog === 'setting'
                          ? translate('components.studio.composer.studio.image.action.panel.1f375faa')
                          : translate('components.studio.composer.studio.image.action.panel.8fe324b6')
                }
                footer={null}
                className="create-flow-modal studio-image-action-modal"
                onCancel={() => setDialog(null)}
            >
                <div className="studio-image-action-dialog">
                    {dialog === 'setting' ? (
                        <div className="studio-image-setting-options">
                            <label>
                                <span>
                                    {translate('components.studio.composer.studio.image.action.panel.65aa35df')}
                                </span>
                                <Select<StudioSettingSubject>
                                    value={settingSubject}
                                    onChange={setSettingSubject}
                                    options={[
                                        {
                                            value: 'scene',
                                            label: translate(
                                                'components.studio.composer.studio.image.action.panel.0a53809c'
                                            )
                                        },
                                        {
                                            value: 'character',
                                            label: translate(
                                                'components.studio.composer.studio.image.action.panel.59bde9b6'
                                            )
                                        },
                                        {
                                            value: 'prop',
                                            label: translate(
                                                'components.studio.composer.studio.image.action.panel.10409569'
                                            )
                                        }
                                    ]}
                                />
                            </label>
                            <label>
                                <span>
                                    {translate('components.studio.composer.studio.image.action.panel.d51cb5d2')}
                                </span>
                                <Select<StudioSettingLayout>
                                    value={settingLayout}
                                    onChange={setSettingLayout}
                                    options={[
                                        {
                                            value: 'single',
                                            label: translate(
                                                'components.studio.composer.studio.image.action.panel.b2e9d80a'
                                            )
                                        },
                                        {
                                            value: 'grid4',
                                            label: translate(
                                                'components.studio.composer.studio.image.action.panel.a417dd8b'
                                            )
                                        }
                                    ]}
                                />
                            </label>
                        </div>
                    ) : null}
                    <Input.TextArea
                        value={input}
                        rows={6}
                        maxLength={1800}
                        showCount
                        onChange={(event) => setInput(event.target.value)}
                    />
                    <p>
                        {reason ||
                            translate('components.studio.composer.studio.image.action.panel.900fb5e7', {
                                p0:
                                    (dialog === 'multiView'
                                        ? actions.pools.multiView[0]?.modelName
                                        : actions.pools.edit[0]?.modelName) ?? ''
                            })}
                    </p>
                    {dialog === 'setting' && settingLayout === 'grid4' ? (
                        <p>{translate('components.studio.composer.studio.image.action.panel.dddce6f9')}</p>
                    ) : null}
                    <BillingQuoteHint
                        quote={quote.quote}
                        loading={quote.loading}
                        error={quote.error}
                        active={Boolean(quoteRequest)}
                        idleText={translate('components.studio.composer.studio.image.action.panel.ce15c6cf')}
                    />
                    <div>
                        <Button onClick={() => setDialog(null)}>
                            {translate('components.studio.composer.studio.image.action.panel.000894d0')}
                        </Button>
                        <Button
                            type="primary"
                            disabled={Boolean(reason) || !input.trim()}
                            loading={submitting}
                            onClick={() => {
                                void submitDialog()
                            }}
                        >
                            {dialog === 'setting' && settingLayout === 'grid4'
                                ? translate('components.studio.composer.studio.image.action.panel.2bf50375')
                                : translate('components.studio.composer.studio.image.action.panel.c09cb9e5')}
                        </Button>
                    </div>
                </div>
            </Modal>
        </>
    )
}

export function buildStudioSettingPrompt(
    input: string,
    subject: StudioSettingSubject,
    layout: StudioSettingLayout
): string {
    const subjectInstruction: Record<StudioSettingSubject, string> = {
        scene: translateGlobal('components.studio.composer.studio.image.action.panel.045b022c'),
        character: translateGlobal('components.studio.composer.studio.image.action.panel.6ce601b8'),
        prop: translateGlobal('components.studio.composer.studio.image.action.panel.c2c5fcd1')
    }
    const layoutInstruction =
        layout === 'grid4'
            ? translateGlobal('components.studio.composer.studio.image.action.panel.fb981c7e')
            : translateGlobal('components.studio.composer.studio.image.action.panel.390e8d45')
    return translateGlobal('components.studio.composer.studio.image.action.panel.7d143f3f', {
        p0: subjectInstruction[subject] ?? '',
        p1: layoutInstruction ?? '',
        p2: input.trim() ?? ''
    })
}

function ActionButton({
    icon,
    label,
    description,
    reason,
    onClick
}: {
    icon: React.ReactNode
    label: string
    description: string
    reason: string | null
    onClick: () => void
}) {
    useTranslation()
    return (
        <Tooltip title={reason || ''} placement="right">
            <span className="studio-image-actions__button-wrap">
                <button
                    type="button"
                    className="studio-image-actions__row studio-image-actions__row--button"
                    disabled={Boolean(reason)}
                    onClick={onClick}
                >
                    <i>{icon}</i>
                    <span className="studio-image-actions__copy">
                        <strong>{label}</strong>
                        <small>{reason || description}</small>
                    </span>
                </button>
            </span>
        </Tooltip>
    )
}

function GridActionRow({
    gridSize,
    busy,
    reason,
    onGridSizeChange,
    onRun
}: {
    gridSize: 2 | 3
    busy: boolean
    reason: string | null
    onGridSizeChange: (value: 2 | 3) => void
    onRun: () => void
}) {
    const translate = useTranslation()
    return (
        <div className="studio-image-actions__row studio-image-actions__grid-row">
            <i>
                <StudioChromeIcon name="gridSplit" fallback={<AppstoreOutlined />} />
            </i>
            <span className="studio-image-actions__copy">
                <strong>{translate('components.studio.composer.studio.image.action.panel.6ab9a5ef')}</strong>
                <small>{reason || translate('components.studio.composer.studio.image.action.panel.5d218928')}</small>
            </span>
            <Select
                value={gridSize}
                disabled={busy}
                onChange={onGridSizeChange}
                options={[
                    {
                        value: 2,
                        label: translate('components.studio.composer.studio.image.action.panel.bf3ce286')
                    },
                    {value: 3, label: translate('components.studio.composer.studio.image.action.panel.033303a1')}
                ]}
            />
            <Tooltip title={reason || ''} placement="right">
                <span className="studio-image-actions__disabled-trigger">
                    <Button type="primary" size="small" disabled={Boolean(reason)} loading={busy} onClick={onRun}>
                        {translate('components.studio.composer.studio.image.action.panel.fbe2beb5')}
                    </Button>
                </span>
            </Tooltip>
        </div>
    )
}
