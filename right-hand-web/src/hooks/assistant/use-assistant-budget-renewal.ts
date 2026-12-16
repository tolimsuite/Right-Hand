'use client'

import {useTranslation} from '@/locales'
import {useEffect, useRef, useState} from 'react'
import type {AssistantSessionSnapshot} from '@/types/assistant-api'
import type {AssistantRunBudgetInput, AssistantRunBudgetPolicy} from '@/types/assistant-budget'
import type {AssistantSessionStore} from '@/utils/assistant/assistant-session-store'
import {assistantCommandId, assistantErrorMessage} from '@/utils/assistant/assistant-request-coordinator'
import {
    assistantBudgetBeginRenewal,
    assistantBudgetCanRenew,
    assistantBudgetExpired,
    assistantBudgetRenewalAccepted,
    assistantBudgetSettleExplicitApproval,
    assistantBudgetSubmissionCurrent
} from '@/utils/assistant/assistant-budget-recovery'

export function useAssistantBudgetRenewal(
    snapshot: AssistantSessionSnapshot,
    budget: AssistantRunBudgetPolicy | null,
    store: AssistantSessionStore,
    blocked: boolean,
    onAccepted: () => void
) {
    const translate = useTranslation()
    const flight = useRef(false),
        settled = useRef('')
    const [renewing, setRenewing] = useState(false)
    const [renewalNotice, setNotice] = useState<string | null>(null)
    useEffect(() => {
        setNotice(null)
        settled.current = ''
    }, [snapshot.sessionId, snapshot.activeRun?.runId])
    useEffect(() => {
        const settle = () => {
            const current = store.getSnapshot().snapshot
            if (current?.sessionId !== snapshot.sessionId || current.activeRun?.runId !== snapshot.activeRun?.runId)
                return
            try {
                assistantBudgetSettleExplicitApproval(store, snapshot)
                if (assistantBudgetRenewalAccepted(store, snapshot)) {
                    const id = String(store.getSnapshot().lastCommandResult?.body.clientRequestId)
                    if (settled.current === id) return
                    settled.current = id
                    setNotice(
                        snapshot.activeRun?.status === 'PAUSED'
                            ? translate('components.supporting.hooks.assistant.use.assistant.budget.renewal.e7d27c7c')
                            : translate('components.supporting.hooks.assistant.use.assistant.budget.renewal.829f209e')
                    )
                    onAccepted()
                }
            } catch (cause) {
                setNotice(assistantErrorMessage(cause))
            }
        }
        settle()
        return store.subscribe(settle)
    }, [store, snapshot.sessionId, snapshot.activeRun?.runId, onAccepted])
    const revise = async (input: AssistantRunBudgetInput, renew = false) => {
        if (!budget || blocked || flight.current) return
        flight.current = true
        setRenewing(true)
        setNotice(null)
        try {
            if (!assistantBudgetSubmissionCurrent(snapshot, budget, store.getSnapshot()))
                throw new Error(
                    translate('components.supporting.hooks.assistant.use.assistant.budget.renewal.85b260b6')
                )
            const fresh = await store.api.budgetDetail(budget.runId)
            if (
                !assistantBudgetSubmissionCurrent(snapshot, budget, store.getSnapshot()) ||
                fresh.runId !== budget.runId ||
                fresh.authorizationId !== budget.authorizationId ||
                fresh.currencyUnit !== 'BALANCE' ||
                fresh.precisionScale !== 4 ||
                fresh.runRevision !== budget.runRevision ||
                fresh.policyRevision !== budget.policyRevision ||
                fresh.authorizationRevision !== budget.authorizationRevision ||
                fresh.scopeState !== budget.scopeState ||
                fresh.availableRunBudgetScope?.scopeDigest !== input.scopeDigest
            )
                throw new Error(
                    translate('components.supporting.hooks.assistant.use.assistant.budget.renewal.2ed0f3f1')
                )
            if (assistantBudgetExpired(fresh) !== renew)
                throw new Error(
                    translate('components.supporting.hooks.assistant.use.assistant.budget.renewal.7dfd4b06')
                )
            if (renew && !assistantBudgetCanRenew(fresh))
                throw new Error(
                    translate('components.supporting.hooks.assistant.use.assistant.budget.renewal.04aef0bf')
                )
            const body = {
                runId: budget.runId,
                expectedRunRevision: budget.runRevision,
                expectedPolicyRevision: budget.policyRevision,
                expectedAuthorizationRevision: budget.authorizationRevision,
                clientRequestId: assistantCommandId(),
                runBudget: input,
                ...(renew ? {renewExpired: true} : {})
            }
            if (renew) assistantBudgetBeginRenewal(store, snapshot, body)
            const success = await store.execute('reviseBudget', body)
            if (success && !renew) onAccepted()
        } catch (cause) {
            setNotice(assistantErrorMessage(cause))
        } finally {
            flight.current = false
            setRenewing(false)
        }
    }
    return {revise, renewing, renewalNotice}
}
