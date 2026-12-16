'use client'

import {useTranslation} from '@/locales'
import {useEffect, useMemo, useRef, useState} from 'react'
import {Button, message, Modal, Tooltip} from 'antd'
import {CloseOutlined} from '@ant-design/icons'
import dialogSelectNorRaw from '@/assets/img/icon/dialog-select-nor.svg'
import dialogSelectSelRaw from '@/assets/img/icon/dialog-select-sel.svg'
import {emptyImageIconUrl as emptyImageIconRaw} from '@/utils/empty-image-icon'
import {assetUrl} from '@/utils/asset-url'
import {ShimmerVideo} from '@/components/share/media/shimmer-video'
import {BillingQuoteHint} from '@/components/share/billing/billing-quote-hint'
import {useBillingQuote} from '@/hooks/use-billing-quote'
import type {DubbingPanel, StoryboardPanel, StoryboardVideoPanel} from '@/types/creation'
import type {UserStoryboardListRow} from '@/types/business-api'
import {parseServerStoryboardId} from '@/hooks/use-storyboard-workbench-mutations'
import {useCreationStore} from '@/stores/canvas/creation'
import {getRouteLikeSnapshot} from '@/hooks/use-route-like'
import {resolveStoryScriptSaveContext} from '@/utils/story-script-save-context'
import {userStoryboardList} from '@/utils/business-api'
import {
    resolveBatchDubbingCardSpeakerMeta,
    storyboardRowHasDubbingDialogue,
    storyboardRowNeedsNoDubbing
} from '@/utils/storyboard-dubbing-speaker'
import {mapStoryboardListRowToPanel} from '@/utils/storyboard-panel-map'
import {applyStoryboardScriptPanelsFromApi} from '@/hooks/use-create-flow-storyboard-sync'
import {formatLegacyDubbingCardTitle} from '@/utils/steps/legacy-zh'
import './batch-regenerate-dubbing-modal-styles'

const dialogSelectNorIcon = assetUrl(dialogSelectNorRaw)
const dialogSelectSelIcon = assetUrl(dialogSelectSelRaw)
const emptyImageIconUrl = assetUrl(emptyImageIconRaw)

export interface BatchRegenerateDubbingModalProps {
    open: boolean
    panels: DubbingPanel[]
    scriptPanels?: StoryboardPanel[]
    videoPanels?: StoryboardVideoPanel[]
    sceneCharacters?: string[]
    title?: string
    preselectAll?: boolean
    overwrite?: boolean
    onOpenChange: (open: boolean) => void
    onBatchGenerate: (
        selectedPanelIds: string[],
        options: {
            overwrite?: boolean
        }
    ) => void
}

