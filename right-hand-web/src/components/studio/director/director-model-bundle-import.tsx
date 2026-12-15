'use client'

import {useTranslation} from '@/locales'
import {digestSha256Hex} from "@/utils/sha256"
import {useEffect, useRef, useState} from 'react'
import {canvasQuoteIdentity} from '@/utils/canvas/canvas-quote'
import {Button, Modal} from 'antd'
import type {DirectorModelAsset, DirectorModelAssetKind} from "@/types"
import {useCanvasProjectRuntime} from '@/components/studio/free/canvas-project-runtime-context'
import {CanvasDropdownPopover as StudioCanvasDropdownPopover} from "@/components/canvas/chrome/canvas-dropdown-menu"
import {canvasPublicationModelUpload} from '@/utils/canvas/canvas-publication-api'
import {canvasOperationId} from '@/utils/canvas/canvas-id'
import {canvasRetryLedger} from '@/utils/canvas/canvas-retry-ledger'
import {loadCanvasModelBundle} from '@/utils/canvas/canvas-model-bundle'
import {disposeDirectorObjectTree} from './director-runtime-resources'
import {apiErrorMessage} from "@/utils/api-error"
import {useUiStore as useStudioUiStore} from "@/stores/canvas/ui"
import {createId as studioId} from "@/utils/studio/graph"
import {CanvasTooltip as StudioCanvasTooltip} from "@/components/canvas/chrome/canvas-tooltip"

