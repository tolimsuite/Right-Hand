'use client'

import {useTranslation} from '@/locales'
import {useRef, useState} from 'react'
import {SwapOutlined} from '@ant-design/icons'
import {message} from 'antd'
import type {NodeData} from '@/types'
import {useUiStore} from '@/stores/canvas/ui'
import {useCanvasProjectRuntime} from '@/components/studio/free/canvas-project-runtime-context'
import {apiErrorMessage} from '@/utils/api-error'
import {isMaterialNodeKind} from '@/utils/studio/node-kind'
import {resolveCatalogMaterial} from '@/utils/studio/material-library'
import {CanvasTooltip} from '../chrome/canvas-tooltip'
import {MaterialLibraryModal, type MaterialPick} from '../chrome/material-library-modal'

export function StyleLibraryNodePreview({
    nodeId,
    data,
    canReplace = true,
    onIntrinsicSize
}: {
    nodeId: string
    data: NodeData
    canReplace?: boolean
    onIntrinsicSize?: (width: number, height: number) => void
}) {
    const translate = useTranslation()
    const runtime = useCanvasProjectRuntime()
    const [pickerOpen, setPickerOpen] = useState(false)
    const [replacing, setReplacing] = useState(false)
    const [failedUrl, setFailedUrl] = useState<string>()
    const inFlight = useRef(false)
    const kind = data.kind
    if (!isMaterialNodeKind(kind)) return null

    const replaceLabel =
        kind === 'style_library'
            ? translate('components.canvas.node.style.library.node.preview.2c7da99a')
            : translate('components.canvas.node.style.library.node.preview.b0f22ad1')
    const pending = replacing || data.status === 'queued'
    const replace = async (pick: MaterialPick) => {
        if (pick.kind !== 'node' || pick.nodeKind !== kind || inFlight.current || (runtime && !runtime.canMutate))
            return
        const state = useUiStore.getState()
        const before = state.nodes.find((node) => node.id === nodeId)?.data
        if (!before || before.kind !== kind) return
        const isCurrent = () => {
            const current = useUiStore.getState()
            const target = current.nodes.find((node) => node.id === nodeId)?.data
            return (
                current.scopeKey === state.scopeKey &&
                target?.kind === kind &&
                target.mediaUrl === before.mediaUrl &&
                target.canvasPrimaryResourceId === before.canvasPrimaryResourceId &&
                target.generationOptions?.styleId === before.generationOptions?.styleId
            )
        }
        inFlight.current = true
        setReplacing(true)
        try {
            const patch = runtime
                ? await resolveCatalogMaterial(pick, runtime.resolveResourceReference, isCurrent)
                : {...pick.data, errorMessage: undefined}
            if (isCurrent()) useUiStore.getState().updateNodeData(nodeId, patch, true)
        } catch (error) {
            if (isCurrent())
                message.error(
                    apiErrorMessage(error, translate('components.canvas.node.style.library.node.preview.53863ba1'))
                )
        } finally {
            inFlight.current = false
            setReplacing(false)
        }
    }

    return (
        <div className="image-node-preview style-library-preview">
            {data.mediaUrl && data.mediaUrl !== failedUrl ? (
                <img
                    data-source-image="true"
                    src={data.mediaUrl}
                    alt={data.title}
                    draggable={false}
                    onError={() => setFailedUrl(data.mediaUrl)}
                    onLoad={(event) =>
                        onIntrinsicSize?.(event.currentTarget.naturalWidth, event.currentTarget.naturalHeight)
                    }
                />
            ) : (
                <p className="style-library-preview__empty">
                    {translate('components.canvas.node.style.library.node.preview.2c23ea78')}
                </p>
            )}
            {pending || data.errorMessage ? (
                <p className="style-library-preview__status" role="status">
                    {pending
                        ? translate('components.canvas.node.style.library.node.preview.7b9d12a0')
                        : data.errorMessage}
                </p>
            ) : null}
            {canReplace ? (
                <CanvasTooltip
                    title={
                        pending ? translate('components.canvas.node.style.library.node.preview.a75ec38e') : replaceLabel
                    }
                >
                    <button
                        type="button"
                        className="style-library-preview__replace nodrag nopan"
                        aria-label={replaceLabel}
                        aria-disabled={pending}
                        onPointerDown={(event) => event.stopPropagation()}
                        onClick={(event) => {
                            event.stopPropagation()
                            if (!pending) setPickerOpen(true)
                        }}
                    >
                        <SwapOutlined />
                    </button>
                </CanvasTooltip>
            ) : null}
            {pickerOpen && canReplace ? (
                <MaterialLibraryModal
                    open
                    replacementKind={kind}
                    onPick={(pick) => void replace(pick)}
                    onOpenChange={setPickerOpen}
                />
            ) : null}
        </div>
    )
}
