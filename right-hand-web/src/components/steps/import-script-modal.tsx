'use client'

import {useLocale, useTranslation} from '@/locales'
import {useEffect, useRef, useState} from 'react'
import {Button, message, Modal} from 'antd'
import {CloseOutlined, RightOutlined, UploadOutlined} from '@ant-design/icons'
import AssetList from './import-asset-list'
import ModalTitleWatermark from '@/components/modal-title-watermark'
import {useCreationStore} from '@/stores/canvas/creation'
import {userAssetCenterCategoryTree, userAssetCenterDetail, userProjectList} from '@/utils/business-api'
import type {AssetCenterCategoryTreeVO} from '@/types/business-api'
import {
    clearOfficialMaterialAllCache,
    clearPersonalCenterAllCache,
    episodeDisplayLabel,
    findAssetCenterEpisode,
    findAssetCenterProject,
    getEpisodeCategories,
    resolveImportModalCategoryCode
} from '@/utils/import-asset-modal-query'
import {scriptApiTextToEditorHtml} from '@/utils/html-plain'
import {useStackedModalZIndex} from '@/hooks/use-stacked-modal-z-index'
import {type ImportModalCallback, invokeImportModalCallback} from '@/utils/import-modal-callback'
import {
    ImportScriptSidebarTree,
    type ImportScriptTab,
    MATERIAL_CATEGORIES,
    type MaterialCategory
} from './import-script/import-script-sidebar-tree'
import {openImportScriptFilePicker} from './import-script/import-script-file-select'
import {
    type ImportScriptModalProps,
    isAcceptedImportAsset,
    isImageAsset,
    isScriptAsset,
    isVideoAsset,
    resolveImportModalProjectState
} from './import-script/import-script-modal-state'
import './import-script/import-script-modal-styles'

export type {ImportScriptModalProps} from './import-script/import-script-modal-state'

