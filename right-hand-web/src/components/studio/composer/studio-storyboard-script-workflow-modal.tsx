'use client'

import {useTranslation} from '@/locales'
import {CanvasPopover as StudioCanvasPopover} from '@/components/canvas/chrome/canvas-popover'
import {useEffect, useMemo, useState} from 'react'
import {
    CheckOutlined,
    DeleteOutlined,
    EllipsisOutlined,
    EyeOutlined,
    LoadingOutlined,
    PlusOutlined,
    SaveOutlined,
    SwapOutlined,
    ThunderboltOutlined
} from '@ant-design/icons'
import {Button, InputNumber, message, Modal, Select, Space} from 'antd'
import {usePromptDictionary} from '@/hooks/use-prompt-dictionary'
import {useUiStore as useStudioUiStore} from '@/stores/canvas/ui'
import type {
    CanvasNode as StudioCanvasNode,
    StoryboardAssetKind as StudioStoryboardAssetKind,
    StoryboardAssetRef as StudioStoryboardAssetRef,
    StoryboardTableRow as StudioStoryboardTableRow
} from '@/types'
import {userAssetCustomCreate} from '@/utils/business/asset'
import {openImagePreviewModal} from '@/utils/open-image-preview-modal'
import {useCanvasProjectRuntime} from '@/components/studio/free/canvas-project-runtime-context'
import {apiErrorMessage} from '@/utils/api-error'
import {
    composeBalancedStoryboardPrompt,
    createStudioStoryboardRow,
    normalizeStudioStoryboardAssets,
    patchStudioStoryboardRow,
    STUDIO_STORYBOARD_ROW_COLORS,
    studioStoryboardProgress,
    studioStoryboardRowsFromNode
} from '@/utils/studio/storyboard-script'
import {
    StudioStoryboardAssetPickerModal,
    StudioStoryboardDialogueModal,
    StudioStoryboardMovementModal,
    StudioStoryboardPromptModal,
    StudioStoryboardPromptMode,
    StudioStoryboardStream,
    StudioStoryboardTextModal
} from './studio-storyboard-script-editors'

export interface StudioStoryboardWorkflowDraft {
    rows: StudioStoryboardTableRow[]
    assets: StudioStoryboardAssetRef[]
    step: 1 | 2 | 3
    promptMode: 'smart' | 'balanced'
}

interface Props {
    open: boolean
    node: StudioCanvasNode
    onClose: () => void
    onSave: (draft: StudioStoryboardWorkflowDraft, recordHistory?: boolean) => void
}

const ASSET_SLOTS: Array<{kind: StudioStoryboardAssetKind; labelKey: string; hintKey: string}> = [
    {
        kind: 'scene',
        labelKey: 'components.studio.composer.studio.storyboard.script.workflow.modal.9b3f6f21',
        hintKey: 'components.studio.composer.studio.storyboard.script.workflow.modal.7db79ece'
    },
    {
        kind: 'character',
        labelKey: 'components.studio.composer.studio.storyboard.script.workflow.modal.f07d3c17',
        hintKey: 'components.studio.composer.studio.storyboard.script.workflow.modal.6dbd05b6'
    },
    {
        kind: 'prop',
        labelKey: 'components.studio.composer.studio.storyboard.script.workflow.modal.fc405cb4',
        hintKey: 'components.studio.composer.studio.storyboard.script.workflow.modal.51957678'
    }
]

