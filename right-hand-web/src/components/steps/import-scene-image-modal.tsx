'use client'

import {useTranslation} from '@/locales'
import {useEffect, useRef, useState} from 'react'
import {Button, message, Modal} from 'antd'
import {CloseOutlined, FileTextOutlined, FolderOutlined, UploadOutlined} from '@ant-design/icons'
import ModalTitleWatermark from '@/components/modal-title-watermark'
import ImportScriptModal from './import-script-modal'
import {useCreationStore} from '@/stores/canvas/creation'
import {userAssetRpsFormList, userProjectList} from '@/utils/business-api'
import type {UserAssetApiType} from '@/types/business-api'
import {assetUrl} from '@/utils/asset-url'
import {useStackedModalZIndex} from '@/hooks/use-stacked-modal-z-index'
import {invokeImportModalCallback} from '@/utils/import-modal-callback'
import {runNestedAssetLibraryImport} from '@/utils/nested-asset-library-import'
import PreviewableImageThumb from '@/components/share/media/previewable-image-thumb'
import noDataRaw from '@/assets/img/icon/no_data.svg'
import emptyIconRaw from '@/assets/img/icon/empty_icon.svg'
import dialogSelectNorRaw from '@/assets/img/icon/dialog-select-nor.svg'
import dialogSelectSelRaw from '@/assets/img/icon/dialog-select-sel.svg'
import './import-scene-image-modal-styles'

const noDataIconUrl = assetUrl(noDataRaw)
const emptyIconUrl = assetUrl(emptyIconRaw)
const dialogSelectNorIcon = assetUrl(dialogSelectNorRaw)
const dialogSelectSelIcon = assetUrl(dialogSelectSelRaw)

export interface ImportSceneImageModalProps {
    open: boolean
    assetType?: UserAssetApiType
    title?: string
    onOpenChange: (open: boolean) => void
    onImport: (asset: File | string | Record<string, any>) => void | boolean | Promise<void | boolean>
}

const titleKeys: Record<string, string> = {
    scene: 'components.steps.import.scene.image.modal.f0b8b843',
    character: 'components.steps.import.scene.image.modal.32869c19',
    prop: 'components.steps.import.scene.image.modal.f88568e2'
}

const countLabelKeys: Record<string, string> = {
    scene: 'components.steps.import.scene.image.modal.d6ef4a5b',
    character: 'components.steps.import.scene.image.modal.2b175217',
    prop: 'components.steps.import.scene.image.modal.b363ff15'
}

const assetNameKeys: Record<string, string> = {
    scene: 'components.steps.import-scene-image-modal.asset-name.scene',
    character: 'components.steps.import-scene-image-modal.asset-name.character',
    prop: 'components.steps.import-scene-image-modal.asset-name.prop'
}

function pickThumb(form: any): string {
    const imgs = Array.isArray(form?.images) ? form.images : []
    const inUse = imgs.find((x: any) => Number(x?.isUse) === 1)
    const latest = imgs[0]
    return inUse?.imageUrl || latest?.imageUrl || form?.imageUrl || ''
}

