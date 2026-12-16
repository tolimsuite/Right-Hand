'use client'

import {useTranslation} from '@/locales'
import {CameraOutlined, LoadingOutlined} from '@ant-design/icons'
import {useEffect, useMemo, useRef, useState} from 'react'
import type {PrevizNode, PrevizScene} from '@/types/previz'
import {type FollowCameraSubject, followCameraSubjects} from '@/utils/previz/follow-camera'
import {CanvasTooltip} from '@/components/canvas/chrome/canvas-tooltip'
import {Choice} from './previz-controls'
import './previz-follow-camera-styles'

export function PrevizFollowCamera({
    scene,
    node,
    selectedObjectId,
    readOnly,
    onCreate
}: {
    scene: PrevizScene
    node: PrevizNode
    selectedObjectId?: string
    readOnly?: boolean
    onCreate: (subject: FollowCameraSubject, signal: AbortSignal, progress: (value: number) => void) => Promise<void>
}) {
    const translate = useTranslation()
    const catalog = useMemo(() => {
        try {
            return {...followCameraSubjects(scene, node, selectedObjectId), error: ''}
        } catch (cause) {
            return {
                items: [],
                suggested: '',
                error:
                    cause instanceof Error
                        ? cause.message
                        : translate('components.previz.previz.follow.camera.d9b960f8')
            }
        }
    }, [scene, node, selectedObjectId, translate])
    const [chosen, setChosen] = useState<string | null>(null)
    const subject = chosen ?? catalog.suggested
    const [progress, setProgress] = useState<number | null>(null)
    const [error, setError] = useState('')
    const operation = useRef<AbortController | null>(null)
    const mounted = useRef(true)
    useEffect(() => {
        mounted.current = true
        return () => {
            mounted.current = false
            operation.current?.abort()
        }
    }, [])
    const reason = readOnly
        ? translate('components.previz.previz.follow.camera.7e5b78fa')
        : catalog.error ||
          (!catalog.items.some((item) => item.key === subject)
              ? translate('components.previz.previz.follow.camera.adabe6f9')
              : scene.timeline.frameCount > 1800
                ? translate('components.previz.previz.follow.camera.71a4200f')
                : '')
    const create = async () => {
        if (operation.current || reason) return
        const controller = new AbortController()
        operation.current = controller
        setError('')
        setProgress(0)
        try {
            await onCreate(
                {
                    nodeId: node.id,
                    objectId: catalog.items.find((item) => item.key === subject)?.objectId
                },
                controller.signal,
                (value) => {
                    if (mounted.current && !controller.signal.aborted) setProgress(value)
                }
            )
        } catch (cause) {
            if (mounted.current && !controller.signal.aborted)
                setError(
                    cause instanceof Error
                        ? cause.message
                        : translate('components.previz.previz.follow.camera.b9ba2e57')
                )
        } finally {
            if (operation.current === controller) {
                operation.current = null
                if (mounted.current) setProgress(null)
            }
        }
    }
    return (
        <section className="pv-follow-camera" aria-label={translate('components.previz.previz.follow.camera.6c187de7')}>
            <Choice
                showLabel
                label={translate('components.previz.previz.follow.camera.daee34ce')}
                value={subject || '@choose'}
                disabled={progress !== null}
                items={[
                    ...(!subject
                        ? [
                              {
                                  key: '@choose',
                                  label: translate('components.previz.previz.follow.camera.bcf1069a')
                              }
                          ]
                        : []),
                    ...catalog.items
                ]}
                onChange={(value) => {
                    if (value !== '@choose') {
                        setChosen(value)
                        setError('')
                    }
                }}
            />
            <div className="pv-follow-camera__actions">
                <CanvasTooltip title={reason || translate('components.previz.previz.follow.camera.cb0f18ae')}>
                    <button
                        type="button"
                        className="pv-secondary pv-wide"
                        aria-label={translate('components.previz.previz.follow.camera.a2518eb9')}
                        aria-busy={progress !== null}
                        disabled={Boolean(reason) || progress !== null}
                        onClick={() => void create()}
                    >
                        {progress !== null ? <LoadingOutlined spin aria-hidden /> : <CameraOutlined aria-hidden />}
                        {progress !== null
                            ? translate('components.previz.previz.follow.camera.b522666e', {
                                  p0: Math.round(progress * 100) ?? ''
                              })
                            : translate('components.previz.previz.follow.camera.a2518eb9')}
                    </button>
                </CanvasTooltip>
                {progress !== null ? (
                    <button type="button" className="pv-secondary" onClick={() => operation.current?.abort()}>
                        {translate('components.previz.previz.follow.camera.000894d0')}
                    </button>
                ) : null}
            </div>
            <p className="pv-help">{translate('components.previz.previz.follow.camera.007ef447')}</p>
            {error || catalog.error ? (
                <p className="pv-follow-camera__error" role="alert">
                    {error || catalog.error}
                </p>
            ) : null}
        </section>
    )
}