export function StudioStoryboardScriptWorkflowModal({open, node, onClose, onSave}: Props) {
    const translate = useTranslation()
    const canvasRuntime = useCanvasProjectRuntime()
    const nodes = useStudioUiStore((state) => state.nodes)
    const deleteNodes = useStudioUiStore((state) => state.deleteNodes)
    const selectNodes = useStudioUiStore((state) => state.selectNodes)
    const {ensureLoaded, shotSizeOptions, cameraMovementOptions} = usePromptDictionary()
    const [rows, setRows] = useState(() => studioStoryboardRowsFromNode(node))
    const [assets, setAssets] = useState(() => normalizeStudioStoryboardAssets(node.data.storyboardAssets))
    const [step, setStep] = useState<1 | 2 | 3>(node.data.storyboardWorkflowStep ?? 1)
    const [promptMode, setPromptMode] = useState<'smart' | 'balanced'>(node.data.storyboardPromptMode ?? 'smart')
    const [textEditor, setTextEditor] = useState<{
        rowId: string
        field: 'description' | 'lighting' | 'soundEffect'
        title: string
    } | null>(null)
    const [dialogueRowId, setDialogueRowId] = useState<string | null>(null)
    const [movementRowId, setMovementRowId] = useState<string | null>(null)
    const [promptRowId, setPromptRowId] = useState<string | null>(null)
    const [assetPickerKind, setAssetPickerKind] = useState<StudioStoryboardAssetKind | null>(null)
    const [savingAssetNodeId, setSavingAssetNodeId] = useState<string | null>(null)
    const imageNodes = useMemo(
        () =>
            nodes.filter(
                (item) =>
                    !item.hidden &&
                    Boolean(item.data.mediaUrl) &&
                    (item.data.kind === 'image' || item.data.mediaKind === 'image')
            ),
        [nodes]
    )
    const shotOptions = useMemo(
        () =>
            shotSizeOptions.map((item) => ({
                label: item.value,
                value: item.value
            })),
        [shotSizeOptions]
    )
    const movementOptions = useMemo(
        () =>
            cameraMovementOptions.map((item) => ({
                label: item.value,
                value: item.value,
                imageUrl: item.image || undefined
            })),
        [cameraMovementOptions]
    )
    const availableImageIds = useMemo(() => new Set(imageNodes.map((item) => item.id)), [imageNodes])
    const validAssets = useMemo(
        () => normalizeStudioStoryboardAssets(assets, availableImageIds),
        [assets, availableImageIds]
    )
    const progress = useMemo(() => studioStoryboardProgress(rows, validAssets), [rows, validAssets])
    const smartDisabledReason = translate('components.studio.composer.studio.storyboard.script.workflow.modal.278467ab')
    const busy = false
    const visibleStep: 1 | 2 | 3 = step

    useEffect(() => {
        void ensureLoaded()
    }, [ensureLoaded])
    useEffect(() => {
        if (!open) return
        setRows(studioStoryboardRowsFromNode(node))
        setAssets(normalizeStudioStoryboardAssets(node.data.storyboardAssets))
        setStep(node.data.storyboardWorkflowStep ?? 1)
        setPromptMode(node.data.storyboardPromptMode ?? 'smart')
    }, [open, node.id])

    const buildDraft = (
        nextRows = rows,
        nextAssets = validAssets,
        nextStep = step,
        nextMode = promptMode
    ): StudioStoryboardWorkflowDraft => ({
        rows: nextRows,
        assets: nextAssets,
        step: nextStep,
        promptMode: nextMode
    })
    const flushSave = (
        nextRows = rows,
        nextAssets = validAssets,
        nextStep = step,
        nextMode = promptMode,
        recordHistory = false
    ) => onSave(buildDraft(nextRows, nextAssets, nextStep, nextMode), recordHistory)
    const requestClose = () => {
        flushSave(rows, validAssets, step, promptMode, true)
        onClose()
    }
    const persist = (nextRows = rows, nextAssets = validAssets, nextStep = step, nextMode = promptMode) =>
        flushSave(nextRows, nextAssets, nextStep, nextMode, false)
    const patchRow = (id: string, patch: Partial<StudioStoryboardTableRow>) => {
        const next = rows.map((row) => (row.id === id ? patchStudioStoryboardRow(row, patch) : row))
        setRows(next)
        persist(next)
    }
    const addRow = () => {
        if (rows.length >= 100) {
            message.info(translate('components.studio.composer.studio.storyboard.script.workflow.modal.e3f29b19'))
            return
        }
        const next = [...rows, createStudioStoryboardRow(rows.length + 1)]
        setRows(next)
        persist(next)
    }
    const removeRow = (id: string) => {
        if (rows.length === 1) {
            message.info(translate('components.studio.composer.studio.storyboard.script.workflow.modal.dfd225b4'))
            return
        }
        const next = rows
            .filter((row) => row.id !== id)
            .map((row, index) => ({
                ...row,
                shot: translate('components.studio.composer.studio.storyboard.script.workflow.modal.71f26509', {
                    p0: index + 1
                })
            }))
        setRows(next)
        persist(next)
    }
    const chooseStep = (next: 1 | 2 | 3) => {
        if (busy) {
            message.info(translate('components.studio.composer.studio.storyboard.script.workflow.modal.0ab446ae'))
            return
        }
        setStep(next)
        persist(rows, validAssets, next)
    }
    const chooseMode = (next: 'smart' | 'balanced') => {
        if (busy) return
        setPromptMode(next)
        persist(rows, validAssets, step, next)
    }
    const selectAsset = (kind: StudioStoryboardAssetKind, source: StudioCanvasNode) => {
        if (!source.data.mediaUrl) return
        const next = normalizeStudioStoryboardAssets(
            [
                ...validAssets.filter((asset) => asset.kind !== kind),
                {kind, nodeId: source.id, title: source.data.title, imageUrl: source.data.mediaUrl}
            ],
            availableImageIds
        )
        setAssets(next)
        persist(rows, next)
        setAssetPickerKind(null)
    }
    const clearAsset = (kind: StudioStoryboardAssetKind) => {
        const next = validAssets.filter((asset) => asset.kind !== kind)
        setAssets(next)
        persist(rows, next)
    }
    const jumpToNode = (nodeId: string) => {
        requestClose()
        selectNodes([nodeId])
        window.requestAnimationFrame(() =>
            window.dispatchEvent(new CustomEvent('studio:focus-node', {detail: {nodeId}}))
        )
    }
    const saveToPersonalAssets = async (source: StudioCanvasNode, kind: StudioStoryboardAssetKind) => {
        if (!source.data.mediaUrl || savingAssetNodeId) return
        setSavingAssetNodeId(source.id)
        try {
            await userAssetCustomCreate({
                assetType: kind,
                assetName: source.data.title,
                imageUrl: source.data.mediaUrl,
                promptText: source.data.prompt || undefined
            })
            message.success(translate('components.studio.composer.studio.storyboard.script.workflow.modal.6e525245'))
        } catch (error: unknown) {
            const detail = error as {msg?: string; message?: string}
            message.error(
                detail.msg ||
                    detail.message ||
                    translate('components.studio.composer.studio.storyboard.script.workflow.modal.e04f184b')
            )
        } finally {
            setSavingAssetNodeId(null)
        }
    }
    const confirmDeleteImageNode = (source: StudioCanvasNode) =>
        Modal.confirm({
            title: translate('components.studio.composer.studio.storyboard.script.workflow.modal.05c0c305', {
                p0: source.data.title ?? ''
            }),
            content: translate('components.studio.composer.studio.storyboard.script.workflow.modal.abf4a6ec'),
            okText: translate('components.studio.composer.studio.storyboard.script.workflow.modal.274c0925'),
            cancelText: translate('components.studio.composer.studio.storyboard.script.workflow.modal.000894d0'),
            okButtonProps: {danger: true},
            className: 'create-flow-modal',
            async onOk() {
                try {
                    if (canvasRuntime) await canvasRuntime.deleteNodes([source.id])
                    else deleteNodes([source.id])
                    const next = validAssets.filter((asset) => asset.nodeId !== source.id)
                    setAssets(next)
                    persist(rows, next)
                } catch (error: unknown) {
                    message.error(
                        apiErrorMessage(
                            error,
                            translate('components.studio.composer.studio.storyboard.script.workflow.modal.2bfc8f85')
                        )
                    )
                    throw error
                }
            }
        })
    const synthesize = (targetRows = rows) => {
        if (!targetRows.every((row) => row.description.trim())) {
            message.warning(translate('components.studio.composer.studio.storyboard.script.workflow.modal.928a26b6'))
            return
        }
        if (promptMode === 'smart') {
            message.error(smartDisabledReason)
            return
        }
        const generated = targetRows.map((row) => ({...row, ...composeBalancedStoryboardPrompt(row)}))
        const byId = new Map(generated.map((row) => [row.id, row]))
        const next = rows.map((row) => byId.get(row.id) ?? row)
        setRows(next)
        persist(next)
        message.success(translate('components.studio.composer.studio.storyboard.script.workflow.modal.4fc4d18e'))
    }

    const activeTextRow = textEditor ? rows.find((row) => row.id === textEditor.rowId) : undefined
    const activeDialogueRow = rows.find((row) => row.id === dialogueRowId)
    const activeMovementRow = rows.find((row) => row.id === movementRowId)
    const activePromptRow = rows.find((row) => row.id === promptRowId)
    return (
        <Modal
            open={open}
            width="100%"
            title={null}
            footer={null}
            closable={false}
            keyboard={!busy}
            mask={{closable: false}}
            style={{top: 0, maxWidth: '100vw', paddingBottom: 0}}
            className="create-flow-modal studio-storyboard-table-modal studio-storyboard-workflow-modal"
            onCancel={requestClose}
        >
            <div className="studio-storyboard-workflow">
                <StepHeader
                    active={visibleStep}
                    progress={progress}
                    disabled={busy}
                    onStep={chooseStep}
                    onClose={
                        busy
                            ? () =>
                                  message.info(
                                      translate(
                                          'components.studio.composer.studio.storyboard.script.workflow.modal.320f8ab5'
                                      )
                                  )
                            : requestClose
                    }
                />
                <main>
                    {visibleStep === 1 ? (
                        <ShotTable
                            rows={rows}
                            shotSizeOptions={shotOptions}
                            onPatch={patchRow}
                            onAdd={addRow}
                            onRemove={removeRow}
                            onOpenText={(rowId, field, title) => setTextEditor({rowId, field, title})}
                            onOpenDialogue={setDialogueRowId}
                            onOpenMovement={setMovementRowId}
                            onOpenPrompt={setPromptRowId}
                        />
                    ) : null}
                    {visibleStep === 2 ? (
                        <AssetStep
                            assets={validAssets}
                            imageNodes={imageNodes}
                            savingAssetNodeId={savingAssetNodeId}
                            onOpenPicker={setAssetPickerKind}
                            onClear={clearAsset}
                            onJump={jumpToNode}
                            onSavePersonal={(source, kind) => {
                                void saveToPersonalAssets(source, kind)
                            }}
                            onDelete={confirmDeleteImageNode}
                        />
                    ) : null}
                    {visibleStep === 3 ? (
                        <SynthesisStep
                            rows={rows}
                            promptMode={promptMode}
                            smartDisabledReason={smartDisabledReason}
                            synthesizing={false}
                            streamPreview=""
                            onMode={chooseMode}
                            onOpenPrompt={setPromptRowId}
                            onSynthesize={() => synthesize()}
                            onStop={() => undefined}
                        />
                    ) : null}
                </main>
                <footer className="studio-storyboard-workflow__footer">
                    <button
                        type="button"
                        className="studio-storyboard-workflow__nav"
                        disabled={visibleStep === 1 || busy}
                        onClick={() => chooseStep((visibleStep - 1) as 1 | 2)}
                    >
                        {translate('components.studio.composer.studio.storyboard.script.workflow.modal.2c40d904')}
                    </button>
                    <span>
                        {translate('components.studio.composer.studio.storyboard.script.workflow.modal.a3fd9add', {
                            p0: progress.promptCount ?? '',
                            p1: progress.totalShots ?? ''
                        })}
                    </span>
                    {visibleStep < 3 ? (
                        <button
                            type="button"
                            className="studio-storyboard-workflow__nav is-primary"
                            disabled={busy}
                            onClick={() => chooseStep((visibleStep + 1) as 2 | 3)}
                        >
                            {translate('components.studio.composer.studio.storyboard.script.workflow.modal.524bea38', {
                                p0:
                                    (visibleStep === 1
                                        ? translate(
                                              'components.studio.composer.studio.storyboard.script.workflow.modal.d8f50eb8'
                                          )
                                        : translate(
                                              'components.studio.composer.studio.storyboard.script.workflow.modal.cc6d3ca9'
                                          )) ?? ''
                            })}
                        </button>
                    ) : (
                        <button
                            type="button"
                            className="studio-storyboard-workflow__nav is-primary"
                            disabled={!progress.complete || busy}
                            onClick={requestClose}
                        >
                            <CheckOutlined />
                            {translate('components.studio.composer.studio.storyboard.script.workflow.modal.a479a2f6')}
                        </button>
                    )}
                </footer>
            </div>
            {activeTextRow && textEditor ? (
                <StudioStoryboardTextModal
                    key={`${activeTextRow.id}:${textEditor.field}:${activeTextRow[textEditor.field]}`}
                    open
                    title={textEditor.title}
                    value={activeTextRow[textEditor.field]}
                    placeholder={
                        textEditor.field === 'soundEffect'
                            ? translate('components.studio.composer.studio.storyboard.script.workflow.modal.62d13898')
                            : translate('components.studio.composer.studio.storyboard.script.workflow.modal.3fbf2f53')
                    }
                    onClose={() => setTextEditor(null)}
                    onSave={(value) => {
                        patchRow(activeTextRow.id, {[textEditor.field]: value})
                        setTextEditor(null)
                    }}
                />
            ) : null}
            {activeDialogueRow ? (
                <StudioStoryboardDialogueModal
                    key={`${activeDialogueRow.id}:${JSON.stringify(activeDialogueRow.dialogue)}`}
                    row={activeDialogueRow}
                    onClose={() => setDialogueRowId(null)}
                    onSave={(dialogue) => {
                        patchRow(activeDialogueRow.id, {dialogue})
                        setDialogueRowId(null)
                    }}
                />
            ) : null}
            {activeMovementRow ? (
                <StudioStoryboardMovementModal
                    key={`${activeMovementRow.id}:${activeMovementRow.cameraMovement}`}
                    row={activeMovementRow}
                    options={movementOptions}
                    onClose={() => setMovementRowId(null)}
                    onSave={(cameraMovement) => {
                        patchRow(activeMovementRow.id, {cameraMovement})
                        setMovementRowId(null)
                    }}
                />
            ) : null}
            {activePromptRow ? (
                <StudioStoryboardPromptModal
                    key={`${activePromptRow.id}:${activePromptRow.finalPrompt}:${activePromptRow.motionPrompt}`}
                    row={activePromptRow}
                    promptMode={promptMode}
                    smartDisabledReason={smartDisabledReason}
                    loading={false}
                    streamPreview=""
                    onMode={chooseMode}
                    onClose={() => setPromptRowId(null)}
                    onPatch={(patch) => patchRow(activePromptRow.id, patch)}
                    onSynthesize={() => synthesize([activePromptRow])}
                    onStop={() => undefined}
                />
            ) : null}
            <StudioStoryboardAssetPickerModal
                openKind={assetPickerKind}
                nodes={imageNodes}
                onClose={() => setAssetPickerKind(null)}
                onSelect={(source) => assetPickerKind && selectAsset(assetPickerKind, source)}
            />
        </Modal>
    )
}