export function ImportSceneImageModal({
    open,
    assetType = 'scene',
    title: titleProp,
    onOpenChange,
    onImport
}: ImportSceneImageModalProps) {
    const translate = useTranslation()
    const title = titleProp ?? translate('components.steps.import.scene.image.modal.f0b8b843')
    const [activeSubTab, setActiveSubTab] = useState<'current' | 'history'>('current')
    const [selectedAsset, setSelectedAsset] = useState<any>(null)
    const [selectedSceneId, setSelectedSceneId] = useState<string | null>(null)
    const [showAssetLibraryModal, setShowAssetLibraryModal] = useState(false)
    const [scenesList, setScenesList] = useState<any[]>([])
    const [loading, setLoading] = useState(false)
    const modalZIndex = useStackedModalZIndex(open)
    const assetLibraryZIndex = modalZIndex + 100

    const resolvedTitle = titleKeys[assetType]
        ? translate(titleKeys[assetType])
        : translate('components.steps.import.scene.image.modal.70b510c7')
    const countLabel = countLabelKeys[assetType]
        ? translate(countLabelKeys[assetType])
        : translate('components.steps.import.scene.image.modal.59421350')
    const assetNamePrefix = assetNameKeys[assetType] ? translate(assetNameKeys[assetType]) : resolvedTitle

    async function loadCurrentAssets(): Promise<any[]> {
        const creationStore = useCreationStore.getState()
        const projectId = creationStore.currentProjectId
        if (!projectId) {
            return []
        }
        const payload: Record<string, any> = {
            projectId,
            assetType
        }
        if (creationStore.currentEpisodeId != null && creationStore.currentEpisodeId >= 0) {
            payload.episodeId = creationStore.currentEpisodeId
        }
        const rows = await userAssetRpsFormList(payload as any)
        return rows
            .map((row: any, index: number) => {
                const thumbnail = pickThumb(row)
                return {
                    id: `current-${row.id}-${index}`,
                    name: row.name || `${assetNamePrefix}${index + 1}`,
                    thumbnail,
                    url: thumbnail,
                    rpsFormId: row.id,
                    rpsImageId: row.currentImageId,
                    type: assetType
                }
            })
            .filter((x: any) => !!x.thumbnail)
    }

    async function loadHistoryAssets(): Promise<any[]> {
        const {rows: projects} = await userProjectList({pageNum: 1, pageSize: 50})
        const currentProjectId = Number(useCreationStore.getState().currentProjectId || 0)
        const historyProjects = (projects || []).filter((p) => Number(p.id) !== currentProjectId)
        if (!historyProjects.length) {
            return []
        }
        const formBatches = await Promise.all(
            historyProjects.map(async (p) => {
                try {
                    const forms = await userAssetRpsFormList({
                        projectId: Number(p.id),
                        assetType
                    } as any)
                    return forms.map((f: any, index: number) => {
                        const thumbnail = pickThumb(f)
                        return {
                            id: `history-${p.id}-${f.id}-${index}`,
                            name: f.name || `${assetNamePrefix}${index + 1}`,
                            thumbnail,
                            url: thumbnail,
                            projectName:
                                p.projectName ||
                                translate('components.steps.import.scene.image.modal.6debc964', {p0: p.id ?? ''}),
                            rpsFormId: f.id,
                            rpsImageId: f.currentImageId,
                            type: assetType
                        }
                    })
                } catch {
                    return []
                }
            })
        )
        return formBatches.flat().filter((x: any) => !!x.thumbnail)
    }

    async function loadScenesByTab(tab: 'current' | 'history') {
        setLoading(true)
        try {
            const list = tab === 'current' ? await loadCurrentAssets() : await loadHistoryAssets()
            setScenesList(list)
        } catch (e: any) {
            setScenesList([])
            message.error(
                e?.msg ||
                    e?.message ||
                    translate('components.steps.import.scene.image.modal.12d1767a', {p0: resolvedTitle ?? ''})
            )
        } finally {
            setLoading(false)
        }
    }

    const selectScene = (scene: any) => {
        setSelectedSceneId(scene.id)
        setSelectedAsset({...scene, type: assetType})
        message.success(translate('components.steps.import.scene.image.modal.250658ce', {p0: resolvedTitle ?? ''}))
    }

    async function importAsset(asset: File | string | Record<string, any>): Promise<boolean> {
        const result = await invokeImportModalCallback(onImport, asset)
        if (result.error) {
            const cause = result.error as {msg?: string; message?: string}
            message.error(
                cause?.msg || cause?.message || translate('components.steps.import.scene.image.modal.e58866ca')
            )
        }
        return result.accepted
    }

    const handleSelectLocalFile = () => {
        const input = document.createElement('input')
        input.type = 'file'
        input.accept = 'image/*'
        input.onchange = async (e: Event) => {
            const t = e.target as HTMLInputElement
            const file = t.files?.[0]
            if (file) {
                if (!(await importAsset(file))) return
                onOpenChange(false)
                setSelectedAsset(null)
                setSelectedSceneId(null)
                setShowAssetLibraryModal(false)
                message.success(translate('components.steps.import.scene.image.modal.ff69099d'))
            }
        }
        input.click()
    }

    const handleOpenAssetLibrary = () => {
        setShowAssetLibraryModal(true)
    }

    const handleDirectImport = async (asset: any) => {
        const imageUrl = String(asset?.url || asset?.thumbnail || '').trim()
        if (!imageUrl) {
            message.warning(translate('components.steps.import.scene.image.modal.d0c1ad51'))
            return false
        }
        const accepted = await runNestedAssetLibraryImport({
            closeAssetLibrary: () => setShowAssetLibraryModal(false),
            importAsset: (payload) => importAsset(payload),
            closeOwner: () => {
                onOpenChange(false)
                setSelectedAsset(null)
                setSelectedSceneId(null)
            },
            payload: {...asset, url: imageUrl, thumbnail: imageUrl}
        })
        return accepted
    }

    const handleConfirm = async () => {
        if (!selectedAsset) {
            message.warning(translate('components.steps.import.scene.image.modal.48d58562'))
            return
        }

        let payload: File | string | Record<string, any> | null = null
        if (selectedAsset.type === 'local') {
            payload = selectedAsset.file
        } else if (selectedAsset.type === 'library') {
            payload = selectedAsset.url
                ? {
                      url: selectedAsset.url,
                      name: selectedAsset.name || translate('components.steps.import.scene.image.modal.49db26e2')
                  }
                : {...selectedAsset}
        } else if (
            selectedAsset.type === 'scene' ||
            selectedAsset.type === 'character' ||
            selectedAsset.type === 'prop'
        ) {
            payload = selectedAsset
        }

        if (!payload || !(await importAsset(payload))) return

        setShowAssetLibraryModal(false)
        onOpenChange(false)
        setSelectedAsset(null)
        setSelectedSceneId(null)
        message.success(translate('components.steps.import.scene.image.modal.ff69099d'))
    }

    const handleCancel = () => {
        setShowAssetLibraryModal(false)
        onOpenChange(false)
        setSelectedAsset(null)
        setSelectedSceneId(null)
    }

    useEffect(() => {
        if (!open) {
            setShowAssetLibraryModal(false)
            return
        }
        setSelectedAsset(null)
        setSelectedSceneId(null)
        void loadScenesByTab(activeSubTab)
    }, [open])

    const tabMountedRef = useRef(false)
    useEffect(() => {
        if (!tabMountedRef.current) {
            tabMountedRef.current = true
            return
        }
        if (!open) return
        setSelectedAsset(null)
        setSelectedSceneId(null)
        void loadScenesByTab(activeSubTab)
    }, [activeSubTab])

    return (
        <>
            <Modal
                open={open}
                width={1100}
                footer={null}
                title={null}
                closable={false}
                centered
                zIndex={modalZIndex}
                className="import-scene-image-modal"
                wrapClassName="create-flow-modal import-scene-image-modal-wrap"
                onCancel={handleCancel}
            >
                <div className="import-scene-shell">
                    <header className="import-scene-header">
                        <ModalTitleWatermark title={title} watermark="IMPORT" />
                        <button
                            type="button"
                            className="import-scene-close"
                            aria-label={translate('components.steps.import.scene.image.modal.5d549bfd')}
                            onClick={handleCancel}
                        >
                            <CloseOutlined />
                        </button>
                    </header>

                    <div className="import-body">
                        <div className="import-tab-bar">
                            <div></div>
                            <div className="import-tab-bar__inner">
                                <button
                                    type="button"
                                    className={`import-tab${activeSubTab === 'current' ? ' import-tab--active' : ''}`}
                                    onClick={() => setActiveSubTab('current')}
                                >
                                    {translate('components.steps.import.scene.image.modal.581fc4ad')}
                                </button>
                                <button
                                    type="button"
                                    className={`import-tab${activeSubTab === 'history' ? ' import-tab--active' : ''}`}
                                    onClick={() => setActiveSubTab('history')}
                                >
                                    {translate('components.steps.import.scene.image.modal.d5e05a9f')}
                                </button>
                            </div>
                            <span className="import-tab-bar__count">
                                {translate('components.steps.import.scene.image.modal.62549225', {
                                    p0: countLabel ?? '',
                                    p1: scenesList.length ?? ''
                                })}
                            </span>
                        </div>

                        <div className="import-content">
                            {loading ? (
                                <div className="import-empty">
                                    <img src={noDataIconUrl} alt="" />
                                    <p className="import-empty__text">
                                        {translate('components.steps.import.scene.image.modal.49976794')}
                                    </p>
                                </div>
                            ) : scenesList.length > 0 ? (
                                <div
                                    className="import-scenes-row"
                                    role="listbox"
                                    aria-label={translate('components.steps.import.scene.image.modal.eadc2f0e')}
                                >
                                    {scenesList.map((scene) => {
                                        const selected = selectedSceneId === scene.id
                                        return (
                                            <article
                                                key={scene.id}
                                                className={`import-scene-card${selected ? ' import-scene-card--selected' : ''}`}
                                                role="option"
                                                aria-selected={selected}
                                                tabIndex={0}
                                                onClick={() => selectScene(scene)}
                                                onKeyDown={(event) => {
                                                    if (event.key !== 'Enter' && event.key !== ' ') return
                                                    event.preventDefault()
                                                    selectScene(scene)
                                                }}
                                            >
                                                <div className="import-scene-card__thumb">
                                                    {scene.thumbnail ? (
                                                        <PreviewableImageThumb
                                                            src={scene.thumbnail}
                                                            alt={scene.name}
                                                            title={scene.name}
                                                            objectFit="contain"
                                                        />
                                                    ) : (
                                                        <div className="import-scene-card__placeholder">
                                                            <FileTextOutlined />
                                                        </div>
                                                    )}
                                                </div>
                                                <div className="import-scene-card__label">
                                                    <span className="import-scene-card__name">{scene.name}</span>
                                                </div>
                                                <button
                                                    type="button"
                                                    className="import-scene-card__select"
                                                    aria-label={
                                                        selected
                                                            ? translate(
                                                                  'components.steps.import.scene.image.modal.055cae7f',
                                                                  {p0: scene.name ?? ''}
                                                              )
                                                            : translate(
                                                                  'components.steps.import.scene.image.modal.5dec48f9',
                                                                  {p0: scene.name ?? ''}
                                                              )
                                                    }
                                                    aria-pressed={selected}
                                                    onClick={(event) => {
                                                        event.stopPropagation()
                                                        selectScene(scene)
                                                    }}
                                                >
                                                    <img
                                                        src={selected ? dialogSelectSelIcon : dialogSelectNorIcon}
                                                        alt=""
                                                        aria-hidden="true"
                                                    />
                                                </button>
                                            </article>
                                        )
                                    })}
                                </div>
                            ) : (
                                <div className="import-empty">
                                    <img src={emptyIconUrl} alt="" />
                                    <p className="import-empty__text">
                                        {translate('components.steps.import.scene.image.modal.b0ea50bb')}
                                    </p>
                                </div>
                            )}
                        </div>
                    </div>

                    <div className="import-footer">
                        <div className="import-footer__left">
                            <Button
                                className="import-btn-dashed"
                                icon={<UploadOutlined />}
                                onClick={handleSelectLocalFile}
                            >
                                {translate('components.steps.import.scene.image.modal.14afd08c')}
                            </Button>
                            <Button
                                className="import-btn-dashed"
                                icon={<FolderOutlined />}
                                onClick={handleOpenAssetLibrary}
                            >
                                {translate('components.steps.import.scene.image.modal.6fe326de')}
                            </Button>
                        </div>
                        <div className="import-footer__right">
                            <Button className="import-btn-cancel" size="large" onClick={handleCancel}>
                                <div className="text-gradient">
                                    {translate('components.steps.import.scene.image.modal.000894d0')}
                                </div>
                            </Button>
                            <Button
                                type="primary"
                                size="large"
                                className="import-btn-ok"
                                disabled={!selectedAsset}
                                onClick={() => void handleConfirm()}
                            >
                                {translate('components.steps.import.scene.image.modal.276b46df')}
                            </Button>
                        </div>
                    </div>
                </div>
            </Modal>
            <ImportScriptModal
                open={showAssetLibraryModal}
                onOpenChange={setShowAssetLibraryModal}
                title={translate('components.steps.import.scene.image.modal.e2ab9353')}
                acceptAssetType="image"
                zIndex={assetLibraryZIndex}
                onImport={handleDirectImport}
            />
        </>
    )
}

export default ImportSceneImageModal
