'use client'

import {type Locale, useLocale, useTranslation} from '@/locales'
import {Fragment, useEffect, useMemo, useRef, useState} from 'react'
import {Button, message, Modal, Tooltip} from 'antd'
import {CloseOutlined} from '@ant-design/icons'
import {assetUrl} from '@/utils/asset-url'
import dialogSelectNorRaw from '@/assets/img/icon/dialog-select-nor.svg'
import dialogSelectSelRaw from '@/assets/img/icon/dialog-select-sel.svg'
import {emptyImageIconUrl as emptyImageIconRaw} from '@/utils/empty-image-icon'
import {ShimmerImage} from '@/components/share/media/shimmer-image'
import {BillingQuoteHint} from '@/components/share/billing/billing-quote-hint'
import {useBillingQuote} from '@/hooks/use-billing-quote'
import {useCreationStore} from '@/stores/canvas/creation'
import {
    CHARACTER_CARD_IMAGE_AGENT_BIZ_CATEGORY,
    FORM_GENERATE_AGENT_BIZ_CATEGORY,
    FORM_IMAGE_AGENT_BIZ_CATEGORY
} from '@/utils/extract-agent-biz'
import {getProjectGenConfigBySceneCode} from '@/utils/project-gen-config'
import './batch-generate-asset-modal-styles'

const dialogSelectNorIcon = assetUrl(dialogSelectNorRaw)
const dialogSelectSelIcon = assetUrl(dialogSelectSelRaw)
const emptyImageIconUrl = assetUrl(emptyImageIconRaw)

export type BatchAssetType = 'scene' | 'character' | 'prop'
export type BatchAssetMode = 'image' | 'setting-card' | 'form' | 'delete'

export interface BatchAssetItem {
    id?: string | number
    name?: string
    hasSetting?: boolean
    settingCardReady?: boolean
    selectable?: boolean
    disabledTooltip?: string
    billingIds?: number[]
    images?: Array<{
        url?: string
        thumbnail?: string
        importDate?: string
        updatedAt?: string
        createdAt?: string
    }>
}

export interface BatchGenerateAssetConfirmPayload {
    type: BatchAssetType
    mode: BatchAssetMode
    agent: string
    model: string
    resolution: string
    selectedItemIds: Array<string | number>
}

interface Props {
    open: boolean
    type: BatchAssetType
    mode?: BatchAssetMode
    items?: BatchAssetItem[]
    defaultModelCode?: string
    onRefreshItems?: () => Promise<void>
    onOpenChange: (value: boolean) => void
    onConfirm?: (payload: BatchGenerateAssetConfirmPayload) => void | Promise<void>
}

function formatDate(str: string, locale: Locale) {
    if (!str) return '--'
    const d = new Date(str)
    if (Number.isNaN(d.getTime())) return '--'
    return d.toLocaleDateString(locale)
}

