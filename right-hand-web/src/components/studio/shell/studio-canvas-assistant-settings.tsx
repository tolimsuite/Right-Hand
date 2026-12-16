'use client'

import {useTranslation} from '@/locales'
import {useContext, useEffect, useState} from 'react'
import {Button, Input, Modal, Segmented} from 'antd'
import {useAssistantBudgetRenewal} from '@/hooks/assistant/use-assistant-budget-renewal'
import type {AssistantSessionSnapshot} from '@/types/assistant-api'
import type {AssistantRunBudgetPolicy, CanvasBudget} from '@/types/assistant-budget'
import {assistantBudgetUnits} from '@/utils/assistant/assistant-budget'
import {
    assistantBudgetCanRenew,
    assistantBudgetExpired,
    assistantBudgetRenewalBlockReason
} from '@/utils/assistant/assistant-budget-recovery'
import {assistantErrorCode, assistantErrorMessage} from '@/utils/assistant/assistant-request-coordinator'
import type {AssistantSessionStore} from '@/utils/assistant/assistant-session-store'
import {StudioCanvasAssistantBudget} from './studio-canvas-assistant-budget'
import {StudioWorkspaceModalProvider} from './studio-workspace-modal-provider'
import {
    OverlayActiveContext as StudioOverlayActiveContext,
    useEscapeLayer as useStudioEscapeLayer
} from '@/hooks/studio/use-escape-layer'
import './studio-canvas-assistant-settings-styles'

function isHistoricalRun(status?: string) {
    return status != null && ['SUCCEEDED', 'COMPLETED', 'FAILED', 'STOPPED', 'CANCELLED'].includes(status)
}

type SettingsProps = {
    open: boolean
    onClose: () => void
    snapshot?: AssistantSessionSnapshot | null
    store: AssistantSessionStore
    busy: boolean
    budgetKey?: string | null
    budget?: CanvasBudget
    onSave: (value?: CanvasBudget) => void
}

export function StudioCanvasAssistantSettingsDialog({open, ...props}: SettingsProps) {
    const translate = useTranslation()
    const active = useContext(StudioOverlayActiveContext)
    useStudioEscapeLayer(open && active, props.onClose)
    useEffect(() => {
        if (open && !active) props.onClose()
    }, [active, open, props.onClose])
    return (
        <StudioWorkspaceModalProvider rootClassName="create-flow-modal canvas-assistant-settings">
            <Modal
                title={translate('components.studio.shell.studio.canvas.assistant.settings.8f656c6b')}
                open={open && active}
                onCancel={props.onClose}
                footer={null}
                width={520}
                destroyOnHidden
            >
                <CanvasAssistantSettingsSections {...props} />
            </Modal>
        </StudioWorkspaceModalProvider>
    )
}

function CanvasAssistantSettingsSections({
    onClose,
    snapshot,
    store,
    busy,
    budgetKey,
    budget,
    onSave
}: Omit<SettingsProps, 'open'>) {
    const translate = useTranslation()
    const [section, setSection] = useState<'run' | 'defaults'>(() =>
        snapshot?.activeRun && !isHistoricalRun(snapshot.activeRun.status) ? 'run' : 'defaults'
    )
    const hasRun = Boolean(snapshot?.activeRun)
    const visibleSection = !hasRun ? 'defaults' : !budgetKey ? 'run' : section
    return (
        <>
            {hasRun && budgetKey ? (
                <Segmented
                    block
                    value={visibleSection}
                    aria-label={translate('components.studio.shell.studio.canvas.assistant.settings.3c670156')}
                    options={[
                        {
                            label: translate('components.studio.shell.studio.canvas.assistant.settings.8629bde9'),
                            value: 'run'
                        },
                        {
                            label: translate('components.studio.shell.studio.canvas.assistant.settings.70fe43fa'),
                            value: 'defaults'
                        }
                    ]}
                    onChange={setSection}
                />
            ) : null}
            {snapshot?.activeRun ? (
                <section hidden={visibleSection !== 'run'} className="canvas-assistant-settings__section">
                    <StudioCanvasAssistantSettings
                        key={snapshot.sessionId}
                        snapshot={snapshot}
                        store={store}
                        busy={busy}
                    />
                </section>
            ) : null}
            <section hidden={visibleSection !== 'defaults'} className="canvas-assistant-settings__section">
                {budgetKey ? (
                    <StudioCanvasBudgetDefaults key={budgetKey} budget={budget} onSave={onSave} onClose={onClose} />
                ) : (
                    <p role="status">
                        {translate('components.studio.shell.studio.canvas.assistant.settings.0aa20154')}
                    </p>
                )}
            </section>
        </>
    )
}