function StepHeader({
    active,
    progress,
    disabled,
    onStep,
    onClose
}: {
    active: 1 | 2 | 3
    progress: ReturnType<typeof studioStoryboardProgress>
    disabled: boolean
    onStep: (step: 1 | 2 | 3) => void
    onClose: () => void
}) {
    const translate = useTranslation()
    const steps = [
        {
            id: 1 as const,
            label: translate('components.studio.composer.studio.storyboard.script.workflow.modal.df5a0caf'),
            detail: translate('components.studio.composer.studio.storyboard.script.workflow.modal.55f9e285', {
                p0: progress.confirmedShots ?? '',
                p1: progress.totalShots ?? ''
            })
        },
        {
            id: 2 as const,
            label: translate('components.studio.composer.studio.storyboard.script.workflow.modal.d8f50eb8'),
            detail: progress.assetCount
                ? translate('components.studio.composer.studio.storyboard.script.workflow.modal.373675a6', {
                      p0: progress.assetCount ?? ''
                  })
                : translate('components.studio.composer.studio.storyboard.script.workflow.modal.ea1ef903')
        },
        {
            id: 3 as const,
            label: translate('components.studio.composer.studio.storyboard.script.workflow.modal.cc6d3ca9'),
            detail: translate('components.studio.composer.studio.storyboard.script.workflow.modal.bd72ae04', {
                p0: progress.promptCount ?? '',
                p1: progress.totalShots ?? ''
            })
        }
    ]
    return (
        <header className="studio-storyboard-workflow__header">
            <div
                className="studio-storyboard-workflow__steps"
                role="tablist"
                aria-label={translate('components.studio.composer.studio.storyboard.script.workflow.modal.e352c39f')}
            >
                {steps.map((item, index) => (
                    <div key={item.id} className="studio-storyboard-workflow__step-wrap">
                        <button
                            type="button"
                            role="tab"
                            aria-selected={active === item.id}
                            disabled={disabled}
                            className={active === item.id ? 'is-active' : ''}
                            onClick={(event) => {
                                event.preventDefault()
                                event.stopPropagation()
                                onStep(item.id)
                            }}
                        >
                            <i>{item.id}</i>
                            <span>
                                <strong>{item.label}</strong>
                                <small>{item.detail}</small>
                            </span>
                        </button>
                        {index < 2 ? <b /> : null}
                    </div>
                ))}
            </div>
            <div className="studio-storyboard-workflow__summary">
                {translate('components.studio.composer.studio.storyboard.script.workflow.modal.cf8b61ef', {
                    p0: progress.promptCount ?? '',
                    p1: progress.totalShots ?? ''
                })}
            </div>
            <button
                type="button"
                className="studio-storyboard-workflow__close"
                aria-label={translate('components.studio.composer.studio.storyboard.script.workflow.modal.5d549bfd')}
                onClick={onClose}
            >
                ×
            </button>
        </header>
    )
}