export function DirectorModelBundleImport({
                                              kind,
                                              onImport,
                                              sceneId,
                                          }: {
    kind: DirectorModelAssetKind
    sceneId: string
    onImport: (asset: DirectorModelAsset) => void
}) {
    const translate = useTranslation()
    const runtime = useCanvasProjectRuntime(),
        [open, setOpen] = useState(false),
        [files, setFiles] = useState<Array<{ path: string; file: File }>>([]),
        [rootPath, setRootPath] = useState(''),
        [busy, setBusy] = useState(false),
        [error, setError] = useState('')
    const input = useRef<HTMLInputElement>(null),
        folder = useRef<HTMLInputElement>(null),
        lock = useRef(false),
        scope = useRef('')
    const mounted = useRef(true),
        currentScene = useRef(sceneId),
        openedScene = useRef('')
    currentScene.current = sceneId
    useEffect(() => {
        mounted.current = true
        return () => {
            mounted.current = false
        }
    }, [])
    const roots = files.filter((f) => /\.(glb|gltf|fbx|obj)$/i.test(f.path))

    function pick(selected: FileList | null) {
        if (!selected) return
        const items = Array.from(selected).map((file) => ({
            file,
            path: file.webkitRelativePath
                ? file.webkitRelativePath.split('/').slice(1).join('/')
                : file.name,
        }))
        setFiles(items)
        setRootPath(
            items.find((f) => /\.(glb|gltf|fbx|obj)$/i.test(f.path))?.path || '',
        )
        setError('')
    }

    async function submit() {
        if (lock.current || !runtime?.project || !rootPath) return
        lock.current = true
        setBusy(true)
        setError('')
        const workspaceId = runtime.project.workspace.workspaceId,
            currentScope = useStudioUiStore.getState().scopeKey
        const identity = canvasQuoteIdentity()
        const current = () =>
            mounted.current &&
            openedScene.current === currentScene.current &&
            canvasQuoteIdentity() === identity &&
            scope.current === currentScope &&
            useStudioUiStore.getState().scopeKey === currentScope &&
            runtime.project?.workspace.workspaceId === workspaceId
        try {
            if (
                files.length > 256 ||
                files.some((f) => f.file.size > 64 * 1024 * 1024) ||
                files.reduce((s, f) => s + f.file.size, 0) > 256 * 1024 * 1024
            )
                throw new Error(translate('components.studio.director.director.model.bundle.import.c3491bd0'))
            const hashes = []
            for (const item of files) {
                const hash = await digestSha256Hex(await item.file.arrayBuffer())
                hashes.push([item.path, hash])
            }
            if (!current()) throw new Error(translate('components.studio.director.director.model.bundle.import.922b1598'))
            const fingerprint = JSON.stringify([workspaceId, rootPath, hashes]),
                operationId = canvasRetryLedger.getOrCreate(
                    'model-bundle:' + workspaceId,
                    fingerprint,
                    () => canvasOperationId('model-bundle'),
                )
            const resource = await canvasPublicationModelUpload(
                workspaceId,
                operationId,
                'MODEL',
                rootPath,
                files,
            )
            if (!current()) return
            const parsed = await loadCanvasModelBundle(resource.bundle)
            disposeDirectorObjectTree(parsed)
            if (!current()) return
            const root = resource.bundle.files.find(
                (f) => f.path === resource.bundle.rootPath,
            )
            if (!root) throw new Error(translate('components.studio.director.director.model.bundle.import.21c69a28'))
            onImport({
                id: studioId('director-model'),
                name: rootPath
                    .split('/')
                    .pop()!
                    .replace(/\.[^.]+$/, ''),
                fileName: rootPath.split('/').pop()!,
                url: root.resourceUrl,
                format: resource.bundle.format,
                kind,
                source: 'local',
                resourceId: resource.resourceId,
                bundle: resource.bundle,
                byteSize: files.find((f) => f.path === rootPath)!.file.size,
                createdAt: new Date().toISOString(),
            })
            canvasRetryLedger.clear('model-bundle:' + workspaceId, fingerprint)
            setOpen(false)
            setFiles([])
        } catch (e) {
            if (current())
                setError(apiErrorMessage(e, translate('components.studio.director.director.model.bundle.import.357404a5')))
        } finally {
            lock.current = false
            if (mounted.current) setBusy(false)
        }
    }

    if (!runtime) return null
    return (
        <>
            <StudioCanvasTooltip
                title={!runtime.canEdit ? translate('components.studio.director.director.model.bundle.import.f5b76789') : undefined}
            >
                <Button
                    onClick={() => {
                        scope.current = useStudioUiStore.getState().scopeKey
                        openedScene.current = sceneId
                        setOpen(true)
                    }}
                    disabled={!runtime.canEdit}
                >
                    {translate('components.studio.director.director.model.bundle.import.90bfdba2')}</Button>
            </StudioCanvasTooltip>
            <Modal
                open={open}
                title={translate('components.studio.director.director.model.bundle.import.e81e8622')}
                centered
                className="director-recording-modal"
                onCancel={() => {
                    if (!busy) setOpen(false)
                }}
                mask={{closable: !busy}}
                closable={!busy}
                footer={
                    <Button
                        type="primary"
                        disabled={!rootPath || busy}
                        loading={busy}
                        onClick={() => void submit()}
                    >
                        {translate('components.studio.director.director.model.bundle.import.2f0cf844')}</Button>
                }
            >
                <p>
                    {translate('components.studio.director.director.model.bundle.import.7cdaeb91')}</p>
                <div style={{display: 'flex', gap: 8}}>
                    <Button disabled={busy} onClick={() => input.current?.click()}>
                        {translate('components.studio.director.director.model.bundle.import.1d10fa39')}</Button>
                    <Button disabled={busy} onClick={() => folder.current?.click()}>
                        {translate('components.studio.director.director.model.bundle.import.fea3a5dd')}</Button>
                </div>
                <input
                    hidden
                    multiple
                    type="file"
                    ref={input}
                    onChange={(e) => {
                        pick(e.target.files)
                        e.target.value = ''
                    }}
                />
                <input
                    hidden
                    multiple
                    type="file"
                    ref={(node) => {
                        folder.current = node
                        node?.setAttribute('webkitdirectory', '')
                    }}
                    onChange={(e) => {
                        pick(e.target.files)
                        e.target.value = ''
                    }}
                />
                <p>{translate('components.studio.director.director.model.bundle.import.df760d68', {p0: (files.length) ?? ''})}</p>
                {roots.length > 0 && (
                    <StudioCanvasDropdownPopover
                        activeKey={rootPath}
                        items={roots.map((f) => ({key: f.path, label: f.path}))}
                        onSelect={setRootPath}
                        ariaLabel={translate('components.studio.director.director.model.bundle.import.53d98848')}
                        trigger={
                            <Button
                                disabled={busy}>{rootPath || translate('components.studio.director.director.model.bundle.import.35346b2e')}</Button>
                        }
                    />
                )}
                {error && <p role="alert">{error}</p>}
            </Modal>
        </>
    )
}