export function ImportScriptModal({
    open,
    title,
    zIndex,
    multiple = false,
    acceptAssetType = 'all',
    initialTab = null,
    initialMaterialCategory = null,
    beforeScriptImport,
    currentScriptMaxChars,
    currentProjectAssets,
    onLocalFileSelect,
    onOpenChange,
    onImport,
    onImportMultiple
}: ImportScriptModalProps) {
    const translate = useTranslation()
    const locale = useLocale()
    const materialCategories = MATERIAL_CATEGORIES.map((category) => ({
        ...category,
        label: translate(category.label)
    }))
    const modalZIndex = useStackedModalZIndex(open, zIndex)
    const modalTitle =
        title ||
        (acceptAssetType === 'mixed'
            ? translate('components.steps.import.script.modal.97daf3e0')
            : acceptAssetType === 'image'
              ? translate('components.steps.import.script.modal.e2ab9353')
              : acceptAssetType === 'video'
                ? translate('components.steps.import.script.modal.9abd1c5e')
                : acceptAssetType === 'media'
                  ? translate('components.steps.import.script.modal.f07246d1')
                  : translate('components.steps.import.script.modal.b882ca5c'))
    const sidebarTitle =
        acceptAssetType === 'mixed'
            ? translate('components.steps.import.script.modal.97daf3e0')
            : acceptAssetType === 'image'
              ? translate('components.steps.import.script.modal.e2ab9353')
              : acceptAssetType === 'video'
                ? translate('components.steps.import.script.modal.9abd1c5e')
                : acceptAssetType === 'media'
                  ? translate('components.steps.import.script.modal.97daf3e0')
                  : translate('components.steps.import.script.modal.9763634a')
    const storeCurrentEpisodeId = useCreationStore((s) => s.currentEpisodeId)
    const storeCurrentProjectId = useCreationStore((s) => s.currentProjectId)
    const storeWorkTitle = useCreationStore((s) => s.workTitle)

    const importModalEpisodeId = storeCurrentEpisodeId != null && storeCurrentEpisodeId >= 0 ? storeCurrentEpisodeId : 0

    const [selectedNode, setSelectedNode] = useState<string | null>(null)
    const [selectedCategory, setSelectedCategory] = useState<any>(null)
    const [activeTab, setActiveTab] = useState<ImportScriptTab>('current')
    const [expandedNodes, setExpandedNodes] = useState<Record<string, boolean>>({
        'material-library': true
    })
    const [selectedAsset, setSelectedAsset] = useState<any>(null)
    const [selectedAssets, setSelectedAssets] = useState<any[]>([])
    const selectedAssetIds = selectedAssets.map((a) => a.id).filter(Boolean) as string[]

    const [currentPath, setCurrentPath] = useState<string[]>([])
    const [projects, setProjects] = useState<Array<{id: string; name: string}>>([])
    const [assetCenterTree, setAssetCenterTree] = useState<AssetCenterCategoryTreeVO[]>([])
    const [assetCenterTreeLoading, setAssetCenterTreeLoading] = useState(false)
    const assetCenterTreeLoadingRef = useRef(false)

    const [currentProjectId, setCurrentProjectId] = useState('')
    const selectedNodeRef = useRef<string | null>(null)
    selectedNodeRef.current = selectedNode

    const importListEpisodeId =
        activeTab === 'history' && selectedCategory?.episodeId != null
            ? Number(selectedCategory.episodeId)
            : importModalEpisodeId

    const originalProjectState = resolveImportModalProjectState({
        projects,
        selectedProjectId: currentProjectId,
        storeProjectId: storeCurrentProjectId,
        storeWorkTitle,
        episodeId: importModalEpisodeId,
        assetCenterTree,
        treeLoading: assetCenterTreeLoading
    })

    const scopedCurrent = activeTab === 'current' ? currentProjectAssets : undefined
    const currentProject = scopedCurrent
        ? {
              id: scopedCurrent.projectId,
              name: scopedCurrent.projectName
          }
        : originalProjectState.currentProject
    const displayProjectId = scopedCurrent?.projectId || originalProjectState.displayProjectId
    const currentEpisodeCategories = scopedCurrent
        ? [...new Map(scopedCurrent.assets.map((asset) => [asset.categoryCode, asset.categoryName])).entries()].map(
              ([code, name]) => ({
                  projectId: 0,
                  projectName: scopedCurrent.projectName,
                  categoryCode: String(code),
                  categoryName: String(name),
                  assetCount: scopedCurrent.assets.filter((asset) => asset.categoryCode === code).length
              })
          )
        : originalProjectState.currentEpisodeCategories

    async function loadAssetCenterTree() {
        if (assetCenterTreeLoadingRef.current) return
        assetCenterTreeLoadingRef.current = true
        setAssetCenterTreeLoading(true)
        try {
            setAssetCenterTree(await userAssetCenterCategoryTree({}))
        } catch {
            setAssetCenterTree([])
        } finally {
            assetCenterTreeLoadingRef.current = false
            setAssetCenterTreeLoading(false)
        }
    }

    async function loadProjectsForModal() {
        const cid = currentProjectAssets ? null : useCreationStore.getState().currentProjectId
        const workTitle = useCreationStore.getState().workTitle
        try {
            const {rows} = await userProjectList({pageNum: 1, pageSize: 200})
            const list = rows.map((r) => ({
                id: String(r.id),
                name:
                    r.projectName?.trim() ||
                    translate('components.steps.import.script.modal.6debc964', {p0: r.id ?? ''})
            }))
            if (cid && list.some((p) => p.id === String(cid))) {
                setProjects(list)
                setCurrentProjectId(String(cid))
            } else if (cid) {
                list.unshift({
                    id: String(cid),
                    name: workTitle || translate('components.steps.import.script.modal.6debc964', {p0: cid ?? ''})
                })
                setProjects(list)
                setCurrentProjectId(String(cid))
            } else {
                setProjects(list)
                if (list.length) setCurrentProjectId(list[0].id)
            }
        } catch {
            if (cid) {
                setProjects([
                    {
                        id: String(cid),
                        name: workTitle || translate('components.steps.import.script.modal.6debc964', {p0: cid ?? ''})
                    }
                ])
                setCurrentProjectId(String(cid))
            }
        }
    }

    useEffect(() => {
        if (!open) {
            setSelectedAsset(null)
            setSelectedAssets([])
            return
        }
        clearPersonalCenterAllCache()
        clearOfficialMaterialAllCache()
        void loadProjectsForModal()
        void loadAssetCenterTree()
    }, [open])

    useEffect(() => {
        if (!open || !assetCenterTree.length) return
        const pid = displayProjectId
        if (activeTab === 'current' && pid) {
            setExpandedNodes((m) => ({...m, [`project-${pid}`]: true}))
            if (!selectedNode) {
                selectNode(`project-${pid}`, null, currentProject)
            }
        }
    }, [assetCenterTree])

    const breadcrumbPath = (() => {
        const path: string[] = []

        if (activeTab === 'material') {
            if (selectedNode === 'material-library') {
                path.push(translate('components.steps.import.script.modal.ae26058f'))
            } else if (selectedNode?.startsWith('material-')) {
                path.push(translate('components.steps.import.script.modal.ae26058f'))
                const categoryKey = selectedNode.replace('material-', '')
                const category = materialCategories.find((c) => c.key === categoryKey)
                if (category) {
                    path.push(category.label)
                }
            }
        } else if (activeTab === 'history') {
            if (selectedNode) {
                const parts = selectedNode.split('-')
                if (parts[0] === 'project' && parts.length === 2) {
                    const projectId = Number(parts[1])
                    const project = assetCenterTree.find((p) => p.projectId === projectId)
                    if (project)
                        path.push(
                            project.projectName ||
                                translate('components.steps.import.script.modal.6debc964', {p0: projectId ?? ''})
                        )
                } else if (parts.length >= 3 && /^\d+$/.test(parts[0] ?? '') && /^\d+$/.test(parts[1] ?? '')) {
                    const projectId = Number(parts[0])
                    const episodeId = Number(parts[1])
                    const categoryCode = parts.slice(2).join('-')
                    const project = assetCenterTree.find((p) => p.projectId === projectId)
                    const episode = project?.children?.find((ep) => (ep.episodeId ?? 0) === episodeId)
                    const category = episode?.children?.find((c) => c.categoryCode === categoryCode)
                    if (project)
                        path.push(
                            project.projectName ||
                                translate('components.steps.import.script.modal.6debc964', {p0: projectId ?? ''})
                        )
                    if (episode) {
                        path.push(episodeDisplayLabel(episode))
                    }
                    if (category) path.push(category.categoryName || categoryCode)
                }
            }
        } else if (activeTab === 'current') {
            if (selectedNode) {
                if (selectedNode.startsWith('project-')) {
                    path.push(currentProject.name)
                } else {
                    const dash = selectedNode.indexOf('-')
                    if (dash > 0) {
                        path.push(currentProject.name)
                        const categoryKey = selectedNode.slice(dash + 1)
                        const category = currentEpisodeCategories.find((c) => c.categoryCode === categoryKey)
                        if (category) path.push(category.categoryName || categoryKey)
                    }
                }
            }
        }

        path.push(...currentPath)

        return path
    })()

    const isBreadcrumbCurrent = (index: number) => {
        if (index === -1) {
            return breadcrumbPath.length === 0
        }
        return index === breadcrumbPath.length - 1
    }

    const prevTabRef = useRef(activeTab)
    useEffect(() => {
        if (prevTabRef.current === activeTab) return
        prevTabRef.current = activeTab
        const newTab = activeTab
        setSelectedNode(null)
        setSelectedCategory(null)
        setCurrentPath([])
        setSelectedAsset(null)
        setSelectedAssets([])

        if (newTab === 'material') {
            setExpandedNodes((m) => ({...m, 'material-library': true}))
            selectMaterialLibrary()
        } else if (newTab === 'history') {
            setExpandedNodes((m) => ({...m, 'my-works': true}))
        } else if (newTab === 'current') {
            const pid =
                currentProjectAssets?.projectId ||
                currentProjectId ||
                String(useCreationStore.getState().currentProjectId ?? '')
            if (pid) {
                setExpandedNodes((m) => ({...m, [`project-${pid}`]: true}))
                selectNode(`project-${pid}`, null, currentProject)
            }
        }
    }, [activeTab])

    function selectMaterialLibrary() {
        setSelectedNode('material-library')
        setSelectedCategory({
            key: 'material-library',
            label: translate('components.steps.import.script.modal.ae26058f')
        })
        setExpandedNodes((m) => ({...m, 'material-library': true}))
        setCurrentPath([])
        setSelectedAsset(null)
    }

    function selectMaterialCategory(category: MaterialCategory) {
        setSelectedNode(`material-${category.key}`)
        setSelectedCategory(category)
        setCurrentPath([])
        setSelectedAsset(null)
        setSelectedAssets([])
    }

    useEffect(() => {
        if (!open || initialTab !== 'material' || !initialMaterialCategory) return
        setActiveTab('material')
        setTimeout(() => {
            const cat = materialCategories.find((c) => c.key === initialMaterialCategory)
            if (cat) {
                setExpandedNodes((m) => ({...m, 'material-library': true}))
                selectMaterialCategory(cat)
            }
        }, 0)
    }, [open])

    useEffect(() => {
        const cid = currentProjectAssets?.projectId || useCreationStore.getState().currentProjectId
        if (cid) {
            const pid = String(cid)
            setCurrentProjectId(pid)
            setExpandedNodes((m) => ({...m, [`project-${pid}`]: true}))
            selectNode(`project-${pid}`, null, currentProject)
        }
    }, [])

    function categoryToSelection(cat: AssetCenterCategoryTreeVO, projectId: number, episodeId: number) {
        const code = cat.categoryCode || ''
        return {
            key: code,
            label: cat.categoryName || code,
            projectId,
            episodeId
        }
    }

    function selectCurrentCategory(cat: AssetCenterCategoryTreeVO) {
        if (scopedCurrent) {
            const code = cat.categoryCode || ''
            setSelectedNode(`${scopedCurrent.projectId}-${code}`)
            setSelectedCategory({key: code, label: cat.categoryName || code})
            setSelectedAsset(null)
            setSelectedAssets([])
            setCurrentPath([])
            return
        }
        const pid = Number(displayProjectId)
        if (!Number.isFinite(pid) || pid <= 0) return
        const epId = importModalEpisodeId
        const code = cat.categoryCode || ''
        setSelectedNode(`${pid}-${code}`)
        setSelectedCategory(categoryToSelection(cat, pid, epId))
        setSelectedAsset(null)
        setSelectedAssets([])
        setCurrentPath([])
    }

    function toggleNode(key: string) {
        setExpandedNodes((m) => ({...m, [key]: !m[key]}))
    }

    function handleProjectClick(key: string, project?: any) {
        selectNode(key, null, project)
    }

    function handleHistoryProjectClick(project: AssetCenterCategoryTreeVO) {
        const key = `project-${project.projectId}`
        setSelectedNode(key)
        setSelectedCategory({projectId: project.projectId, label: project.projectName})
        setSelectedAsset(null)
        setSelectedAssets([])
        setCurrentPath([])
    }

    function handleHistoryEpisodeClick(project: AssetCenterCategoryTreeVO, episode: AssetCenterCategoryTreeVO) {
        const epId = episode.episodeId ?? 0
        const key = `episode-${project.projectId}-${epId}`
        setSelectedNode(key)
        setSelectedCategory({
            projectId: project.projectId,
            episodeId: epId,
            label:
                episode.episodeTitle ||
                translate('components.steps.import.script.modal.64a2df8f', {p0: episode.episodeNo ?? ''})
        })
        setSelectedAsset(null)
        setSelectedAssets([])
        setCurrentPath([])
    }

    function selectHistoryCategory(
        project: AssetCenterCategoryTreeVO,
        episode: AssetCenterCategoryTreeVO,
        cat: AssetCenterCategoryTreeVO
    ) {
        const epId = episode.episodeId ?? 0
        const code = cat.categoryCode || ''
        setSelectedNode(`${project.projectId}-${epId}-${code}`)
        setSelectedCategory({
            key: code,
            label: cat.categoryName || code,
            projectId: project.projectId,
            episodeId: epId
        })
        setSelectedAsset(null)
        setSelectedAssets([])
        setCurrentPath([])
    }

    function selectNode(key: string, category?: any, _project?: any) {
        setSelectedNode(key)
        if (category?.categoryCode) {
            const dash = key.indexOf('-')
            const pid = dash > 0 ? Number(key.slice(0, dash)) : Number(displayProjectId)
            setSelectedCategory(
                categoryToSelection(
                    category,
                    Number.isFinite(pid) ? pid : Number(displayProjectId),
                    importModalEpisodeId
                )
            )
        } else {
            setSelectedCategory(category)
        }
        setSelectedAsset(null)
        setCurrentPath([])
    }

    function getProjectId(): string | null {
        const sn = selectedNodeRef.current
        if (!sn) return null
        if (sn.startsWith('project-')) {
            return sn.replace(/^project-/, '')
        }
        const i = sn.indexOf('-')
        if (i > 0) {
            const head = sn.slice(0, i)
            if (/^\d+$/.test(head)) return head
        }
        return null
    }

    function isScriptImportContext(): boolean {
        return acceptAssetType === 'script' || acceptAssetType === 'all'
    }

    async function confirmScriptImportIfNeeded(): Promise<boolean> {
        if (!isScriptImportContext() || !beforeScriptImport) return true
        try {
            return await beforeScriptImport()
        } catch {
            return false
        }
    }

    async function runImportCallback<T>(callback: ImportModalCallback<T> | undefined, payload: T) {
        const result = await invokeImportModalCallback(callback, payload)
        if (result.error) {
            const cause = result.error as {msg?: string; message?: string}
            message.error(cause?.msg || cause?.message || translate('components.steps.import.script.modal.e58866ca'))
        }
        return result.accepted
    }

    async function resolveSelectedScriptContent(asset: Record<string, any>): Promise<string> {
        const raw = asset.raw ?? {}
        const id = Number(raw.id ?? asset.id)
        const categoryCode =
            String(raw.categoryCode || '').trim() ||
            resolveImportModalCategoryCode(selectedNode, selectedCategory) ||
            String(raw.assetType || '').trim()

        if (Number.isFinite(id) && id > 0 && categoryCode) {
            const detail = await userAssetCenterDetail({categoryCode, id})
            const content = detail.content ?? {}
            const text = [
                content.originalText,
                content.storyScript,
                content.dialogueText,
                content.ttsText,
                content.promptText,
                content.introduction,
                content.summary
            ].find((value) => typeof value === 'string' && value.trim())
            if (typeof text === 'string') return scriptApiTextToEditorHtml(text)
        }

        const directContent = String(asset.content || '').trim()
        if (directContent) {
            return /<[a-z][\s\S]*>/i.test(directContent) ? directContent : scriptApiTextToEditorHtml(directContent)
        }
        throw new Error(translate('components.steps.import.script.modal.8a660676'))
    }

    async function emitScriptImport(
        content: string,
        successMessage = translate('components.steps.import.script.modal.ff69099d')
    ) {
        if (!(await confirmScriptImportIfNeeded())) return false
        if (!(await runImportCallback(onImport, content))) return false
        onOpenChange(false)
        message.success(successMessage)
        return true
    }

    function handleSelectFile() {
        if (onLocalFileSelect) {
            onLocalFileSelect()
            return
        }
        if (acceptAssetType === 'mixed') {
            message.warning(translate('components.steps.import.script.modal.1cfab7f3'))
            return
        }
        openImportScriptFilePicker({
            acceptAssetType,
            multiple,
            locale,
            getProjectId:
                currentScriptMaxChars === undefined
                    ? getProjectId
                    : () => String(useCreationStore.getState().currentProjectId ?? '') || null,
            currentScriptMaxChars,
            getImportEpisodeId: () => {
                const e = useCreationStore.getState().currentEpisodeId
                if (e != null && e >= 0) return e
                return 0
            },
            confirmScriptImportIfNeeded,
            emitImport: (content) => runImportCallback(onImport, content),
            emitImportMultiple: (assets) => runImportCallback(onImportMultiple, assets),
            closeModal: () => onOpenChange(false)
        })
    }

    function handleCancel() {
        onOpenChange(false)
        setSelectedAsset(null)
        setSelectedAssets([])
    }

    function handleAssetSelect(asset: any) {
        if (!isAcceptedImportAsset(asset, acceptAssetType)) {
            message.warning(
                isScriptImportContext()
                    ? translate('components.steps.import.script.modal.8dfb324b')
                    : translate('components.steps.import.script.modal.6f59f233', {
                          p0:
                              (acceptAssetType === 'image'
                                  ? translate('components.steps.import.script.modal.1f7ddfb7')
                                  : acceptAssetType === 'video'
                                    ? translate('components.steps.import.script.modal.f0387568')
                                    : translate('components.steps.import.script.modal.3707b73c')) ?? ''
                      })
            )
            return
        }
        if (multiple) {
            const idx = selectedAssets.findIndex((a) => a.id === asset.id)
            if (idx >= 0) {
                setSelectedAssets(selectedAssets.filter((a) => a.id !== asset.id))
            } else {
                setSelectedAssets([...selectedAssets, asset])
            }
        } else {
            setSelectedAsset(selectedAsset?.id === asset.id ? null : asset)
        }
    }

    function handleNavigate(folderName: string) {
        setCurrentPath((p) => [...p, folderName])

        if (activeTab === 'material') {
            const category = materialCategories.find((c) => c.label === folderName)
            if (category) {
                setSelectedNode(`material-${category.key}`)
                setSelectedCategory(category)
                setExpandedNodes((m) => ({...m, 'material-library': true}))
            }
        } else if (activeTab === 'current') {
            const pid = displayProjectId
            const cat = currentEpisodeCategories.find((c) => (c.categoryName || c.categoryCode) === folderName)
            if (cat && pid) {
                selectCurrentCategory(cat)
                setExpandedNodes((m) => ({...m, [`project-${pid}`]: true}))
            }
        } else if (activeTab === 'history') {
            if (selectedNode?.startsWith('project-')) {
                const projectId = Number(selectedNode.replace(/^project-/, ''))
                const project = findAssetCenterProject(assetCenterTree, projectId)
                const episodes = project?.children ?? []
                if (episodes.length === 1) {
                    const episode = episodes[0]!
                    const cat = getEpisodeCategories(episode).find(
                        (c) => (c.categoryName || c.categoryCode) === folderName
                    )
                    if (project && cat) {
                        selectHistoryCategory(project, episode, cat)
                        setExpandedNodes((m) => ({
                            ...m,
                            [`project-${projectId}`]: true,
                            [`episode-${projectId}-${episode.episodeId ?? 0}`]: true
                        }))
                        return
                    }
                }
                const episode = episodes.find((ep) => episodeDisplayLabel(ep) === folderName)
                if (project && episode) {
                    handleHistoryEpisodeClick(project, episode)
                    setExpandedNodes((m) => ({
                        ...m,
                        [`project-${projectId}`]: true,
                        [`episode-${projectId}-${episode.episodeId ?? 0}`]: true
                    }))
                }
            } else if (selectedNode?.startsWith('episode-')) {
                const m = selectedNode.match(/^episode-(\d+)-(\d+)$/)
                if (m) {
                    const projectId = Number(m[1])
                    const episodeId = Number(m[2])
                    const project = findAssetCenterProject(assetCenterTree, projectId)
                    const episode = findAssetCenterEpisode(project, episodeId)
                    const cat = episode?.children?.find((c) => (c.categoryName || c.categoryCode) === folderName)
                    if (project && episode && cat) {
                        selectHistoryCategory(project, episode, cat)
                        setExpandedNodes((mm) => ({
                            ...mm,
                            [`project-${projectId}`]: true,
                            [`episode-${projectId}-${episodeId}`]: true
                        }))
                    }
                }
            }
        }
    }

    function navigateToRoot() {
        setCurrentPath([])
    }

    function navigateToBreadcrumb(index: number) {
        if (selectedNode) {
            const parts = selectedNode.split('-')
            let basePathLength = 1

            if (activeTab === 'material') {
                if (selectedNode !== 'material-library') {
                    basePathLength = 2
                }
            } else {
                if (parts.length > 2 || (parts[0] === 'project' && parts.length === 2)) {
                    basePathLength = 2
                }
            }

            const targetIndex = index - basePathLength
            if (targetIndex >= 0) {
                setCurrentPath((p) => p.slice(0, targetIndex + 1))
            } else {
                setCurrentPath([])
                navigateToRoot()
            }
        }
    }

    async function handleConfirm() {
        if (multiple) {
            if (selectedAssets.length === 0) {
                message.warning(translate('components.steps.import.script.modal.16018df7'))
                return
            }
            if (selectedAssets.some((asset) => !isAcceptedImportAsset(asset, acceptAssetType))) {
                message.error(translate('components.steps.import.script.modal.96deea14'))
                return
            }
            const count = selectedAssets.length
            if (!(await runImportCallback(onImportMultiple, [...selectedAssets]))) return
            onOpenChange(false)
            setSelectedAssets([])
            message.success(translate('components.steps.import.script.modal.d1801f66', {p0: count ?? ''}))
        } else {
            if (!selectedAsset) {
                message.warning(translate('components.steps.import.script.modal.56df80bc'))
                return
            }
            if (!isAcceptedImportAsset(selectedAsset, acceptAssetType)) {
                message.error(
                    isScriptImportContext()
                        ? translate('components.steps.import.script.modal.8dfb324b')
                        : translate('components.steps.import.script.modal.404a6244', {
                              p0:
                                  (acceptAssetType === 'image'
                                      ? translate('components.steps.import.script.modal.1f7ddfb7')
                                      : acceptAssetType === 'video'
                                        ? translate('components.steps.import.script.modal.f0387568')
                                        : translate('components.steps.import.script.modal.3707b73c')) ?? ''
                          })
                )
                return
            }
            if (acceptAssetType === 'mixed') {
                if (!(await runImportCallback(onImport, selectedAsset))) return
                onOpenChange(false)
                setSelectedAsset(null)
                message.success(translate('components.steps.import.script.modal.3de90d85'))
                return
            }
            if (isVideoAsset(selectedAsset)) {
                if (!(await runImportCallback(onImport, selectedAsset))) return
                onOpenChange(false)
                message.success(translate('components.steps.import.script.modal.6a3af0cb'))
                setSelectedAsset(null)
                return
            }
            if (isImageAsset(selectedAsset)) {
                if (!(await runImportCallback(onImport, selectedAsset))) return
                onOpenChange(false)
                message.success(translate('components.steps.import.script.modal.a440b8f7'))
                setSelectedAsset(null)
            } else if (isScriptAsset(selectedAsset)) {
                try {
                    const content = await resolveSelectedScriptContent(selectedAsset)
                    await emitScriptImport(content)
                } catch (error: unknown) {
                    const cause = error as {msg?: string; message?: string}
                    message.error(
                        cause?.msg || cause?.message || translate('components.steps.import.script.modal.4fd945b7')
                    )
                }
            } else {
                message.warning(translate('components.steps.import.script.modal.56df80bc'))
            }
        }
    }

    const modalWidth = typeof window === 'undefined' ? 1200 : Math.min(1200, Math.max(320, window.innerWidth - 48))

    return (
        <Modal
            open={open}
            width={modalWidth}
            footer={null}
            title={null}
            closable={false}
            zIndex={modalZIndex}
            centered
            className="import-script-modal"
            wrapClassName="create-flow-modal import-script-modal-wrap"
            onCancel={handleCancel}
        >
            <div className="import-script-modal-shell">
                <header className="modal-header">
                    <div className="header-top">
                        <ModalTitleWatermark title={modalTitle} watermark="IMPORT" />
                        <button
                            type="button"
                            className="import-script-close"
                            aria-label={translate('components.steps.import.script.modal.5d549bfd')}
                            onClick={handleCancel}
                        >
                            <CloseOutlined />
                        </button>
                    </div>
                    <div className="header-tabs">
                        <div className="import-tab-bar__inner">
                            <div className="import-tab-inner">
                                <button
                                    type="button"
                                    className={`import-tab${activeTab === 'current' ? ' import-tab--active' : ''}`}
                                    onClick={() => setActiveTab('current')}
                                >
                                    {translate('components.steps.import.script.modal.581fc4ad')}
                                </button>
                                <button
                                    type="button"
                                    className={`import-tab${activeTab === 'history' ? ' import-tab--active' : ''}`}
                                    onClick={() => setActiveTab('history')}
                                >
                                    {translate('components.steps.import.script.modal.d5e05a9f')}
                                </button>
                                <button
                                    type="button"
                                    className={`import-tab${activeTab === 'material' ? ' import-tab--active' : ''}`}
                                    onClick={() => setActiveTab('material')}
                                >
                                    {translate('components.steps.import.script.modal.ae26058f')}
                                </button>
                                <button
                                    type="button"
                                    className={`import-tab${activeTab === 'shared' ? ' import-tab--active' : ''}`}
                                    onClick={() => setActiveTab('shared')}
                                >
                                    {translate('components.steps.import.script.modal.456b5941')}
                                </button>
                            </div>
                        </div>
                    </div>
                </header>

                <div className="import-container">
                    <div className="sidebar">
                        <div className="sidebar-header">
                            <h3 className="sidebar-title">{sidebarTitle}</h3>
                        </div>
                        <ImportScriptSidebarTree
                            activeTab={activeTab}
                            displayProjectId={displayProjectId}
                            currentProject={currentProject}
                            currentEpisodeCategories={currentEpisodeCategories}
                            assetCenterTree={assetCenterTree}
                            assetCenterTreeLoading={assetCenterTreeLoading}
                            expandedNodes={expandedNodes}
                            selectedNode={selectedNode}
                            onToggleNode={toggleNode}
                            onProjectClick={handleProjectClick}
                            onSelectCurrentCategory={selectCurrentCategory}
                            onHistoryProjectClick={handleHistoryProjectClick}
                            onHistoryEpisodeClick={handleHistoryEpisodeClick}
                            onSelectHistoryCategory={selectHistoryCategory}
                            onSelectMaterialLibrary={selectMaterialLibrary}
                            onSelectMaterialCategory={selectMaterialCategory}
                        />
                    </div>

                    <div className="main-content">
                        <div className="breadcrumb">
                            <span
                                className={`breadcrumb-item ${
                                    isBreadcrumbCurrent(-1) ? 'breadcrumb-current' : 'breadcrumb-muted'
                                }`}
                                onClick={navigateToRoot}
                            >
                                {translate('components.steps.import.script.modal.d6378660')}
                            </span>
                            {breadcrumbPath.map((item, index) => (
                                <span key={index} style={{display: 'contents'}}>
                                    <RightOutlined className="breadcrumb-separator" />
                                    <span
                                        className={`breadcrumb-item ${
                                            isBreadcrumbCurrent(index) ? 'breadcrumb-current' : 'breadcrumb-muted'
                                        }`}
                                        onClick={() => navigateToBreadcrumb(index)}
                                    >
                                        {item}
                                    </span>
                                </span>
                            ))}
                        </div>

                        <div className="content-area">
                            <AssetList
                                category={selectedNode}
                                type={activeTab}
                                projectId={getProjectId()}
                                episodeId={importListEpisodeId}
                                assetCenterTree={assetCenterTree}
                                currentPath={currentPath}
                                selectedCategory={selectedCategory}
                                multiple={multiple}
                                selectedAssetIds={multiple ? selectedAssetIds : []}
                                acceptAssetType={acceptAssetType}
                                modalOpen={open}
                                sourceAssets={activeTab === 'current' ? currentProjectAssets?.assets : undefined}
                                onSelect={handleAssetSelect}
                                onNavigate={handleNavigate}
                            />
                        </div>
                    </div>
                </div>

                <div className="modal-footer">
                    <div className="footer-left">
                        <Button className="import-btn-dashed" onClick={handleSelectFile} icon={<UploadOutlined />}>
                            {translate('components.steps.import.script.modal.14afd08c')}
                        </Button>
                    </div>
                    <div className="footer-right">
                        <Button onClick={handleCancel}>
                            <div className="text-gradient">
                                {translate('components.steps.import.script.modal.000894d0')}
                            </div>
                        </Button>
                        <Button
                            type="primary"
                            disabled={multiple ? selectedAssets.length === 0 : !selectedAsset}
                            onClick={() => void handleConfirm()}
                        >
                            {translate('components.steps.import.script.modal.276b46df')}
                        </Button>
                    </div>
                </div>
            </div>
        </Modal>
    )
}

export default ImportScriptModal