function ShotTable({
    rows,
    shotSizeOptions,
    onPatch,
    onAdd,
    onRemove,
    onOpenText,
    onOpenDialogue,
    onOpenMovement,
    onOpenPrompt
}: {
    rows: StudioStoryboardTableRow[]
    shotSizeOptions: Array<{label: string; value: string}>
    onPatch: (id: string, patch: Partial<StudioStoryboardTableRow>) => void
    onAdd: () => void
    onRemove: (id: string) => void
    onOpenText: (id: string, field: 'description' | 'lighting' | 'soundEffect', title: string) => void
    onOpenDialogue: (id: string) => void
    onOpenMovement: (id: string) => void
    onOpenPrompt: (id: string) => void
}) {
    const translate = useTranslation()
    return (
        <div className="studio-storyboard-shot-table">
            <div className="studio-storyboard-shot-table__scroll">
                <div className="studio-storyboard-shot-table__head">
                    {[
                        translate('components.studio.composer.studio.storyboard.script.workflow.modal.c99a548e'),
                        translate('components.studio.composer.studio.storyboard.script.workflow.modal.89508d9b'),
                        translate('components.studio.composer.studio.storyboard.script.workflow.modal.3ac54de1'),
                        translate('components.studio.composer.studio.storyboard.script.workflow.modal.d56da378'),
                        translate('components.studio.composer.studio.storyboard.script.workflow.modal.6d44bc4a'),
                        translate('components.studio.composer.studio.storyboard.script.workflow.modal.8fdb4f5b'),
                        translate('components.studio.composer.studio.storyboard.script.workflow.modal.a32233bb'),
                        translate('components.studio.composer.studio.storyboard.script.workflow.modal.6e0af0ad'),
                        translate('components.studio.composer.studio.storyboard.script.workflow.modal.bde9d36c'),
                        translate('components.studio.composer.studio.storyboard.script.workflow.modal.a96c09ca')
                    ].map((item) => (
                        <span key={item}>{item}</span>
                    ))}
                </div>
                {rows.map((row, index) => (
                    <div
                        key={row.id}
                        className="studio-storyboard-shot-table__row"
                        style={{background: row.rowColor || undefined}}
                    >
                        <span>{index + 1}</span>
                        <DurationCell
                            key={`${row.id}:${row.duration}`}
                            value={row.duration}
                            onSave={(duration) => onPatch(row.id, {duration})}
                        />
                        <Cell
                            value={row.description}
                            onClick={() =>
                                onOpenText(
                                    row.id,
                                    'description',
                                    translate(
                                        'components.studio.composer.studio.storyboard.script.workflow.modal.937fd3eb',
                                        {p0: index + 1}
                                    )
                                )
                            }
                        />
                        <Select
                            variant="borderless"
                            value={row.shotSize || undefined}
                            placeholder="+"
                            options={shotSizeOptions}
                            onChange={(value) => onPatch(row.id, {shotSize: value})}
                        />
                        <Cell
                            value={row.lighting}
                            onClick={() =>
                                onOpenText(
                                    row.id,
                                    'lighting',
                                    translate(
                                        'components.studio.composer.studio.storyboard.script.workflow.modal.ac12caad',
                                        {p0: index + 1}
                                    )
                                )
                            }
                        />
                        <Cell value={dialogueSummary(row, translate)} onClick={() => onOpenDialogue(row.id)} />
                        <Cell
                            value={row.soundEffect}
                            onClick={() =>
                                onOpenText(
                                    row.id,
                                    'soundEffect',
                                    translate(
                                        'components.studio.composer.studio.storyboard.script.workflow.modal.ba40628c',
                                        {p0: index + 1}
                                    )
                                )
                            }
                        />
                        <Cell value={row.cameraMovement} onClick={() => onOpenMovement(row.id)} />
                        <button
                            type="button"
                            className="studio-storyboard-cell-button studio-storyboard-cell-button--prompt"
                            onClick={() => onOpenPrompt(row.id)}
                        >
                            {row.finalPrompt && row.motionPrompt
                                ? translate(
                                      'components.studio.composer.studio.storyboard.script.workflow.modal.249b18db'
                                  )
                                : translate(
                                      'components.studio.composer.studio.storyboard.script.workflow.modal.d029f359'
                                  )}
                        </button>
                        <StudioCanvasPopover
                            trigger="click"
                            placement="bottomRight"
                            arrow={false}
                            content={<RowActions row={row} onPatch={onPatch} onRemove={onRemove} />}
                        >
                            <button type="button" className="studio-storyboard-row-menu">
                                <EllipsisOutlined />
                            </button>
                        </StudioCanvasPopover>
                    </div>
                ))}
            </div>
            <button
                type="button"
                className="studio-storyboard-add-shot"
                disabled={rows.length >= 100}
                title={
                    rows.length >= 100
                        ? translate('components.studio.composer.studio.storyboard.script.workflow.modal.e3f29b19')
                        : undefined
                }
                onClick={onAdd}
            >
                <PlusOutlined />
                {rows.length >= 100
                    ? translate('components.studio.composer.studio.storyboard.script.workflow.modal.9b5f4b38')
                    : translate('components.studio.composer.studio.storyboard.script.workflow.modal.c8c174c9')}
            </button>
        </div>
    )
}

