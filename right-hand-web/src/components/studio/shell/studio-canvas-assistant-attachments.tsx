'use client'

import {translate as translateGlobal, useTranslation} from '@/locales'
import {type Ref, useImperativeHandle, useMemo, useRef, useState} from 'react'
import {message} from 'antd'
import {
    StudioCanvasAssistantAttachmentPicker,
    type StudioCanvasAssistantAttachmentPickerHandle
} from './studio-canvas-assistant-attachment-picker'
import {useCanvasProjectRuntime} from '@/components/studio/free/canvas-project-runtime-context'
import {useUiStore as useStudioUiStore} from '@/stores/canvas/ui'
import {canvasTextImport} from '@/utils/business/canvas'
import {userAssetCenterDetail} from '@/utils/business-api'
import {htmlToPlainPreserveLineBreaks} from '@/utils/html-plain'
import {createTrackedObjectUrl, revokeObjectUrl} from '@/utils/object-url'
import {apiErrorMessage} from '@/utils/api-error'
import {
    type CanvasAssistantAttachment,
    canvasAssistantAttachmentKind,
    type CanvasAssistantAttachmentKind,
    canvasAssistantLibraryAttachment
} from '@/utils/canvas/canvas-assistant-attachment'

function plainContent(content: string) {
    const text = /<[a-z][\s\S]*>/i.test(content) ? htmlToPlainPreserveLineBreaks(content) : content
    if (!text.trim() || text.length > 65536 || new TextEncoder().encode(text).length > 128 * 1024)
        throw new Error(translateGlobal('components.studio.shell.studio.canvas.assistant.attachments.427340b8'))
    return text
}

export interface StudioCanvasAssistantAttachmentHandle extends StudioCanvasAssistantAttachmentPickerHandle {
    add: (items: CanvasAssistantAttachment[]) => Promise<string[] | null>
}

