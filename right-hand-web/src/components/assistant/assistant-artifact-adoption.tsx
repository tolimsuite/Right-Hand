'use client'

import {useTranslation} from '@/locales'
import {useCallback, useEffect, useRef, useState} from 'react'
import {Button, Modal} from 'antd'
import type {
    AssistantAdoptionAdapter,
    AssistantAdoptionTarget,
    AssistantArtifactDetail
} from '@/types/assistant-artifact'
import type {AssistantSessionStore} from '@/utils/assistant/assistant-session-store'
import {
    assistantCommandId,
    assistantDigest,
    assistantErrorMessage
} from '@/utils/assistant/assistant-request-coordinator'
import {isAssistantAdoptionActionLabel} from '@/utils/assistant/assistant-compatibility'

export function AssistantArtifactAdoption({
    artifact,
    store,
    adapter,
    complete
}: {
    artifact: AssistantArtifactDetail
    store: AssistantSessionStore
    adapter: AssistantAdoptionAdapter
    complete: boolean
}) {
    const translate = useTranslation()
    const actionLabel = (target: AssistantAdoptionTarget) =>
        isAssistantAdoptionActionLabel(target.displayName)
            ? target.displayName
            : translate('components.assistant.assistant.artifact.adoption.actionLabel', {p0: target.displayName})
    const [targets, setTargets] = useState<AssistantAdoptionTarget[]>([])
    const [error, setError] = useState<string | null>(null)
    const [busy, setBusy] = useState(false)
    const [reload, setReload] = useState(0)
    const alive = useRef(true)
    const locked = useRef(false)
    const releaseLease = useRef<(() => Promise<void>) | undefined>(undefined)
    const release = useCallback(async () => {
        const fn = releaseLease.current
        releaseLease.current = undefined
        await fn?.().catch(() => undefined)
    }, [])
    const sessionId = store.getSnapshot().snapshot?.sessionId
    const contextKey = assistantDigest(adapter.capabilityContext?.() || {})
    useEffect(() => {
        alive.current = true
        if (!sessionId) return
        let active = true
        void store.api
            .adoptionCapabilities(sessionId, artifact.artifactId, JSON.parse(contextKey))
            .then((value) => {
                if (!active) return
                if (value.artifactId !== artifact.artifactId)
                    throw new Error(translate('components.assistant.assistant.artifact.adoption.4c5e5ea6'))
                setTargets(value.targets)
                setError(null)
            })
            .catch((cause) => {
                if (active) setError(assistantErrorMessage(cause))
            })
        return () => {
            active = false
            alive.current = false
            void release()
        }
    }, [store, sessionId, artifact.artifactId, reload, adapter, release, contextKey])
    const begin = async (target: AssistantAdoptionTarget) => {
        if (
            !sessionId ||
            locked.current ||
            !complete ||
            !store.getSnapshot().writable ||
            store.getSnapshot().busy ||
            store.getSnapshot().pendingCommand
        )
            return
        locked.current = true
        setBusy(true)
        setError(null)
        try {
            const prepared = await adapter.prepare(target)
            if (!alive.current) {
                await prepared.release?.()
                return
            }
            releaseLease.current = prepared.release
            const fresh = await store.api.adoptionCapabilities(
                sessionId,
                artifact.artifactId,
                adapter.capabilityContext?.()
            )
            if (!alive.current || store.getSnapshot().snapshot?.sessionId !== sessionId) {
                await release()
                return
            }
            prepared.assertUnchanged()
            const current = fresh.targets.find(
                (item) => item.targetKind === target.targetKind && item.targetObjectId === target.targetObjectId
            )
            if (
                fresh.artifactId !== artifact.artifactId ||
                !current?.allowed ||
                !current.currentTargetRevision ||
                !adapter.supports(current)
            )
                throw new Error(translate('components.assistant.assistant.artifact.adoption.9edf30d7'))
            if (prepared.targetRevision && current.currentTargetRevision !== prepared.targetRevision)
                throw new Error(translate('components.assistant.assistant.artifact.adoption.25dcdd97'))
            setTargets(fresh.targets)
            Modal.confirm({
                title: translate('components.assistant.assistant.artifact.adoption.confirmTitle', {
                    p0: actionLabel(current)
                }),
                content: translate('components.assistant.assistant.artifact.adoption.b3b5578c'),
                okText: translate('components.assistant.assistant.artifact.adoption.89291474'),
                cancelText: translate('components.assistant.assistant.artifact.adoption.000894d0'),
                onCancel: release,
                onOk: async () => {
                    try {
                        if (!alive.current || store.getSnapshot().snapshot?.sessionId !== sessionId)
                            throw new Error(translate('components.assistant.assistant.artifact.adoption.49ca5a4d'))
                        prepared.assertUnchanged()
                        const accepted = await store.execute('adopt', {
                            ...prepared.context,
                            sessionId,
                            artifactId: artifact.artifactId,
                            contentHash: artifact.contentHash,
                            targetKind: current.targetKind,
                            targetObjectId: current.targetObjectId,
                            expectedTargetRevision: current.currentTargetRevision,
                            clientRequestId: assistantCommandId()
                        })
                        if (!accepted && alive.current)
                            setError(
                                store.getSnapshot().error ||
                                    translate('components.assistant.assistant.artifact.adoption.4296f89b')
                            )
                        if (alive.current) setReload((value) => value + 1)
                    } catch (cause) {
                        if (alive.current) setError(assistantErrorMessage(cause))
                    } finally {
                        await release()
                    }
                }
            })
        } catch (cause) {
            await release()
            if (alive.current) setError(assistantErrorMessage(cause))
        } finally {
            locked.current = false
            if (alive.current) setBusy(false)
        }
    }
    const pending = store.getSnapshot().pendingCommand
    const available = targets.filter((target) => adapter.supports(target))
    if (!available.length && !error && pending?.action !== 'adopt') return null
    return (
        <section
            className="flex flex-col gap-2"
            aria-label={translate('components.assistant.assistant.artifact.adoption.c6fc1833')}
        >
            <h3 className="text-sm font-medium">
                {translate('components.assistant.assistant.artifact.adoption.69f38071')}
            </h3>
            {available.map((target) => (
                <Button
                    key={target.targetKind + ':' + target.targetObjectId}
                    disabled={
                        !target.allowed ||
                        !complete ||
                        busy ||
                        !store.getSnapshot().writable ||
                        store.getSnapshot().busy ||
                        !!pending
                    }
                    loading={busy}
                    onClick={() => void begin(target)}
                >
                    {actionLabel(target)}
                </Button>
            ))}
            {available.some((target) => !target.allowed) ? (
                <p className="text-xs">
                    {available.some((target) => target.reasonCode === 'SCRIPT_CONTENT_TOO_LARGE')
                        ? translate('components.assistant.assistant.artifact.adoption.e529cc80')
                        : translate('components.assistant.assistant.artifact.adoption.37e93ef4')}
                </p>
            ) : null}
            {!complete && available.length ? (
                <p className="text-xs">{translate('components.assistant.assistant.artifact.adoption.7a6bdaa2')}</p>
            ) : null}
            {pending?.action === 'adopt' ? (
                <>
                    <p className="text-xs">{translate('components.assistant.assistant.artifact.adoption.31f89988')}</p>
                    <Button
                        disabled={!store.getSnapshot().writable || store.getSnapshot().busy}
                        onClick={() => void store.retryPending()}
                    >
                        {translate('components.assistant.assistant.artifact.adoption.2c4f9f93')}
                    </Button>
                </>
            ) : null}
            {error ? (
                <p role="alert" className="text-xs">
                    {error}
                </p>
            ) : null}
        </section>
    )
}