function DurationCell({value, onSave}: {value: number; onSave: (value: number) => void}) {
    useTranslation()
    const clampDuration = (next: number | null) => Math.min(10, Math.max(3, Number(next) || 5))
    return (
        <Space.Compact className="studio-storyboard-duration">
            <InputNumber
                min={3}
                max={10}
                precision={0}
                controls={false}
                value={value}
                onChange={(next) => onSave(clampDuration(next))}
            />
            <span className="studio-storyboard-duration__suffix">s</span>
        </Space.Compact>
    )
}

function Cell({value, onClick}: {value: string; onClick: () => void}) {
    useTranslation()
    return (
        <button type="button" className="studio-storyboard-cell-button" title={value} onClick={onClick}>
            {value || '+'}
        </button>
    )
}

function RowActions({
    row,
    onPatch,
    onRemove
}: {
    row: StudioStoryboardTableRow
    onPatch: (id: string, patch: Partial<StudioStoryboardTableRow>) => void
    onRemove: (id: string) => void
}) {
    const translate = useTranslation()
    return (
        <div className="studio-storyboard-row-actions">
            <span>{translate('components.studio.composer.studio.storyboard.script.workflow.modal.f476c497')}</span>
            <div>
                {STUDIO_STORYBOARD_ROW_COLORS.map((color) => (
                    <button
                        key={color || 'none'}
                        type="button"
                        className={row.rowColor === color || (!row.rowColor && !color) ? 'is-active' : ''}
                        style={{background: color || 'transparent'}}
                        aria-label={
                            color
                                ? translate(
                                      'components.studio.composer.studio.storyboard.script.workflow.modal.3baa7b44',
                                      {p0: color ?? ''}
                                  )
                                : translate(
                                      'components.studio.composer.studio.storyboard.script.workflow.modal.59a1c2de'
                                  )
                        }
                        onClick={() => onPatch(row.id, {rowColor: color || undefined})}
                    />
                ))}
            </div>
            <button type="button" onClick={() => onRemove(row.id)}>
                <DeleteOutlined />
                {translate('components.studio.composer.studio.storyboard.script.workflow.modal.9c197ff6')}
            </button>
        </div>
    )
}