export function StudioCanvasBudgetDefaults({
    budget,
    onSave,
    onClose
}: {
    budget?: CanvasBudget
    onSave: (value?: CanvasBudget) => void
    onClose?: () => void
}) {
    const translate = useTranslation()
    const [total, setTotal] = useState(budget?.absoluteMaxCharge ?? '')
    const [perCall, setPerCall] = useState(budget?.perCallMaxCharge ?? '')
    const [feedback, setFeedback] = useState<{error: boolean; text: string}>()
    const save = (value?: CanvasBudget) => {
        try {
            onSave(value)
            if (!value) {
                setTotal('')
                setPerCall('')
            }
            setFeedback({
                error: false,
                text: value
                    ? translate('components.studio.shell.studio.canvas.assistant.settings.821da184')
                    : translate('components.studio.shell.studio.canvas.assistant.settings.74aa3c87')
            })
        } catch (cause) {
            setFeedback({error: true, text: assistantErrorMessage(cause)})
        }
    }
    return (
        <form
            className="canvas-assistant-budget-defaults"
            onSubmit={(event) => {
                event.preventDefault()
                const absoluteMaxCharge = total.trim(),
                    perCallMaxCharge = perCall.trim()
                const totalUnits = assistantBudgetUnits(absoluteMaxCharge),
                    callUnits = assistantBudgetUnits(perCallMaxCharge)
                if (totalUnits === null || callUnits === null || callUnits > totalUnits) {
                    setFeedback({
                        error: true,
                        text: translate('components.studio.shell.studio.canvas.assistant.settings.456215ec')
                    })
                    return
                }
                save({absoluteMaxCharge, perCallMaxCharge})
            }}
        >
            <p className="canvas-assistant-settings__description">
                {translate('components.studio.shell.studio.canvas.assistant.settings.14ad6418')}
            </p>
            <div className="canvas-assistant-settings__fields">
                <label>
                    {translate('components.studio.shell.studio.canvas.assistant.settings.abe0c94e')}
                    <Input
                        inputMode="decimal"
                        suffix={translate('components.studio.shell.studio.canvas.assistant.settings.26750350')}
                        status={feedback?.error ? 'error' : undefined}
                        value={total}
                        onChange={(event) => {
                            setTotal(event.target.value)
                            setFeedback(undefined)
                        }}
                    />
                </label>
                <label>
                    {translate('components.studio.shell.studio.canvas.assistant.settings.8de3afe5')}
                    <Input
                        inputMode="decimal"
                        suffix={translate('components.studio.shell.studio.canvas.assistant.settings.26750350')}
                        status={feedback?.error ? 'error' : undefined}
                        value={perCall}
                        onChange={(event) => {
                            setPerCall(event.target.value)
                            setFeedback(undefined)
                        }}
                    />
                </label>
            </div>
            {feedback ? (
                <p className="canvas-assistant-settings__feedback" role={feedback.error ? 'alert' : 'status'}>
                    {feedback.text}
                </p>
            ) : null}
            <div className="canvas-assistant-settings__actions">
                {budget ? (
                    <Button className="canvas-assistant-settings__restore" type="text" onClick={() => save()}>
                        {translate('components.studio.shell.studio.canvas.assistant.settings.e655512d')}
                    </Button>
                ) : null}
                <div className="canvas-assistant-settings__primary-actions">
                    {onClose ? (
                        <Button onClick={onClose}>
                            {translate('components.studio.shell.studio.canvas.assistant.settings.000894d0')}
                        </Button>
                    ) : null}
                    <Button htmlType="submit" type="primary">
                        {translate('components.studio.shell.studio.canvas.assistant.settings.c2c93005')}
                    </Button>
                </div>
            </div>
        </form>
    )
}

