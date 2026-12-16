'use client'

import {useTranslation} from '@/locales'
import {useCallback, useEffect, useLayoutEffect, useRef, useState} from 'react'
import type {CanvasNode, ComposerRef} from '@/types'
import type {CanvasProjectWorkspaceRuntime} from './use-canvas-project-workspace'
import {useUiStore} from '@/stores/canvas/ui'
import {useCanvasGatewayIdentity} from './use-canvas-gateway-identity'
import {CANVAS_QUOTE_TIMEOUT_MS, canvasQuoteIdentity} from '@/utils/canvas/canvas-quote'
import {nodeToComposerRef} from '@/utils/studio/reference-picker'
import {canvasErrorMessage} from '@/utils/canvas/canvas-error-message'

function inputSignature(node: CanvasNode, nodes: CanvasNode[]) {
    return JSON.stringify([
        node.data.kind,
        node.data.mediaUrl,
        node.data.imageDescribe,
        node.data.composerRefs,
        (node.data.composerRefs ?? [])
            .flatMap((ref) => (ref.nodeId ? [ref.nodeId] : []))
            .concat(node.data.imageDescribe ? [node.data.imageDescribe.sourceNodeId] : [])
            .map((id) => {
                const source = nodes.find((item) => item.id === id)
                return [id, source?.data.kind, source?.data.mediaUrl, source?.data.documentContent, source?.data.prompt]
            })
    ])
}