function AssetStep({
    assets,
    imageNodes,
    savingAssetNodeId,
    onOpenPicker,
    onClear,
    onJump,
    onSavePersonal,
    onDelete
}: {
    assets: StudioStoryboardAssetRef[]
    imageNodes: StudioCanvasNode[]
    savingAssetNodeId: string | null
    onOpenPicker: (kind: StudioStoryboardAssetKind) => void
    onClear: (kind: StudioStoryboardAssetKind) => void
    onJump: (nodeId: string) => void
    onSavePersonal: (node: StudioCanvasNode, kind: StudioStoryboardAssetKind) => void
    onDelete: (node: StudioCanvasNode) => void
}) {
    const translate = useTranslation()
    return (
        <div className="studio-storyboard-assets">
            {ASSET_SLOTS.map((slot) => {
                const asset = assets.find((item) => item.kind === slot.kind)
                const source = asset ? imageNodes.find((item) => item.id === asset.nodeId) : undefined
                const label = translate(slot.labelKey)
                return (
                    <section key={slot.kind}>
                        <header>
                            <strong>{label}</strong>
                            <span>{translate(slot.hintKey)}</span>
                        </header>
                        {asset && source ? (
                            <div className="studio-storyboard-asset-card">
                                <img src={asset.imageUrl} alt={asset.title} />
                                <span>{asset.title}</span>
                                <StudioCanvasPopover
                                    trigger="click"
                                    placement="bottomRight"
                                    arrow={false}
                                    content={
                                        <div className="studio-storyboard-asset-actions">
                                            <button
                                                type="button"
                                                onClick={() =>
                                                    openImagePreviewModal({url: asset.imageUrl, title: asset.title})
                                                }
                                            >
                                                <EyeOutlined />
                                                {translate(
                                                    'components.studio.composer.studio.storyboard.script.workflow.modal.16a0a9b0'
                                                )}
                                            </button>
                                            <button type="button" onClick={() => onOpenPicker(slot.kind)}>
                                                <SwapOutlined />
                                                {translate(
                                                    'components.studio.composer.studio.storyboard.script.workflow.modal.df7bd708'
                                                )}
                                            </button>
                                            <button type="button" onClick={() => onJump(source.id)}>
                                                {translate(
                                                    'components.studio.composer.studio.storyboard.script.workflow.modal.bbf02f13'
                                                )}
                                            </button>
                                            <button type="button" onClick={() => onClear(slot.kind)}>
                                                {translate(
                                                    'components.studio.composer.studio.storyboard.script.workflow.modal.9455e6c2'
                                                )}
                                            </button>
                                            <button
                                                type="button"
                                                disabled={savingAssetNodeId === source.id}
                                                onClick={() => onSavePersonal(source, slot.kind)}
                                            >
                                                {savingAssetNodeId === source.id ? (
                                                    <LoadingOutlined />
                                                ) : (
                                                    <SaveOutlined />
                                                )}
                                                {translate(
                                                    'components.studio.composer.studio.storyboard.script.workflow.modal.c448301c',
                                                    {p0: label}
                                                )}
                                            </button>
                                            <button
                                                type="button"
                                                className="is-danger"
                                                onClick={() => onDelete(source)}
                                            >
                                                <DeleteOutlined />
                                                {translate(
                                                    'components.studio.composer.studio.storyboard.script.workflow.modal.274c0925'
                                                )}
                                            </button>
                                        </div>
                                    }
                                >
                                    <button type="button" className="studio-storyboard-asset-card__menu">
                                        <EllipsisOutlined />
                                    </button>
                                </StudioCanvasPopover>
                            </div>
                        ) : (
                            <button
                                type="button"
                                className="studio-storyboard-asset-empty"
                                onClick={() => onOpenPicker(slot.kind)}
                            >
                                <PlusOutlined />
                                <span>
                                    {translate(
                                        'components.studio.composer.studio.storyboard.script.workflow.modal.4e5ab6e9',
                                        {p0: label}
                                    )}
                                </span>
                            </button>
                        )}
                    </section>
                )
            })}
        </div>
    )
}