export function StudioCanvasAssistantSettings({
    snapshot,
    store,
    busy
}: {
    snapshot: AssistantSessionSnapshot
    store: AssistantSessionStore
    busy: boolean
}) {
    const translate = useTranslation()
    const run = snapshot.activeRun
    const runId = run?.runId
    const revision = run?.stateRevision
    const [read, setRead] = useState<{
        runId: string
        revision: number
        budget?: AssistantRunBudgetPolicy
        error?: string
    }>()
    const [refresh, setRefresh] = useState(0)
    const result = read && read.runId === runId && read.revision === revision ? read : undefined
    const budget = result?.budget ?? null
    const expired = assistantBudgetExpired(budget)
    const historical = isHistoricalRun(run?.status)
    const {revise, renewing, renewalNotice} = useAssistantBudgetRenewal(
        snapshot,
        budget,
        store,
        busy || historical || run?.stopRequested === true,
        () => setRefresh((value) => value + 1)
    )

    useEffect(() => {
        if (!runId || revision === undefined) return
        let current = true
        void store.api
            .budgetDetail(runId)
            .then((budget) => {
                if (!current) return
                if (budget.runId !== runId || budget.runRevision !== revision) {
                    setRead({
                        runId,
                        revision,
                        error: translate('components.studio.shell.studio.canvas.assistant.settings.730e8f11')
                    })
                    return
                }
                setRead({runId, revision, budget})
            })
            .catch((error) => {
                if (current)
                    setRead({
                        runId,
                        revision,
                        error:
                            assistantErrorCode(error) === 'RUN_BUDGET_NOT_FOUND'
                                ? undefined
                                : assistantErrorMessage(error)
                    })
            })
        return () => {
            current = false
        }
    }, [store, runId, revision, refresh])

    useEffect(() => {
        if (!budget || expired) return
        const remaining = Date.parse(budget.expiresAt) - Date.now()
        const timer = setTimeout(() => setRefresh((value) => value + 1), Math.max(0, remaining))
        return () => clearTimeout(timer)
    }, [budget, expired])

    return (
        <div className="assistant-panel">
            <p className="canvas-assistant-settings__description">
                {translate('components.studio.shell.studio.canvas.assistant.settings.729402a0')}
            </p>
            {!runId || (result && !budget && !result.error) ? (
                <p role="status">{translate('components.studio.shell.studio.canvas.assistant.settings.4ef13a3d')}</p>
            ) : null}
            {runId && !result ? (
                <p role="status">{translate('components.studio.shell.studio.canvas.assistant.settings.f64f9aad')}</p>
            ) : null}
            {result?.error ? (
                <div role="alert">
                    <p>{result.error}</p>
                    <Button
                        onClick={() => {
                            setRead(undefined)
                            setRefresh((value) => value + 1)
                        }}
                    >
                        {translate('components.studio.shell.studio.canvas.assistant.settings.6da6187b')}
                    </Button>
                </div>
            ) : null}
            {budget ? (
                <>
                    <dl className="canvas-assistant-settings__usage">
                        {[
                            [
                                translate('components.studio.shell.studio.canvas.assistant.settings.6b66a882'),
                                budget.settled
                            ],
                            [
                                translate('components.studio.shell.studio.canvas.assistant.settings.01a4b5f5'),
                                budget.reserved
                            ],
                            [
                                translate('components.studio.shell.studio.canvas.assistant.settings.c4046de6'),
                                budget.remaining
                            ]
                        ].map(([label, value]) => (
                            <div key={label}>
                                <dt>{label}</dt>
                                <dd>{value}</dd>
                            </div>
                        ))}
                    </dl>
                    {historical ? (
                        <p role="status">
                            {translate('components.studio.shell.studio.canvas.assistant.settings.08918538')}
                        </p>
                    ) : expired && !assistantBudgetCanRenew(budget) ? (
                        <p role="status">{assistantBudgetRenewalBlockReason(budget)}</p>
                    ) : budget.availableRunBudgetScope ? (
                        <StudioCanvasAssistantBudget
                            key={
                                budget.policyRevision +
                                ':' +
                                budget.authorizationRevision +
                                ':' +
                                budget.availableRunBudgetScope.scopeDigest
                            }
                            scope={budget.availableRunBudgetScope}
                            policy={budget}
                            renewal={expired}
                            settings
                            disabled={busy || renewing || run?.hasActiveTasks === true || run?.stopRequested === true}
                            onSubmit={(input) => revise(input, expired)}
                        />
                    ) : (
                        <p role="status">
                            {translate('components.studio.shell.studio.canvas.assistant.settings.b75915a4')}
                        </p>
                    )}
                </>
            ) : null}
            {renewalNotice ? <p role="status">{renewalNotice}</p> : null}
        </div>
    )
}