export function useCanvasQuoteReferencePreparation(
    node: CanvasNode,
    runtime: CanvasProjectWorkspaceRuntime | null,
    options?: {
        onlySelf?: boolean
        ownerNodeId?: string
        auto?: boolean
    }
) {
    const translate = useTranslation()
    const {identity, connected} = useCanvasGatewayIdentity()
    const scopeKey = useUiStore((state) => state.scopeKey)
    const ownerNodeId = options?.ownerNodeId ?? node.id
    const key = JSON.stringify([identity, scopeKey, node.id, ownerNodeId, Boolean(options?.onlySelf)])
    const active = useRef(key)
    active.current = key
    const owner = useRef<{key: string; active: boolean; isCurrent?: () => boolean} | null>(null)
    const [state, setState] = useState({key: '', signature: '', busy: false, error: '', revision: 0})
    useEffect(
        () => () => {
            if (owner.current?.key === key) owner.current.active = false
        },
        [key]
    )
    const prepare = useCallback(async () => {
        if (!runtime || !connected || !runtime.canEdit || !runtime.canMutate || owner.current?.isCurrent?.()) return
        const store = useUiStore.getState()
        const original = store.nodes.find((item) => item.id === node.id)
        if (!original) return
        let signature = inputSignature(original, store.nodes)
        if (owner.current) owner.current.active = false
        const token: NonNullable<typeof owner.current> = {key, active: true}
        owner.current = token
        const isCurrent = () => {
            const latest = useUiStore.getState(),
                target = latest.nodes.find((item) => item.id === node.id)
            return (
                token.active &&
                active.current === key &&
                canvasQuoteIdentity() === identity &&
                latest.scopeKey === scopeKey &&
                latest.activeNodeId === ownerNodeId &&
                Boolean(target && inputSignature(target, latest.nodes) === signature)
            )
        }
        token.isCurrent = isCurrent
        setState((current) => ({key, signature, busy: true, error: '', revision: current.revision}))
        let timer: ReturnType<typeof setTimeout> | undefined
        const deadline = new Promise<never>((_, reject) => {
            timer = setTimeout(() => {
                token.active = false
                reject(
                    new Error(
                        translate('components.supporting.hooks.studio.use.canvas.quote.reference.preparation.4b0f4e85')
                    )
                )
            }, CANVAS_QUOTE_TIMEOUT_MS)
        })
        try {
            const work = async () => {
                const refs: ComposerRef[] = []
                if ((original.data.kind === 'image' || options?.onlySelf) && original.data.mediaUrl)
                    refs.push(nodeToComposerRef(original))
                if (!options?.onlySelf && original.data.imageDescribe) {
                    const source = store.nodes.find((item) => item.id === original.data.imageDescribe?.sourceNodeId)
                    if (!source)
                        throw new Error(
                            translate(
                                'components.supporting.hooks.studio.use.canvas.quote.reference.preparation.3aa72eb6'
                            )
                        )
                    refs.push(nodeToComposerRef(source))
                }
                refs.push(
                    ...(options?.onlySelf || original.data.imageDescribe
                        ? []
                        : (original.data.composerRefs ?? [])
                    ).filter((ref) =>
                        original.data.kind === 'image'
                            ? ref.mediaKind === 'image'
                            : original.data.kind === 'video'
                              ? ['image', 'video', 'audio'].includes(ref.mediaKind)
                              : !(ref.nodeId && ref.mediaKind === 'text')
                    )
                )
                const prepared = new Map<
                    string,
                    Awaited<ReturnType<CanvasProjectWorkspaceRuntime['resolveResourceReference']>>
                >()
                for (const ref of refs) {
                    if (!isCurrent())
                        throw new Error(
                            translate(
                                'components.supporting.hooks.studio.use.canvas.quote.reference.preparation.6d9df9a0'
                            )
                        )
                    const sourceKey = JSON.stringify([
                        ref.kind,
                        ref.nodeId,
                        ref.assetId,
                        ref.personalAudioAssetId,
                        ref.mediaKind
                    ])
                    const resource =
                        prepared.get(sourceKey) ?? (await runtime.resolveResourceReference(ref, {isCurrent}))
                    prepared.set(sourceKey, resource)
                }
                if (!isCurrent())
                    throw new Error(
                        translate('components.supporting.hooks.studio.use.canvas.quote.reference.preparation.6d9df9a0')
                    )
                const target = useUiStore.getState().nodes.find((item) => item.id === node.id)!
                const references = target.data.composerRefs?.map((ref) => {
                    const resource = prepared.get(
                        JSON.stringify([ref.kind, ref.nodeId, ref.assetId, ref.personalAudioAssetId, ref.mediaKind])
                    )
                    return resource
                        ? {
                              ...ref,
                              assetId: String(resource.resourceId),
                              previewUrl: resource.resourceUrl,
                              kind: ref.kind === 'asset' || ref.kind === 'library' ? ('upload' as const) : ref.kind
                          }
                        : ref
                })
                useUiStore.getState().updateNodeData(node.id, {
                    composerRefs: references,
                    canvasResourceIds: [
                        ...new Set([
                            ...(target.data.canvasResourceIds ?? []),
                            ...[...prepared.values()].map((resource) => String(resource.resourceId))
                        ])
                    ]
                })
                const updated = useUiStore.getState()
                signature = inputSignature(
                    updated.nodes.find((item) => item.id === node.id)!,
                    updated.nodes
                )
                if (!isCurrent())
                    throw new Error(
                        translate('components.supporting.hooks.studio.use.canvas.quote.reference.preparation.6d9df9a0')
                    )
                await runtime.saveNow()
                if (!isCurrent())
                    throw new Error(
                        translate('components.supporting.hooks.studio.use.canvas.quote.reference.preparation.6d9df9a0')
                    )
            }
            await Promise.race([work(), deadline])
            if (isCurrent()) {
                setState((current) => ({key, signature, busy: false, error: '', revision: current.revision + 1}))
            }
        } catch (error) {
            if (owner.current === token && active.current === key && canvasQuoteIdentity() === identity) {
                setState((current) => ({
                    key,
                    signature,
                    busy: false,
                    error: canvasErrorMessage(
                        error,
                        translate('components.supporting.hooks.studio.use.canvas.quote.reference.preparation.da60ef86')
                    ),
                    revision: current.revision
                }))
            }
        } finally {
            clearTimeout(timer)
            token.active = false
            if (owner.current === token) owner.current = null
        }
    }, [connected, identity, key, node.id, options?.onlySelf, ownerNodeId, runtime, scopeKey, translate])
    const latest = useUiStore.getState()
    const target = latest.nodes.find((item) => item.id === node.id)
    const sameInput = state.key === key && Boolean(target && inputSignature(target, latest.nodes) === state.signature)
    const automaticKey = key + inputSignature(node, latest.nodes)
    const automaticAttempt = useRef('')
    const prepareRef = useRef(prepare)
    useLayoutEffect(() => {
        prepareRef.current = prepare
    }, [prepare])
    const automaticallyPrepare = Boolean(
        options?.auto &&
        connected &&
        runtime?.canEdit &&
        runtime.canMutate &&
        target &&
        latest.activeNodeId === ownerNodeId
    )
    useEffect(() => {
        if (!automaticallyPrepare || automaticAttempt.current === automaticKey) return
        automaticAttempt.current = automaticKey
        void prepareRef.current()
    }, [automaticallyPrepare, automaticKey])
    return {
        prepare,
        busy: state.key === key && state.busy && Boolean(owner.current?.isCurrent?.()),
        error: sameInput ? state.error : '',
        revision: state.key === key ? state.revision : 0
    }
}
