'use client'

import {useTranslation} from '@/locales'
import {useCallback, useEffect, useLayoutEffect, useRef, useState} from 'react'
import type {AssistantSessionSnapshot} from '@/types/assistant-api'
import type {AssistantRunBudgetPolicy} from '@/types/assistant-budget'
import type {AssistantSessionStore} from '@/utils/assistant/assistant-session-store'
import {assistantErrorMessage} from '@/utils/assistant/assistant-request-coordinator'

const flights = new WeakMap<AssistantSessionStore, Map<string, Promise<AssistantRunBudgetPolicy>>>()
const received = new WeakMap<AssistantRunBudgetPolicy, number>()
type ExpiryAttempt = {first: Promise<AssistantRunBudgetPolicy>; postExpiry?: Promise<AssistantRunBudgetPolicy>}
const expiryAttempts = new WeakMap<AssistantSessionStore, Map<string, ExpiryAttempt>>()
const started = new WeakMap<Promise<AssistantRunBudgetPolicy>, number>()
const readOrders = new WeakMap<Promise<AssistantRunBudgetPolicy>, number>()
const receivedOrders = new WeakMap<AssistantRunBudgetPolicy, number>()
let nextReadOrder = 0

function readBudget(store: AssistantSessionStore, runId: string): Promise<AssistantRunBudgetPolicy> {
    let reads = flights.get(store)
    if (!reads) {
        reads = new Map()
        flights.set(store, reads)
    }
    const pending = reads.get(runId)
    if (pending) return pending
    const startedAt = Date.now(),
        readOrder = ++nextReadOrder
    const request = Promise.resolve()
        .then(() => store.api.budgetDetail(runId))
        .then((value) => {
            received.set(value, startedAt)
            receivedOrders.set(value, readOrder)
            return value
        })
    started.set(request, startedAt)
    readOrders.set(request, readOrder)
    reads.set(runId, request)
    void request
        .finally(() => {
            if (reads.get(runId) === request) reads.delete(runId)
        })
        .catch(() => undefined)
    return request
}

function scope(snapshot: AssistantSessionSnapshot): string {
    return JSON.stringify([
        snapshot.sessionId,
        snapshot.revision,
        snapshot.lastEventSeq,
        snapshot.activeRun?.runId,
        snapshot.activeRun?.stateRevision
    ])
}

function budgetKey(sessionId: string, budget: AssistantRunBudgetPolicy): string {
    return JSON.stringify([
        sessionId,
        budget.runId,
        budget.policyRevision,
        budget.authorizationId,
        budget.authorizationRevision,
        budget.expiresAt
    ])
}