export function StudioCanvasAssistantAttachments({
    disabled,
    onReferencesAdded,
    onOpenDocuments,
    ref
}: {
    disabled: boolean
    onReferencesAdded?: (ids: string[]) => void
    onOpenDocuments?: () => void
    ref?: Ref<StudioCanvasAssistantAttachmentHandle>
}) {
    const translate = useTranslation()
    const runtime = useCanvasProjectRuntime()
    const nodes = useStudioUiStore((state) => state.nodes)
    const scopeKey = useStudioUiStore((state) => state.scopeKey)
    const savedAt = useStudioUiStore((state) => state.savedAt)
    const picker = useRef<StudioCanvasAssistantAttachmentPickerHandle>(null)
    const inFlight = useRef(false)
    const [busy, setBusy] = useState(false)
    const blocked = disabled || busy || !runtime || !runtime.connected || !runtime.canEdit
    const projectId = runtime?.project?.projectId || '',
        projectName =
            runtime?.project?.projectName ||
            translate('components.studio.shell.studio.canvas.assistant.attachments.7b663c4a')
    const workspaceRevision = runtime?.project?.workspace.revision
    const nodeResources = runtime?.nodeResources,
        getNodeVersion = runtime?.getNodeVersion
    const currentAssets = useMemo(
        () => ({
            projectId,
            projectName,
            snapshotSavedAt: savedAt,
            assets: nodes
                .filter(
                    (node) =>
                        ['text', 'image', 'video'].includes(node.data.kind) &&
                        !node.data.canvasTransient &&
                        (getNodeVersion?.(node.id) ?? 0) > 0
                )
                .filter((node) =>
                    node.data.kind === 'text'
                        ? !!node.data.documentContent
                        : !!node.data.mediaUrl &&
                          (!!nodeResources?.(node.id).length ||
                              /^[1-9][0-9]*$/.test(String(node.data.canvasCurrentResultId || '')))
                )
                .map((node) => ({
                    id: node.id,
                    canvasNodeId: node.id,
                    canvasObjectVersion: getNodeVersion?.(node.id),
                    canvasWorkspaceRevision: workspaceRevision,
                    name: node.data.title || node.data.label,
                    type: node.data.kind === 'text' ? 'text' : node.data.kind,
                    content: node.data.documentContent || '',
                    url: node.data.mediaUrl || '',
                    thumbnail: node.data.mediaUrl || '',
                    categoryCode: node.data.kind.toUpperCase(),
                    categoryName:
                        node.data.kind === 'text'
                            ? translate('components.studio.shell.studio.canvas.assistant.attachments.2a405997')
                            : node.data.kind === 'image'
                              ? translate('components.studio.shell.studio.canvas.assistant.attachments.1f7ddfb7')
                              : translate('components.studio.shell.studio.canvas.assistant.attachments.f0387568')
                }))
        }),
        [nodes, savedAt, projectId, projectName, workspaceRevision, nodeResources, getNodeVersion, translate]
    )

    const add = async (items: CanvasAssistantAttachment[]) => {
        if (blocked || inFlight.current || !runtime?.project || !items.length) return null
        const kinds = items.map((item) => {
            const kind = canvasAssistantAttachmentKind(item)
            if (item instanceof File) return kind
            if (item.canvasNodeId) {
                const source = useStudioUiStore.getState().nodes.find((node) => node.id === item.canvasNodeId)
                if (!source || runtime.getNodeVersion(source.id) !== item.canvasObjectVersion)
                    throw new Error(translate('components.studio.shell.studio.canvas.assistant.attachments.ba560ace'))
            } else canvasAssistantLibraryAttachment(item)
            return kind
        })
        const expectedScope = scopeKey,
            expectedWorkspace = runtime.project.workspace.workspaceId
        inFlight.current = true
        setBusy(true)
        const jobs: Array<{
            item: CanvasAssistantAttachment
            kind: CanvasAssistantAttachmentKind
            nodeId: string
            localUrl?: string
        }> = []
        const current = (nodeId: string) =>
            useStudioUiStore.getState().scopeKey === expectedScope &&
            runtime.project?.workspace.workspaceId === expectedWorkspace &&
            useStudioUiStore.getState().nodes.some((node) => node.id === nodeId)
        let succeeded = 0
        const referenceOrder: string[] = []
        try {
            items.forEach((item, index) => {
                if (!(item instanceof File) && item.canvasNodeId) {
                    referenceOrder.push(String(item.canvasNodeId))
                    return
                }
                const kind = kinds[index],
                    localUrl = item instanceof File && kind !== 'text' ? createTrackedObjectUrl(item) : undefined
                try {
                    const title =
                        item instanceof File
                            ? item.name.replace(/\.[^.]+$/, '')
                            : String(
                                  item.name ||
                                      item.title ||
                                      translate('components.studio.shell.studio.canvas.assistant.attachments.97daf3e0')
                              )
                    const nodeId = useStudioUiStore.getState().addNode(kind, undefined, {
                        title,
                        status: 'generating',
                        canvasTransient: true,
                        mediaKind: kind,
                        ...(localUrl ? {mediaUrl: localUrl} : {})
                    })
                    jobs.push({item, kind, nodeId, localUrl})
                    referenceOrder.push(nodeId)
                } catch (cause) {
                    revokeObjectUrl(localUrl)
                    throw cause
                }
            })
            onReferencesAdded?.(referenceOrder)
            for (const job of jobs) {
                try {
                    let patch
                    let sourceVersion = job.item instanceof File ? undefined : job.item.canvasObjectVersion
                    if (!(job.item instanceof File) && job.item.canvasNodeId) {
                        const sourceNodeId = job.item.canvasNodeId
                        const source = useStudioUiStore.getState().nodes.find((node) => node.id === sourceNodeId)
                        if (
                            !source ||
                            runtime.getNodeVersion(source.id) !== sourceVersion ||
                            (job.kind === 'text'
                                ? source.data.documentContent !== job.item.content
                                : source.data.mediaUrl !== job.item.url)
                        )
                            throw new Error(
                                translate('components.studio.shell.studio.canvas.assistant.attachments.ed0ffa60')
                            )
                    }
                    if (job.kind === 'text') {
                        let content: string
                        if (job.item instanceof File)
                            content = (await canvasTextImport(expectedWorkspace, job.item)).textContent
                        else if (job.item.canvasNodeId || job.item.importSource === 'OFFICIAL_ASSET')
                            content = String(job.item.content || '')
                        else {
                            const id = String(job.item.raw?.id ?? job.item.id),
                                categoryCode = String(
                                    job.item.raw?.categoryCode || job.item.categoryCode || job.item.raw?.assetType || ''
                                ).trim()
                            if (!categoryCode)
                                throw new Error(
                                    translate('components.studio.shell.studio.canvas.assistant.attachments.8c19b251')
                                )
                            const detail = await userAssetCenterDetail({categoryCode, id})
                            const value = detail.content || {}
                            content = String(
                                [
                                    value.originalText,
                                    value.storyScript,
                                    value.dialogueText,
                                    value.ttsText,
                                    value.promptText,
                                    value.introduction,
                                    value.summary
                                ].find((text) => typeof text === 'string' && text.trim()) || ''
                            )
                        }
                        patch = {documentContent: plainContent(content), mediaKind: 'text' as const}
                    } else {
                        const resource =
                            job.item instanceof File
                                ? await runtime.uploadResource(job.item, job.kind === 'video' ? 'VIDEO' : 'IMAGE')
                                : await runtime.resolveResourceReference({
                                      id: String(job.item.id),
                                      kind: job.item.canvasNodeId
                                          ? 'node'
                                          : job.item.importSource === 'OFFICIAL_ASSET'
                                            ? 'library'
                                            : 'asset',
                                      ...(job.item.canvasNodeId
                                          ? {nodeId: String(job.item.canvasNodeId)}
                                          : {assetId: String(job.item.raw?.id ?? job.item.id)}),
                                      title: String(job.item.name || ''),
                                      mediaKind: job.kind,
                                      ...(job.item.importSource === 'ASSET_CENTER'
                                          ? {
                                                sourceCategoryCode: String(
                                                    job.item.raw?.categoryCode || job.item.categoryCode || ''
                                                ).trim()
                                            }
                                          : {})
                                  })
                        if (resource.mediaType !== job.kind.toUpperCase())
                            throw new Error(
                                translate('components.studio.shell.studio.canvas.assistant.attachments.25a27d6e')
                            )
                        if (!(job.item instanceof File) && job.item.canvasNodeId) {
                            const resolvedVersion = runtime.getNodeVersion(job.item.canvasNodeId)
                            if (resolvedVersion === null || resolvedVersion <= 0)
                                throw new Error(
                                    translate('components.studio.shell.studio.canvas.assistant.attachments.ed0ffa60')
                                )
                            sourceVersion = resolvedVersion
                        }
                        patch = {
                            mediaUrl: resource.resourceUrl,
                            mediaKind: job.kind,
                            canvasResourceIds: [String(resource.resourceId)],
                            canvasPrimaryResourceId: String(resource.resourceId)
                        }
                    }
                    if (!current(job.nodeId)) continue
                    if (!(job.item instanceof File) && job.item.canvasNodeId) {
                        const sourceNodeId = job.item.canvasNodeId
                        const source = useStudioUiStore.getState().nodes.find((node) => node.id === sourceNodeId)
                        if (
                            !source ||
                            runtime.getNodeVersion(source.id) !== sourceVersion ||
                            (job.kind === 'text'
                                ? source.data.documentContent !== job.item.content
                                : source.data.mediaUrl !== job.item.url)
                        )
                            throw new Error(
                                translate('components.studio.shell.studio.canvas.assistant.attachments.ed0ffa60')
                            )
                    }
                    useStudioUiStore.getState().updateNodeData(job.nodeId, {
                        ...patch,
                        status: 'success',
                        canvasTransient: false,
                        errorMessage: undefined
                    })
                    succeeded += 1
                } catch (cause) {
                    if (current(job.nodeId))
                        useStudioUiStore.getState().updateNodeData(job.nodeId, {
                            status: 'failed',
                            errorMessage: apiErrorMessage(
                                cause,
                                translate('components.studio.shell.studio.canvas.assistant.attachments.ad4e724f')
                            ),
                            mediaUrl: undefined
                        })
                } finally {
                    revokeObjectUrl(job.localUrl)
                }
            }
            if (useStudioUiStore.getState().scopeKey !== expectedScope) return null
            if (succeeded) {
                try {
                    await runtime.saveNow()
                } catch (cause) {
                    void message.error(
                        translate('components.studio.shell.studio.canvas.assistant.attachments.ae6f9484', {
                            p0: apiErrorMessage(cause)
                        })
                    )
                    return null
                }
            }
            if (succeeded !== jobs.length) {
                void message.error(translate('components.studio.shell.studio.canvas.assistant.attachments.6658163e'))
                return null
            }
            return referenceOrder
        } catch (cause) {
            for (const job of jobs) {
                const node = useStudioUiStore.getState().nodes.find((item) => item.id === job.nodeId)
                if (current(job.nodeId) && node?.data.canvasTransient && node.data.status === 'generating')
                    useStudioUiStore.getState().updateNodeData(job.nodeId, {
                        status: 'failed',
                        errorMessage: apiErrorMessage(
                            cause,
                            translate('components.studio.shell.studio.canvas.assistant.attachments.ceb87e9b')
                        ),
                        mediaUrl: undefined
                    })
            }
            throw cause
        } finally {
            jobs.forEach((job) => revokeObjectUrl(job.localUrl))
            inFlight.current = false
            setBusy(false)
        }
    }
    useImperativeHandle(ref, () => ({
        add,
        openLocal: () => picker.current?.openLocal(),
        openLibrary: () => picker.current?.openLibrary(),
        openDocuments: () => picker.current?.openDocuments()
    }))
    return (
        <StudioCanvasAssistantAttachmentPicker
            key={scopeKey}
            ref={picker}
            disabled={blocked}
            currentAssets={currentAssets}
            onAdd={async (items) => Boolean(await add(items))}
            onOpenDocuments={onOpenDocuments}
        />
    )
}
