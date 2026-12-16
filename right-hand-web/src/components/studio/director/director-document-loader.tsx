'use client'

import {useTranslation} from '@/locales'
import {type ReactNode, useEffect, useRef, useState} from 'react'
import {Alert, message, Modal, Radio, Spin} from 'antd'
import type {DirectorSceneData} from '@/types'
import {useUiStore as useStudioUiStore} from '@/stores/canvas/ui'
import {useCanvasProjectRuntime} from '@/components/studio/free/canvas-project-runtime-context'
import {
    readThreePrevizLocal,
    type ThreePrevizLocalRecord,
    threePrevizStorageKey
} from '@/utils/studio/three-previz-storage'
import {resolveThreePrevizRecovery} from '@/utils/studio/three-previz-recovery'

export interface DirectorLoadedDocument {
    key: string
    owner: string
    revision: number
    canvasBase?: string
    recovered?: DirectorSceneData
}

export function DirectorDocumentLoader({
    nodeId,
    children
}: {
    nodeId: string
    children: (document: DirectorLoadedDocument) => ReactNode
}) {
    const translate = useTranslation()
    const runtime = useCanvasProjectRuntime()
    const scope = useStudioUiStore((state) => state.scopeKey)
    const hydrated = useStudioUiStore((state) => state.hydrated)
    const node = useStudioUiStore((state) => state.nodes.find((node) => node.id === nodeId))
    const sceneId = node?.data.directorSceneId
    const source = useStudioUiStore((state) => (sceneId ? state.directorScenes[sceneId] : undefined))
    const owner = 'local-workspace'
    const key = owner && scope && sceneId ? threePrevizStorageKey(owner, scope, sceneId) : ''
    const sourceRef = useRef(source)
    sourceRef.current = source
    const [loaded, setLoaded] = useState<
        {
            key: string
            record?: ThreePrevizLocalRecord
        } & Awaited<ReturnType<typeof resolveThreePrevizRecovery>>
    >()
    const [choice, setChoice] = useState<'local' | 'canvas'>('local')
    const [error, setError] = useState('')
    const [retry, setRetry] = useState(0)
    useEffect(() => {
        if (!key) return
        let current = true
        setError('')
        setChoice('local')
        void readThreePrevizLocal(key)
            .then(async (record) => {
                const decision = await resolveThreePrevizRecovery(record, sourceRef.current)
                if (current) setLoaded({key, record, ...decision})
            })
            .catch((error) => {
                if (current)
                    setError(
                        error instanceof Error
                            ? error.message
                            : translate('components.studio.director.director.document.loader.5bfe8829')
                    )
            })
        return () => {
            current = false
        }
    }, [key, retry])
    const close = () => useStudioUiStore.getState().closeDirector()
    const active = loaded?.key === key ? loaded : undefined
    const missing =
        hydrated && Boolean(node) && (!sceneId || Boolean(runtime?.project && active && !source && !active.recovered))
    useEffect(() => {
        if (!missing) return
        const current = useStudioUiStore.getState()
        if (current.scopeKey !== scope || current.directorOpenNodeId !== nodeId) return
        if (sceneId && current.directorScenes[sceneId]) return
        current.closeDirector()
        void message.warning({
            key: 'director-missing-scene',
            content: translate('components.studio.director.director.document.loader.aef72312')
        })
    }, [missing, nodeId, sceneId, scope])
    if (missing) return null
    if (error)
        return (
            <div className="director-stage">
                <Modal
                    open
                    centered
                    title={translate('components.studio.director.director.document.loader.9ea1d93e')}
                    getContainer={false}
                    onCancel={close}
                    cancelText={translate('components.studio.director.director.document.loader.9b274b26')}
                    okText={translate('components.studio.director.director.document.loader.6da6187b')}
                    onOk={() => setRetry((value) => value + 1)}
                >
                    <Alert type="error" showIcon message={error} />
                </Modal>
            </div>
        )
    if (!key || !active)
        return (
            <div className="director-stage director-document-state" role="status">
                <Spin />
                <p>{translate('components.studio.director.director.document.loader.9f06aea2')}</p>
            </div>
        )
    if (active.conflict && active.record)
        return (
            <div className="director-stage">
                <Modal
                    open
                    centered
                    title={translate('components.studio.director.director.document.loader.610ef210')}
                    width={480}
                    getContainer={false}
                    onCancel={close}
                    cancelText={translate('components.studio.director.director.document.loader.9b274b26')}
                    okText={translate('components.studio.director.director.document.loader.163d0d0c')}
                    onOk={() => {
                        const recovered = choice === 'canvas' ? active.canvasWithModeling : active.record?.scene
                        if (recovered) setLoaded({...active, recovered, conflict: false})
                    }}
                >
                    <p className="director-recovery-intro">
                        {translate('components.studio.director.director.document.loader.f3b370c0', {
                            p0: active.record.savedAt.replace('T', ' ').slice(0, 19) ?? ''
                        })}
                    </p>
                    <Radio.Group
                        className="director-recovery-options"
                        aria-label={translate('components.studio.director.director.document.loader.35fcffe1')}
                        value={choice}
                        onChange={(event) => setChoice(event.target.value)}
                    >
                        <Radio value="local">
                            <strong>{translate('components.studio.director.director.document.loader.e25accf3')}</strong>
                            <small>{translate('components.studio.director.director.document.loader.2a3bb6ec')}</small>
                        </Radio>
                        {active.canvasWithModeling ? (
                            <Radio value="canvas">
                                <strong>
                                    {translate('components.studio.director.director.document.loader.e50cf199')}
                                </strong>
                                <small>
                                    {source?.modeling
                                        ? translate('components.studio.director.director.document.loader.adcb4be7')
                                        : translate('components.studio.director.director.document.loader.bd50b53d')}
                                </small>
                            </Radio>
                        ) : null}
                    </Radio.Group>
                </Modal>
            </div>
        )
    return children({
        key,
        owner,
        revision: active.record?.revision ?? 0,
        canvasBase: active.canvasBase,
        recovered: active.recovered
    })
}