function SynthesisStep({
    rows,
    promptMode,
    smartDisabledReason,
    synthesizing,
    streamPreview,
    onMode,
    onOpenPrompt,
    onSynthesize,
    onStop
}: {
    rows: StudioStoryboardTableRow[]
    promptMode: 'smart' | 'balanced'
    smartDisabledReason: string | null
    synthesizing: boolean
    streamPreview: string
    onMode: (mode: 'smart' | 'balanced') => void
    onOpenPrompt: (id: string) => void
    onSynthesize: () => void
    onStop: () => void
}) {
    const translate = useTranslation()
    const disabled = promptMode === 'smart' && Boolean(smartDisabledReason)
    return (
        <div className="studio-storyboard-synthesis">
            <div className="studio-storyboard-synthesis__toolbar">
                <StudioStoryboardPromptMode value={promptMode} disabled={synthesizing} onChange={onMode} />
                {synthesizing ? (
                    <Button danger onClick={onStop}>
                        {translate('components.studio.composer.studio.storyboard.script.workflow.modal.803bdf43')}
                    </Button>
                ) : (
                    <Button
                        type="primary"
                        title={disabled ? smartDisabledReason || undefined : undefined}
                        disabled={disabled}
                        onClick={onSynthesize}
                    >
                        <ThunderboltOutlined />
                        {translate('components.studio.composer.studio.storyboard.script.workflow.modal.e18ef5bd')}
                    </Button>
                )}
            </div>
            {disabled ? <p className="studio-storyboard-synthesis__warning">{smartDisabledReason}</p> : null}
            {synthesizing ? <StudioStoryboardStream content={streamPreview} /> : null}
            <div className="studio-storyboard-synthesis__list">
                {rows.map((row, index) => (
                    <button key={row.id} type="button" disabled={synthesizing} onClick={() => onOpenPrompt(row.id)}>
                        <i>{index + 1}</i>
                        <span>
                            <strong>
                                {row.shot} · {row.duration}s
                            </strong>
                            <small>
                                {row.description ||
                                    translate(
                                        'components.studio.composer.studio.storyboard.script.workflow.modal.981cb23e'
                                    )}
                            </small>
                        </span>
                        <em className={row.finalPrompt && row.motionPrompt ? 'is-complete' : ''}>
                            {row.finalPrompt && row.motionPrompt
                                ? translate(
                                      'components.studio.composer.studio.storyboard.script.workflow.modal.249b18db'
                                  )
                                : translate(
                                      'components.studio.composer.studio.storyboard.script.workflow.modal.2e4c6a5a'
                                  )}
                        </em>
                    </button>
                ))}
            </div>
        </div>
    )
}

function dialogueSummary(row: StudioStoryboardTableRow, translate: ReturnType<typeof useTranslation>): string {
    return row.dialogue
        .filter((item) => item.content.trim())
        .map((item) =>
            item.kind === 'narration'
                ? translate('components.studio.composer.studio.storyboard.script.workflow.modal.8fc8a04b', {
                      p0: item.content ?? ''
                  })
                : translate('components.studio.composer.studio.storyboard.script.workflow.modal.376c2438', {
                      p0:
                          (item.speaker ||
                              translate(
                                  'components.studio.composer.studio.storyboard.script.workflow.modal.424c3afa'
                              )) ??
                          '',
                      p1: item.content ?? ''
                  })
        )
        .join('\n')
}