export function BatchGenerateAssetModal({
    open,
    type,
    mode = 'image',
    items = [],
    defaultModelCode = '',
    onRefreshItems,
    onOpenChange,
    onConfirm
}: Props) {
    const translate = useTranslation()
    const locale = useLocale()
    const isSettingCardMode = mode === 'setting-card'
    const needsGenerationConfig = mode === 'image' || mode === 'setting-card'

    const [selectedIds, setSelectedIds] = useState<Array<string | number>>([])
    const selectedIdsRef = useRef<Array<string | number>>([])
    const updateSelectedIds = (next: Array<string | number>) => {
        selectedIdsRef.current = next
        setSelectedIds(next)
    }
    const [listLoading, setListLoadingState] = useState(false)
    const listLoadingRef = useRef(false)
    const setListLoading = (v: boolean) => {
        listLoadingRef.current = v
        setListLoadingState(v)
    }
    const [confirmLoading, setConfirmLoadingState] = useState(false)
    const confirmLoadingRef = useRef(false)
    const setConfirmLoading = (v: boolean) => {
        confirmLoadingRef.current = v
        setConfirmLoadingState(v)
    }
    const modalOpenInitGenRef = useRef(0)
    const [listSynced, setListSyncedState] = useState(false)
    const [billingDefaults, setBillingDefaults] = useState({
        agent: '',
        model: '',
        resolution: '',
        aspectRatio: ''
    })
    const listSyncedRef = useRef(false)
    const setListSynced = (v: boolean) => {
        listSyncedRef.current = v
        setListSyncedState(v)
    }

    const propsRef = useRef({open, type, mode, defaultModelCode, onRefreshItems})
    propsRef.current = {open, type, mode, defaultModelCode, onRefreshItems}

    function resolveBizCategoryCode(): string {
        if (propsRef.current.mode === 'setting-card') return CHARACTER_CARD_IMAGE_AGENT_BIZ_CATEGORY
        if (propsRef.current.mode === 'form') {
            return FORM_GENERATE_AGENT_BIZ_CATEGORY[propsRef.current.type]
        }
        return FORM_IMAGE_AGENT_BIZ_CATEGORY[propsRef.current.type]
    }

    useEffect(() => {
        let cancelled = false
        setBillingDefaults({agent: '', model: '', resolution: '', aspectRatio: ''})
        if (!open || mode === 'delete') return
        const projectId = Number(useCreationStore.getState().currentProjectId)
        if (!Number.isFinite(projectId) || projectId <= 0) return
        const sceneCode = resolveBizCategoryCode()
        void getProjectGenConfigBySceneCode(projectId, sceneCode)
            .then((cfg) => {
                if (cancelled) return
                setBillingDefaults({
                    agent: String(cfg?.agentCode || '').trim(),
                    model: String(cfg?.modelCode || '').trim() || String(defaultModelCode || '').trim(),
                    resolution: String(cfg?.resolution || '').trim(),
                    aspectRatio: String(cfg?.aspectRatio || '').trim()
                })
            })
            .catch(() => undefined)
        return () => {
            cancelled = true
        }
    }, [defaultModelCode, mode, open, type])

    async function loadModalListData() {
        const refresh = propsRef.current.onRefreshItems
        if (!refresh) {
            setListSynced(true)
            return
        }
        setListLoading(true)
        setListSynced(false)
        try {
            await refresh()
            setListSynced(true)
        } catch (e: unknown) {
            const err = e as {msg?: string; message?: string}
            message.warning(
                err?.msg || err?.message || translate('components.steps.batch.generate.asset.modal.fbd28b62')
            )
            setListSynced(true)
        } finally {
            setListLoading(false)
        }
    }

    async function handleModalContentInit() {
        if (!propsRef.current.open) return
        const gen = ++modalOpenInitGenRef.current
        updateSelectedIds([])
        await loadModalListData()
        if (gen !== modalOpenInitGenRef.current) return
    }

    function resetModalTransientState() {
        modalOpenInitGenRef.current++
        setListSynced(false)
        setListLoading(false)
        setConfirmLoading(false)
        updateSelectedIds([])
    }

    const prevOpenRef = useRef(false)
    useEffect(() => {
        if (prevOpenRef.current === open) return
        prevOpenRef.current = open
        if (!open) {
            resetModalTransientState()
            return
        }
        void handleModalContentInit()
    }, [open])

    const prevTypeModeRef = useRef<readonly [BatchAssetType, BatchAssetMode]>([type, mode])
    useEffect(() => {
        const [pt, pm] = prevTypeModeRef.current
        if (pt === type && pm === mode) return
        prevTypeModeRef.current = [type, mode] as const
        if (!propsRef.current.open) return
        void handleModalContentInit()
    }, [type, mode])

    async function resolveSubmitDefaultsFromGenConfig(): Promise<{
        agent: string
        model: string
        resolution: string
    } | null> {
        const projectId = Number(useCreationStore.getState().currentProjectId)
        const sceneCode = resolveBizCategoryCode()
        let agent = ''
        let model = ''
        let resolution = ''
        if (Number.isFinite(projectId) && projectId > 0) {
            try {
                const cfg = await getProjectGenConfigBySceneCode(projectId, sceneCode)
                agent = String(cfg?.agentCode || '').trim()
                model = String(cfg?.modelCode || '').trim() || String(propsRef.current.defaultModelCode || '').trim()
                resolution = String(cfg?.resolution || '').trim()
            } catch {}
        }
        if (!model) model = String(propsRef.current.defaultModelCode || '').trim()
        if (!agent) {
            message.warning(
                propsRef.current.mode === 'setting-card'
                    ? translate('components.steps.batch.generate.asset.modal.cf1cabec')
                    : translate('components.steps.batch.generate.asset.modal.6dcba9dd')
            )
            return null
        }
        return {agent, model, resolution}
    }

    const modalTitle = (() => {
        const typeLabel =
            type === 'scene'
                ? translate('components.steps.batch.generate.asset.modal.9b3f6f21')
                : type === 'character'
                  ? translate('components.steps.batch.generate.asset.modal.f07d3c17')
                  : translate('components.steps.batch.generate.asset.modal.fc405cb4')
        if (mode === 'form')
            return translate('components.steps.batch.generate.asset.modal.a1d38a33', {p0: typeLabel ?? ''})
        if (mode === 'delete')
            return translate('components.steps.batch.generate.asset.modal.9b5c8c1a', {p0: typeLabel ?? ''})
        if (isSettingCardMode) return translate('components.steps.batch.generate.asset.modal.b5183214')
        if (type === 'scene') return translate('components.steps.batch.generate.asset.modal.dacfe538')
        if (type === 'character') return translate('components.steps.batch.generate.asset.modal.0ecb561d')
        return translate('components.steps.batch.generate.asset.modal.cc87bc08')
    })()

    const modalSubtitle = (() => {
        const typeLabel =
            type === 'scene'
                ? translate('components.steps.batch.generate.asset.modal.9b3f6f21')
                : type === 'character'
                  ? translate('components.steps.batch.generate.asset.modal.f07d3c17')
                  : translate('components.steps.batch.generate.asset.modal.fc405cb4')
        if (mode === 'form')
            return translate('components.steps.batch.generate.asset.modal.09934145', {p0: typeLabel ?? ''})
        if (mode === 'delete')
            return translate('components.steps.batch.generate.asset.modal.8d42e9e3', {p0: typeLabel ?? ''})
        if (isSettingCardMode) {
            return translate('components.steps.batch.generate.asset.modal.f300822f')
        }
        if (type === 'scene') return translate('components.steps.batch.generate.asset.modal.efbf435e')
        if (type === 'character') return translate('components.steps.batch.generate.asset.modal.53e4e48e')
        return translate('components.steps.batch.generate.asset.modal.ef490217')
    })()

    const defaultName = (() => {
        if (type === 'scene') return translate('components.steps.batch.generate.asset.modal.f0eea59f')
        if (type === 'character') return translate('components.steps.batch.generate.asset.modal.df64d6f7')
        return translate('components.steps.batch.generate.asset.modal.21525456')
    })()

    const normalizedItems = useMemo(
        () =>
            (items || []).map((it, idx) => {
                const first = (it.images || [])[0] || {}
                const cover = first.url || first.thumbnail || ''
                const dateRaw = first.importDate || first.updatedAt || first.createdAt || ''
                const hasSetting = Boolean(it.hasSetting)
                const settingCardReady = Boolean(it.settingCardReady)
                const selectable =
                    typeof it.selectable === 'boolean'
                        ? it.selectable
                        : isSettingCardMode
                          ? settingCardReady
                          : Boolean(cover) || hasSetting
                const disabledTooltip =
                    it.disabledTooltip ||
                    (isSettingCardMode && !selectable
                        ? translate('components.steps.batch.generate.asset.modal.f3e651d5')
                        : '')
                return {
                    id: it.id ?? `${type}-${idx}`,
                    name: it.name || '',
                    cover,
                    date: formatDate(dateRaw, locale),
                    selectable,
                    disabledTooltip,
                    billingIds: (it.billingIds || []).filter((id) => Number.isFinite(id) && id > 0)
                }
            }),
        [isSettingCardMode, items, locale, type, translate]
    )

    const displayItems = listSynced ? normalizedItems : []

    const withImageCount = displayItems.filter((i) => !!i.cover).length

    const selectableCount = displayItems.filter((i) => i.selectable).length

    const isAllSelectableChecked = (() => {
        const selectable = displayItems.filter((i) => i.selectable)
        if (selectable.length === 0) return false
        return selectable.every((i) => selectedIds.includes(i.id))
    })()

    const quoteRequest = useMemo(() => {
        if (!open || mode === 'delete' || !billingDefaults.agent) return null
        const selected = new Set(selectedIds)
        const billingIds = [
            ...new Set(normalizedItems.filter((item) => selected.has(item.id)).flatMap((item) => item.billingIds))
        ]
        if (!billingIds.length) return null
        if (mode === 'form') {
            return {
                quoteType: 'FORM_GENERATE',
                payload: {
                    assetIds: billingIds,
                    agentCode: billingDefaults.agent,
                    ...(billingDefaults.model ? {modelCode: billingDefaults.model} : {})
                }
            }
        }
        if (mode === 'setting-card') {
            return {
                quoteType: 'FORM_CARD_IMAGE',
                payload: {
                    imageIds: billingIds,
                    agentCode: billingDefaults.agent,
                    ...(billingDefaults.model ? {modelCode: billingDefaults.model} : {}),
                    ...(billingDefaults.resolution ? {resolution: billingDefaults.resolution} : {}),
                    ...(billingDefaults.aspectRatio ? {aspectRatio: billingDefaults.aspectRatio} : {})
                }
            }
        }
        return {
            quoteType: 'FORM_IMAGE',
            payload: {
                formIds: billingIds,
                agentCode: billingDefaults.agent,
                ...(billingDefaults.model ? {modelCode: billingDefaults.model} : {}),
                ...(billingDefaults.resolution ? {resolution: billingDefaults.resolution} : {}),
                ...(billingDefaults.aspectRatio ? {aspectRatio: billingDefaults.aspectRatio} : {})
            }
        }
    }, [billingDefaults, mode, normalizedItems, open, selectedIds])
    const generationQuote = useBillingQuote(quoteRequest)

    function toggleSelectAll() {
        if (listLoadingRef.current) return
        const selectableIds = displayItems.filter((i) => i.selectable).map((i) => i.id)
        if (selectableIds.every((id) => selectedIdsRef.current.includes(id))) {
            updateSelectedIds(selectedIdsRef.current.filter((id) => !selectableIds.includes(id)))
            return
        }
        const next = new Set([...selectedIdsRef.current, ...selectableIds])
        updateSelectedIds([...next])
    }

    function handleCancel() {
        if (confirmLoadingRef.current) return
        onOpenChange(false)
    }

    async function handleConfirm() {
        if (listLoadingRef.current || confirmLoadingRef.current) return
        if (selectedIdsRef.current.length === 0) return
        setConfirmLoading(true)
        try {
            const defaults = needsGenerationConfig
                ? await resolveSubmitDefaultsFromGenConfig()
                : {agent: '', model: '', resolution: ''}
            if (!defaults) return
            await onConfirm?.({
                type: propsRef.current.type,
                mode: propsRef.current.mode ?? 'image',
                agent: defaults.agent,
                model: defaults.model,
                resolution: defaults.resolution,
                selectedItemIds: [...selectedIdsRef.current]
            })
            onOpenChange(false)
        } finally {
            setConfirmLoading(false)
        }
    }

    function isSelected(id: string | number) {
        return selectedIds.includes(id)
    }

    function toggleSelect(id: string | number, selectable: boolean) {
        if (!selectable) return
        if (selectedIdsRef.current.includes(id)) {
            updateSelectedIds(selectedIdsRef.current.filter((x) => x !== id))
            return
        }
        updateSelectedIds([...selectedIdsRef.current, id])
    }

    const renderCard = (item: (typeof normalizedItems)[number]) => (
        <article
            className={[
                'bgam-card',
                isSelected(item.id) ? 'bgam-card--selected' : '',
                !item.selectable ? 'bgam-card--disabled' : ''
            ]
                .filter(Boolean)
                .join(' ')}
            onClick={() => toggleSelect(item.id, item.selectable)}
        >
            <div className="bgam-card-media">
                {item.cover ? (
                    <ShimmerImage
                        src={item.cover}
                        alt={item.name}
                        imgClass="bgam-card-img"
                        objectFit="cover"
                        revealDirection="fade"
                    />
                ) : (
                    <div className="bgam-card-empty">
                        <img
                            src={emptyImageIconUrl}
                            alt=""
                            className="empty-image-icon empty-image-icon--sm bgam-card-empty__icon"
                        />
                    </div>
                )}
                {item.selectable && (
                    <img
                        className="bgam-card-select"
                        src={isSelected(item.id) ? dialogSelectSelIcon : dialogSelectNorIcon}
                        alt=""
                    />
                )}
            </div>
            <div className="bgam-card-meta">
                <div className="bgam-card-name">{item.name || defaultName}</div>
            </div>
        </article>
    )

    return (
        <Modal
            open={open}
            width={1100}
            footer={null}
            title={null}
            closable={false}
            className="batch-generate-asset-modal"
            wrapClassName="create-flow-modal batch-generate-asset-wrap"
            forceRender
            onCancel={handleCancel}
        >
            <div className="bgam">
                <header className="bgam-header">
                    <div className="bgam-title-wrap">
                        <h2 className="bgam-title">{modalTitle}</h2>
                        <p className="bgam-subtitle">{modalSubtitle}</p>
                    </div>
                    <button
                        type="button"
                        className="bgam-close"
                        aria-label={translate('components.steps.batch.generate.asset.modal.5d549bfd')}
                        disabled={confirmLoading}
                        onClick={handleCancel}
                    >
                        <CloseOutlined />
                    </button>
                </header>

                <div className="bgam-toolbar">
                    <button type="button" className="bgam-select-all" disabled={listLoading} onClick={toggleSelectAll}>
                        <img
                            className="bgam-check-icon"
                            src={isAllSelectableChecked ? dialogSelectSelIcon : dialogSelectNorIcon}
                            alt=""
                        />
                        <span className="bgam-select-all-text">
                            {translate('components.steps.batch.generate.asset.modal.1862e662', {
                                p0: selectedIds.length ?? '',
                                p1: selectableCount ?? ''
                            })}
                        </span>
                    </button>
                    {listLoading ? (
                        <span className="bgam-pending bgam-pending--muted">
                            {translate('components.steps.batch.generate.asset.modal.2e54d203')}
                        </span>
                    ) : (
                        <span className="bgam-pending bgam-pending--muted">
                            {mode === 'form' || mode === 'delete'
                                ? translate('components.steps.batch.generate.asset.modal.d4608bfb', {
                                      p0: selectableCount ?? '',
                                      p1: displayItems.length ?? ''
                                  })
                                : translate('components.steps.batch.generate.asset.modal.0fe3594c', {
                                      p0: withImageCount ?? '',
                                      p1: displayItems.length ?? ''
                                  })}
                        </span>
                    )}
                </div>

                <div className="bgam-body">
                    {listLoading ? (
                        <div className="bgam-list-loading">
                            {translate('components.steps.batch.generate.asset.modal.b03b74bb')}
                        </div>
                    ) : (
                        <div className="bgam-grid">
                            {displayItems.map((item) =>
                                !item.selectable && item.disabledTooltip ? (
                                    <Tooltip key={item.id} title={item.disabledTooltip}>
                                        {renderCard(item)}
                                    </Tooltip>
                                ) : (
                                    <Fragment key={item.id}>{renderCard(item)}</Fragment>
                                )
                            )}
                        </div>
                    )}
                </div>

                <footer className="bgam-footer">
                    <div className="bgam-config" />
                    <div className="bgam-actions">
                        <BillingQuoteHint
                            quote={generationQuote.quote}
                            loading={generationQuote.loading}
                            error={generationQuote.error}
                            active={Boolean(quoteRequest)}
                            className="billing-quote-hint--submit"
                        />
                        <Button className="bgam-btn-cancel" disabled={confirmLoading} onClick={handleCancel}>
                            <div className="text-gradient">
                                {translate('components.steps.batch.generate.asset.modal.000894d0')}
                            </div>
                        </Button>
                        <Button
                            className={`bgam-btn-ok${mode === 'delete' ? ' bgam-btn-ok--danger' : ''}`}
                            type="primary"
                            danger={mode === 'delete'}
                            loading={confirmLoading}
                            disabled={selectedIds.length === 0 || listLoading || confirmLoading}
                            onClick={handleConfirm}
                        >
                            {mode === 'delete'
                                ? translate('components.steps.batch.generate.asset.modal.276b46df')
                                : translate('components.steps.batch.generate.asset.modal.30a90c76')}
                        </Button>
                    </div>
                </footer>
            </div>
        </Modal>
    )
}

export default BatchGenerateAssetModal