export function BatchRegenerateDubbingModal({
    open,
    panels,
    scriptPanels = [],
    videoPanels = [],
    sceneCharacters: _sceneCharacters = [],
    title: titleProp,
    preselectAll = false,
    overwrite = false,
    onOpenChange,
    onBatchGenerate
}: BatchRegenerateDubbingModalProps) {
    const translate = useTranslation()
    const title = titleProp ?? translate('components.steps.batch.regenerate.dubbing.modal.86821076')
    const modalTitle = title

    const [selectedIds, setSelectedIds] = useState<Set<string>>(() => new Set())
    const [listLoading, setListLoading] = useState(false)
    const modalOpenInitGenRef = useRef(0)
    const [storyboardRowsById, setStoryboardRowsById] = useState<Map<number, UserStoryboardListRow>>(() => new Map())
    const [refreshedDubbingPanels, setRefreshedDubbingPanels] = useState<DubbingPanel[] | null>(null)
    const [refreshedScriptPanels, setRefreshedScriptPanels] = useState<StoryboardPanel[] | null>(null)
    const [refreshedVideoPanels, setRefreshedVideoPanels] = useState<StoryboardVideoPanel[] | null>(null)
    const [billingContext, setBillingContext] = useState<{
        projectId: number
        episodeId: number
    } | null>(null)

    const effectivePanels = refreshedDubbingPanels ?? panels
    const effectiveScriptPanels = refreshedScriptPanels ?? scriptPanels
    const effectiveVideoPanels = refreshedVideoPanels ?? videoPanels

    function resetModalSessionState() {
        setSelectedIds(new Set())
        setStoryboardRowsById(new Map())
        setRefreshedDubbingPanels(null)
        setRefreshedScriptPanels(null)
        setRefreshedVideoPanels(null)
        setBillingContext(null)
    }

    function resolveStoryboardIdForPanel(panel: DubbingPanel, panelIndex: number): number | null {
        const fromScript = parseServerStoryboardId(effectiveScriptPanels?.[panelIndex]?.id ?? '')
        if (fromScript != null) return fromScript
        return parseServerStoryboardId(panel.id)
    }

    function hasApiListLoaded(): boolean {
        return storyboardRowsById.size > 0
    }

    function pickLocalStoryboardVideoUrl(panelIndex: number): string {
        const panel = effectivePanels[panelIndex]
        if (panel?.dubbingLipSyncVideoUrl) return panel.dubbingLipSyncVideoUrl
        const fromPanel = effectiveVideoPanels?.[panelIndex]
        const url = String(fromPanel?.finalVideoUrl ?? '').trim()
        if (url) return url
        const main = fromPanel?.videos?.find((v) => v.isStoryboardVideo && String(v.url ?? '').trim())
        return String(main?.url ?? '').trim()
    }

    function hasLocalStoryboardSourceVideo(panelIndex: number): boolean {
        const fromPanel = effectiveVideoPanels?.[panelIndex]
        if (String(fromPanel?.finalVideoUrl ?? '').trim()) return true
        if (fromPanel?.videos?.some((v) => v.isStoryboardVideo && String(v.url ?? '').trim())) return true
        return !!String(effectivePanels[panelIndex]?.dubbingLipSyncVideoUrl ?? '').trim()
    }

    function pickStoryboardVideoUrl(storyboardId: number | null, panelIndex: number): string {
        if (storyboardId != null && hasApiListLoaded()) {
            const row = storyboardRowsById.get(storyboardId)
            if (row) {
                const fromSourceVideo = String(row.finalVideoUrl ?? '').trim()
                if (fromSourceVideo) return fromSourceVideo
                const fromCompose = String(row.finalComposeVideoUrl ?? '').trim()
                if (fromCompose) return fromCompose
            }
            return pickLocalStoryboardVideoUrl(panelIndex)
        }
        return pickLocalStoryboardVideoUrl(panelIndex)
    }

    function hasStoryboardSourceVideo(storyboardId: number | null, panelIndex: number): boolean {
        if (storyboardId != null && hasApiListLoaded()) {
            const row = storyboardRowsById.get(storyboardId)
            if (row) {
                if (String(row.finalVideoUrl ?? '').trim()) return true
                if (row.finalVideoId != null && Number(row.finalVideoId) > 0) return true
                if (String(row.finalComposeVideoUrl ?? '').trim()) return true
            }
            return hasLocalStoryboardSourceVideo(panelIndex)
        }
        return hasLocalStoryboardSourceVideo(panelIndex)
    }

    function resolveDisabledTooltip(item: {
        hasSourceVideo: boolean
        needsNoDubbing: boolean
        hasDialogue: boolean
    }): string {
        if (!item.hasSourceVideo) return translate('components.steps.batch.regenerate.dubbing.modal.8deabe79')
        if (item.needsNoDubbing) return translate('components.steps.batch.regenerate.dubbing.modal.e613c77c')
        if (!item.hasDialogue) return translate('components.steps.batch.regenerate.dubbing.modal.cebea2b8')
        return ''
    }

    function isStoryboardDubbingDone(storyboardId: number | null, panel: DubbingPanel): boolean {
        if (storyboardId != null && hasApiListLoaded()) {
            const row = storyboardRowsById.get(storyboardId)
            if (!row) return false
            return !!String(row.finalComposeVideoUrl ?? '').trim()
        }
        if (panel.status === 'done') return true
        if (String(panel.dubbingLipSyncVideoUrl ?? '').trim()) return true
        return false
    }

    function formatCardTitle(title: string) {
        return formatLegacyDubbingCardTitle(
            title,
            translate,
            'components.steps.batch.regenerate.dubbing.modal.33b051fa'
        )
    }

    const cardList = effectivePanels.map((panel, i) => {
        const storyboardId = resolveStoryboardIdForPanel(panel, i)
        const row = storyboardId != null ? storyboardRowsById.get(storyboardId) : undefined
        const scriptPanel = effectiveScriptPanels?.[i]
        const speakerMeta = resolveBatchDubbingCardSpeakerMeta({
            speakerRoles: row?.speakerRoles ?? scriptPanel?.speakerRoles,
            speakerVoices: row?.speakerVoices ?? scriptPanel?.speakerVoices,
            fallbackSpeakerRole: panel.speakerRole,
            fallbackVoiceName: panel.dubbingVoiceName
        })
        const thumbnailUrl = pickStoryboardVideoUrl(storyboardId, i)
        const hasSourceVideo = hasStoryboardSourceVideo(storyboardId, i)
        const hasDialogue =
            storyboardRowHasDubbingDialogue(row) ||
            !!String(scriptPanel?.dialogueText ?? '').trim() ||
            !!scriptPanel?.scriptContent?.trim() ||
            !!panel.dialogue?.trim()
        const needsNoDubbing = storyboardRowNeedsNoDubbing(row)
        const canSelect = hasSourceVideo && hasDialogue && !needsNoDubbing
        return {
            panel,
            panelIndex: i,
            thumbnailUrl,
            hasSourceVideo,
            hasDialogue,
            needsNoDubbing,
            speakerRole: speakerMeta.speakerRole,
            voiceName: speakerMeta.voiceName,
            isDubbingDone: isStoryboardDubbingDone(storyboardId, panel),
            storyboardId,
            canSelect,
            disabledTooltip: canSelect ? '' : resolveDisabledTooltip({hasSourceVideo, needsNoDubbing, hasDialogue})
        }
    })

    const selectableCount = cardList.filter((c) => c.canSelect).length

    const pendingCount = cardList.filter((c) => c.canSelect && !c.isDubbingDone).length

    const isAllSelectableChecked = (() => {
        const selectable = cardList.filter((c) => c.canSelect)
        if (selectable.length === 0) return false
        return selectable.every((c) => selectedIds.has(c.panel.id))
    })()
    const quoteRequest = useMemo(() => {
        if (!open || !billingContext || selectedIds.size === 0) return null
        const storyboardIds = cardList
            .filter((item) => item.storyboardId != null && selectedIds.has(item.panel.id))
            .map((item) => item.storyboardId as number)
        if (!storyboardIds.length) return null
        return {
            quoteType: 'STORYBOARD_AUDIO_BATCH',
            payload: {
                projectId: billingContext.projectId,
                episodeId: billingContext.episodeId,
                storyboardIds,
                overwrite,
                resolution: 'FHD'
            }
        }
    }, [billingContext, cardList, open, overwrite, selectedIds])
    const batchQuote = useBillingQuote(quoteRequest)

    function toggleSelect(id: string) {
        const item = cardList.find((c) => c.panel.id === id)
        if (!item?.canSelect) return
        const next = new Set(selectedIds)
        if (next.has(id)) next.delete(id)
        else next.add(id)
        setSelectedIds(next)
    }

    function onCardClick(item: {panel: DubbingPanel; canSelect: boolean}) {
        if (item.canSelect) toggleSelect(item.panel.id)
    }

    function toggleSelectAll() {
        const selectable = cardList.filter((c) => c.canSelect).map((c) => c.panel.id)
        if (selectable.every((id) => selectedIds.has(id))) {
            const next = new Set(selectedIds)
            selectable.forEach((id) => next.delete(id))
            setSelectedIds(next)
        } else {
            const next = new Set(selectedIds)
            selectable.forEach((id) => next.add(id))
            setSelectedIds(next)
        }
    }

    async function loadModalListData(expectedGen: number) {
        setListLoading(true)
        try {
            const ctx = await resolveStoryScriptSaveContext(useCreationStore.getState(), getRouteLikeSnapshot())
            if (expectedGen !== modalOpenInitGenRef.current) return null
            if (!ctx) {
                message.warning(translate('components.steps.batch.regenerate.dubbing.modal.7465eb32'))
                return null
            }
            setBillingContext({projectId: ctx.projectId, episodeId: ctx.episodeId})

            const storyboardRows = await userStoryboardList({
                projectId: ctx.projectId,
                episodeId: ctx.episodeId
            })
            if (expectedGen !== modalOpenInitGenRef.current) return null

            const sorted = [...storyboardRows].sort((a, b) => (a.sortOrder ?? 0) - (b.sortOrder ?? 0))
            const scriptPanels = sorted.map((row, index) => mapStoryboardListRowToPanel(row, index))
            applyStoryboardScriptPanelsFromApi(scriptPanels)

            const rowMap = new Map<number, UserStoryboardListRow>()
            for (const row of storyboardRows) {
                const sid = Number(row.id)
                if (Number.isFinite(sid) && sid > 0) rowMap.set(sid, row)
            }
            setStoryboardRowsById(rowMap)
            const fresh = useCreationStore.getState()
            const nextScriptPanels = fresh.formData.storyboardScript.panels as StoryboardPanel[]
            const nextDubbingPanels = fresh.formData.dubbing.panels as DubbingPanel[]
            const nextVideoPanels = fresh.formData.storyboardVideo.panels as StoryboardVideoPanel[]
            setRefreshedScriptPanels(nextScriptPanels)
            setRefreshedDubbingPanels(nextDubbingPanels)
            setRefreshedVideoPanels(nextVideoPanels)
            return {
                rowMap,
                dubbingPanels: nextDubbingPanels,
                scriptPanels: nextScriptPanels,
                videoPanels: nextVideoPanels
            }
        } catch (e: unknown) {
            if (expectedGen !== modalOpenInitGenRef.current) return null
            const err = e as {msg?: string; message?: string}
            message.warning(
                err?.msg || err?.message || translate('components.steps.batch.regenerate.dubbing.modal.64989ddd')
            )
            return null
        } finally {
            if (expectedGen === modalOpenInitGenRef.current) setListLoading(false)
        }
    }

    function handleBatchGenerate() {
        if (selectedIds.size === 0 || listLoading) return
        onBatchGenerate([...selectedIds], {})
        onOpenChange(false)
    }

    function handleCancel() {
        onOpenChange(false)
    }

    async function handleModalContentInit() {
        if (!open) return
        const gen = ++modalOpenInitGenRef.current
        resetModalSessionState()
        const loaded = await loadModalListData(gen)
        if (gen !== modalOpenInitGenRef.current) return
        if (preselectAll) {
            const nextPanels = loaded?.dubbingPanels ?? panels
            const nextScripts = loaded?.scriptPanels ?? scriptPanels
            const nextVideos = loaded?.videoPanels ?? videoPanels
            const rowMap = loaded?.rowMap ?? new Map<number, UserStoryboardListRow>()
            const ids = nextPanels
                .filter((panel, i) => {
                    const fromScript = parseServerStoryboardId(nextScripts?.[i]?.id ?? '')
                    const storyboardId = fromScript != null ? fromScript : parseServerStoryboardId(panel.id)
                    const row = storyboardId != null ? rowMap.get(storyboardId) : undefined
                    const scriptPanel = nextScripts?.[i]
                    const hasDialogue =
                        storyboardRowHasDubbingDialogue(row) ||
                        !!String(scriptPanel?.dialogueText ?? '').trim() ||
                        !!scriptPanel?.scriptContent?.trim() ||
                        !!panel.dialogue?.trim()
                    const needsNoDubbing = storyboardRowNeedsNoDubbing(row)
                    let hasSourceVideo = false
                    if (storyboardId != null && rowMap.size > 0) {
                        const r = rowMap.get(storyboardId)
                        if (r) {
                            hasSourceVideo =
                                !!String(r.finalVideoUrl ?? '').trim() ||
                                (r.finalVideoId != null && Number(r.finalVideoId) > 0) ||
                                !!String(r.finalComposeVideoUrl ?? '').trim()
                        }
                    }
                    if (!hasSourceVideo) {
                        const fromPanel = nextVideos?.[i]
                        hasSourceVideo =
                            !!String(fromPanel?.finalVideoUrl ?? '').trim() ||
                            !!fromPanel?.videos?.some((v) => v.isStoryboardVideo && String(v.url ?? '').trim()) ||
                            !!String(panel.dubbingLipSyncVideoUrl ?? '').trim()
                    }
                    return hasSourceVideo && hasDialogue && !needsNoDubbing
                })
                .map((p) => p.id)
            setSelectedIds(new Set(ids))
        }
    }

    useEffect(() => {
        if (!open) {
            modalOpenInitGenRef.current++
            resetModalSessionState()
            return
        }
        void handleModalContentInit()
    }, [open])

    return (
        <Modal
            open={open}
            width={1100}
            footer={null}
            title={null}
            closable={false}
            className="batch-regenerate-dubbing-modal"
            wrapClassName="create-flow-modal batch-regenerate-dubbing-wrap"
            onCancel={handleCancel}
        >
            <div className="brdm">
                <header className="brdm-header">
                    <h2 className="brdm-title">{modalTitle}</h2>
                    <button
                        type="button"
                        className="brdm-close"
                        aria-label={translate('components.steps.batch.regenerate.dubbing.modal.5d549bfd')}
                        onClick={handleCancel}
                    >
                        <CloseOutlined />
                    </button>
                </header>

                <div className="brdm-toolbar">
                    <button type="button" className="brdm-select-all" onClick={toggleSelectAll}>
                        <img
                            className="brdm-check-icon"
                            src={isAllSelectableChecked ? dialogSelectSelIcon : dialogSelectNorIcon}
                            alt=""
                        />
                        <span className="brdm-select-all-text">
                            {translate('components.steps.batch.regenerate.dubbing.modal.1862e662', {
                                p0: selectedIds.size ?? '',
                                p1: selectableCount ?? ''
                            })}
                        </span>
                    </button>
                    <span className="brdm-pending">
                        {translate('components.steps.batch.regenerate.dubbing.modal.8a2e599e', {
                            p0: pendingCount ?? ''
                        })}
                    </span>
                </div>

                <div className="brdm-body">
                    {listLoading ? (
                        <div className="brdm-loading">
                            {translate('components.steps.batch.regenerate.dubbing.modal.074dea18')}
                        </div>
                    ) : (
                        <div className="brdm-grid">
                            {cardList.map((item) => {
                                const media = (
                                    <div className="brdm-card-media">
                                        {item.thumbnailUrl ? (
                                            <ShimmerVideo
                                                src={item.thumbnailUrl}
                                                videoClass="brdm-card-img"
                                                objectFit="cover"
                                                revealDirection="fade"
                                            />
                                        ) : (
                                            <div className="brdm-card-media-cover">
                                                <img
                                                    src={emptyImageIconUrl}
                                                    className="empty-image-icon empty-image-icon--xl brdm-card-placeholder-img"
                                                    alt=""
                                                />
                                            </div>
                                        )}
                                        {item.canSelect ? (
                                            <img
                                                className="brdm-card-select"
                                                src={
                                                    selectedIds.has(item.panel.id)
                                                        ? dialogSelectSelIcon
                                                        : dialogSelectNorIcon
                                                }
                                                alt=""
                                            />
                                        ) : null}
                                    </div>
                                )

                                const meta = (
                                    <div className="brdm-card-meta">
                                        <div className="brdm-card-name">{formatCardTitle(item.panel.title)}</div>

                                        {item.needsNoDubbing ? (
                                            <div className="brdm-card-field brdm-card-field--static brdm-card-field--no-dubbing">
                                                {translate('components.steps.batch.regenerate.dubbing.modal.e613c77c')}
                                            </div>
                                        ) : item.hasDialogue ? (
                                            <>
                                                <div className="brdm-card-field brdm-card-field--static">
                                                    <span className="brdm-field-label">
                                                        {translate(
                                                            'components.steps.batch.regenerate.dubbing.modal.a18faa38'
                                                        )}
                                                    </span>
                                                    <span className="brdm-field-value">{item.speakerRole}</span>
                                                </div>
                                                <div className="brdm-card-field brdm-card-field--static">
                                                    <span className="brdm-field-label">
                                                        {translate(
                                                            'components.steps.batch.regenerate.dubbing.modal.043dc2e1'
                                                        )}
                                                    </span>
                                                    <span className="brdm-field-value">
                                                        <span className="brdm-voice-placeholder" />
                                                        {item.voiceName}
                                                    </span>
                                                </div>
                                            </>
                                        ) : (
                                            <>
                                                <div className="brdm-card-field brdm-card-field--static">
                                                    <span className="brdm-field-label">
                                                        {translate(
                                                            'components.steps.batch.regenerate.dubbing.modal.ebed2613'
                                                        )}
                                                    </span>
                                                </div>
                                                <p className="brdm-no-dialogue-tip">
                                                    {translate(
                                                        'components.steps.batch.regenerate.dubbing.modal.cebea2b8'
                                                    )}
                                                </p>
                                            </>
                                        )}
                                    </div>
                                )

                                if (!item.canSelect) {
                                    return (
                                        <Tooltip key={item.panel.id} title={item.disabledTooltip}>
                                            <article className="brdm-card brdm-card--disabled">
                                                {media}
                                                {meta}
                                            </article>
                                        </Tooltip>
                                    )
                                }

                                return (
                                    <article
                                        key={item.panel.id}
                                        className={`brdm-card${
                                            selectedIds.has(item.panel.id) ? ' brdm-card--selected' : ''
                                        }`}
                                        onClick={() => onCardClick(item)}
                                    >
                                        {media}
                                        {meta}
                                    </article>
                                )
                            })}
                        </div>
                    )}
                </div>

                <footer className="brdm-footer">
                    <BillingQuoteHint
                        quote={batchQuote.quote}
                        loading={batchQuote.loading}
                        error={batchQuote.error}
                        active={Boolean(quoteRequest)}
                        className="billing-quote-hint--submit"
                    />
                    <Button
                        type="primary"
                        className="brdm-submit-btn"
                        disabled={selectedIds.size === 0 || listLoading}
                        onClick={handleBatchGenerate}
                    >
                        {translate('components.steps.batch.regenerate.dubbing.modal.30a90c76')}
                    </Button>
                </footer>
            </div>
        </Modal>
    )
}

export default BatchRegenerateDubbingModal