export function useAssistantBudgetExpiryRefresh(
    store: AssistantSessionStore,
    snapshot: AssistantSessionSnapshot,
    budget: AssistantRunBudgetPolicy | null,
    clock: number,
    busy: boolean,
    onBudget: (value: AssistantRunBudgetPolicy) => void
) {
    const translate = useTranslation()
    const [visible, setVisible] = useState(
        () => typeof document === 'undefined' || document.visibilityState === 'visible'
    )
    const [outcome, setOutcome] = useState<{
        scope: string
        budget: AssistantRunBudgetPolicy
        readOrder: number
        pending: boolean
        error: string | null
    } | null>(null)
    const current = useRef({store, snapshot, budget, busy, visible, onBudget})
    useLayoutEffect(() => {
        current.current = {store, snapshot, budget, busy, visible, onBudget}
    }, [store, snapshot, budget, busy, visible, onBudget])
    const lifetime = useRef(0)
    const joined = useRef(new Map<string, number>())
    useEffect(() => {
        lifetime.current += 1
        const update = () => setVisible(document.visibilityState === 'visible')
        document.addEventListener('visibilitychange', update)
        return () => {
            lifetime.current += 1
            document.removeEventListener('visibilitychange', update)
        }
    }, [store])
    const read = useCallback((runId: string) => readBudget(store, runId), [store])
    const renderedScope = scope(snapshot)
    useEffect(() => {
        const run = snapshot.activeRun,
            expiresAt = budget ? Date.parse(budget.expiresAt) : NaN
        if (
            !visible ||
            busy ||
            !run ||
            !budget ||
            budget.runId !== run.runId ||
            budget.runRevision !== run.stateRevision ||
            !Number.isFinite(expiresAt) ||
            expiresAt > clock ||
            budget.status === 'EXPIRED' ||
            (received.get(budget) ?? -Infinity) >= expiresAt
        )
            return
        const latest = store.getSnapshot().snapshot
        if (!latest || scope(latest) !== renderedScope) return
        const key = budgetKey(snapshot.sessionId, budget)
        const generation = lifetime.current
        const joinKey = JSON.stringify([key, renderedScope])
        if (joined.current.get(joinKey) === generation) return
        joined.current.set(joinKey, generation)
        let attempted = expiryAttempts.get(store)
        if (!attempted) {
            attempted = new Map()
            expiryAttempts.set(store, attempted)
        }
        let attempt = attempted.get(key)
        if (!attempt) {
            attempt = {first: read(run.runId)}
            attempted.set(key, attempt)
        }
        const request = attempt.postExpiry ?? attempt.first
        setOutcome({
            scope: renderedScope,
            budget,
            readOrder: readOrders.get(attempt.postExpiry ?? request)!,
            pending: true,
            error: null
        })
        const stillCurrent = () => {
            const value = current.current,
                authoritative = store.getSnapshot().snapshot
            return (
                lifetime.current === generation &&
                value.store === store &&
                scope(value.snapshot) === renderedScope &&
                !!authoritative &&
                scope(authoritative) === renderedScope &&
                !!value.budget &&
                budgetKey(value.snapshot.sessionId, value.budget) === key
            )
        }
        void request
            .then(async (value) => {
                if (!stillCurrent()) return
                if (
                    (started.get(request) ?? -Infinity) < expiresAt &&
                    value.status !== 'EXPIRED' &&
                    value.renewBlockReason === 'NOT_EXPIRED'
                ) {
                    if (
                        value.runId !== run.runId ||
                        value.runRevision !== run.stateRevision ||
                        budgetKey(snapshot.sessionId, value) !== key
                    )
                        throw new Error(
                            translate(
                                'components.supporting.hooks.assistant.use.assistant.budget.expiry.refresh.3411cd4b'
                            )
                        )
                    const live = current.current
                    if (!live.visible || live.busy || store.getSnapshot().busy || Date.now() < expiresAt) {
                        joined.current.delete(joinKey)
                        return
                    }
                    if (!attempt.postExpiry) attempt.postExpiry = read(run.runId)
                    value = await attempt.postExpiry
                    if (!stillCurrent()) return
                }
                if (
                    value.runId !== run.runId ||
                    value.runRevision !== run.stateRevision ||
                    value.policyRevision < budget.policyRevision
                )
                    throw new Error(
                        translate('components.supporting.hooks.assistant.use.assistant.budget.expiry.refresh.3411cd4b')
                    )
                current.current.onBudget(value)
                setOutcome({
                    scope: renderedScope,
                    budget,
                    readOrder: readOrders.get(attempt.postExpiry ?? request)!,
                    pending: false,
                    error: null
                })
            })
            .catch((cause) => {
                if (stillCurrent())
                    setOutcome({
                        scope: renderedScope,
                        budget: current.current.budget!,
                        readOrder: readOrders.get(attempt.postExpiry ?? request)!,
                        pending: false,
                        error: assistantErrorMessage(cause)
                    })
            })
            .finally(() => {
                if (lifetime.current === generation)
                    setOutcome((value) =>
                        value?.scope === renderedScope && value.pending ? {...value, pending: false} : value
                    )
            })
    }, [store, snapshot, budget, clock, busy, visible, read, renderedScope])
    const loading =
        outcome?.scope === renderedScope &&
        !!budget &&
        budgetKey(snapshot.sessionId, outcome.budget) === budgetKey(snapshot.sessionId, budget) &&
        outcome.pending
    const unverified =
        !!budget &&
        budget.runId === snapshot.activeRun?.runId &&
        budget.renewBlockReason === 'NOT_EXPIRED' &&
        Number.isFinite(Date.parse(budget.expiresAt)) &&
        Date.parse(budget.expiresAt) <= clock
    return {
        readBudget: read,
        loading,
        error:
            (outcome?.scope === renderedScope &&
            budget &&
            budgetKey(snapshot.sessionId, outcome.budget) === budgetKey(snapshot.sessionId, budget) &&
            (receivedOrders.get(budget) ?? 0) <= outcome.readOrder
                ? outcome.error
                : null) ||
            (!loading && unverified
                ? translate('components.supporting.hooks.assistant.use.assistant.budget.expiry.refresh.e126a513')
                : null)
    }
}
