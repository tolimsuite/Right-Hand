'use client'

import {useI18n, useTranslation} from '@/locales'
import {Button} from 'antd'
import type {ReactNode} from 'react'
import {CanvasTooltip} from '@/components/canvas/chrome/canvas-tooltip'
import type {AssistantCapabilities, AssistantSessionSnapshot} from '@/types/assistant-api'
import type {AssistantSessionStore} from '@/utils/assistant/assistant-session-store'
import {AssistantExecutionPanel} from './assistant-execution-panel'
import {AssistantConfirmationSection} from './assistant-confirmation-section'
import {AssistantRunBudgetEditor} from './assistant-run-budget-editor'
import {
    assistantBudgetRenewalBlockReason,
    assistantComposerShowsBudgetRenewal
} from '@/utils/assistant/assistant-budget-recovery'
import {StudioCanvasAssistantBudget} from '@/components/studio/shell/studio-canvas-assistant-budget'
import {useAssistantApprovalState} from '@/hooks/assistant/use-assistant-approval-state'
import type {AssistantEffectHandler} from '@/types/assistant-effects'

export function AssistantApprovalCard({
    snapshot,
    capabilities,
    store,
    busy,
    executionPreference = 'MANUAL',
    onBudgetMode,
    conversational = false,
    onLocateTarget,
    presentation
}: {
    snapshot: AssistantSessionSnapshot
    capabilities: AssistantCapabilities
    store: AssistantSessionStore
    busy: boolean
    executionPreference?: 'MANUAL' | 'AUTO'
    onBudgetMode?: (value: 'MANUAL' | 'AUTO') => void
    conversational?: boolean
    presentation?: 'canvas'
    onLocateTarget?: AssistantEffectHandler
}) {
    const translate = useTranslation()
    const i18n = useI18n()
    const {
        projectionInvalid,
        contractStale,
        approval,
        budget,
        editingBudget,
        setEditingBudget,
        error,
        scopeStale,
        approvalReconciling,
        clock,
        loading,
        waiting,
        planning,
        showPlanning,
        invalidated,
        quote,
        expired,
        quoteValid,
        quoteAmount,
        budgetAvailable,
        confirmable,
        requestQuote,
        approve,
        continueHere,
        revise,
        approvalAccepted,
        recoveryHeld,
        renewalNotice,
        budgetExpired,
        budgetRevisable,
        disabled,
        setRefreshEpoch
    } = useAssistantApprovalState({
        snapshot,
        capabilities,
        store,
        busy,
        executionPreference,
        onBudgetMode,
        conversational,
        blockStopped: conversational
    })
    const feeHint = (control: ReactNode, reason?: string) =>
        presentation === 'canvas' && reason ? <CanvasTooltip title={reason}>{control}</CanvasTooltip> : control
    const feeBusyReason = disabled
        ? error ||
          (approvalReconciling
              ? translate('components.assistant.assistant.approval.card.152b44af')
              : translate('components.assistant.assistant.approval.card.6944598e'))
        : undefined
    const feeEditReason =
        feeBusyReason ||
        (!budgetRevisable
            ? assistantBudgetRenewalBlockReason(budget)
            : !budget?.availableRunBudgetScope
              ? translate('components.assistant.assistant.approval.card.00d31309')
              : undefined)
    const run = snapshot.activeRun
    const previzBudgetNeedsReview =
        snapshot.moduleCode === 'PREVIZ_3DBOX' && waiting && planning && quoteValid && !!budget && !budgetAvailable
    if (!run || (!waiting && !approval && !budget && !error && !snapshot.plan && !snapshot.steps?.length)) return null
    const budgetDecision =
        !!budget &&
        !approvalAccepted &&
        !store.operationApprovalAccepted(snapshot) &&
        (editingBudget || previzBudgetNeedsReview || assistantComposerShowsBudgetRenewal(snapshot, budget, clock))
    const awaitingPlanningSnapshot =
        !!approval && approval.runId === run.runId && approval.runRevision > run.stateRevision
    const planningPreparationBlocked =
        !awaitingPlanningSnapshot &&
        waiting &&
        planning &&
        !loading &&
        !error &&
        !scopeStale &&
        !approvalReconciling &&
        capabilities.planningAvailable &&
        approval?.status === 'QUOTED' &&
        (!quoteValid || !quote?.hardUpperBoundAvailable || approval.runRevision !== run.stateRevision || expired)
    const automaticNotice = store.getSnapshot().automaticNotice
    const executionOwnsRecovery = conversational && waiting && !planning
    const observerNotice =
        showPlanning && !store.hasAutomaticIntent(snapshot)
            ? store.hasQuoteOnlyIntent(snapshot)
                ? translate('components.assistant.assistant.approval.card.daeb29ff')
                : translate('components.assistant.assistant.approval.card.f998d0f1')
            : null
    const recoveryNotice = automaticNotice || observerNotice
    const showContinueHere =
        showPlanning &&
        !approvalAccepted &&
        !budgetExpired &&
        (!store.hasAutomaticIntent(snapshot) || automaticNotice) &&
        (!approval || invalidated || expired || (!budget && confirmable))
    const planningCardOwnsRecovery = showContinueHere
    const refreshApprovalAction = feeHint(
        <Button
            disabled={busy || loading || !!store.getSnapshot().pendingCommand}
            onClick={() => setRefreshEpoch((value) => value + 1)}
        >
            {translate('components.assistant.assistant.approval.card.91ae5b8b')}
        </Button>,
        busy || loading || !!store.getSnapshot().pendingCommand
            ? translate('components.assistant.assistant.approval.card.7ced1bf8')
            : undefined
    )
    const pageRecovery = (
        <>
            {awaitingPlanningSnapshot && !approvalAccepted ? (
                <p role="status">{translate('components.assistant.assistant.approval.card.3860f970')}</p>
            ) : null}
            {!executionOwnsRecovery && !planningCardOwnsRecovery && recoveryNotice ? (
                <p className="assistant-inline-status" role="status">
                    {recoveryNotice}
                </p>
            ) : null}
            {showContinueHere ? (
                <AssistantConfirmationSection
                    presentation={presentation}
                    label={translate('components.assistant.assistant.approval.card.6d572b00')}
                    actions={feeHint(
                        <Button
                            disabled={disabled || !capabilities.planningAvailable}
                            onClick={() => void continueHere()}
                        >
                            {translate('components.assistant.assistant.approval.card.6d572b00')}
                        </Button>,
                        feeBusyReason ||
                            (!capabilities.planningAvailable
                                ? translate('components.assistant.assistant.approval.card.3095fba9')
                                : undefined)
                    )}
                >
                    {planningCardOwnsRecovery && recoveryNotice ? <p role="status">{recoveryNotice}</p> : null}
                    <p>
                        {translate('components.assistant.assistant.approval.card.3b18e524', {
                            p0:
                                (quote
                                    ? translate('components.assistant.assistant.approval.card.1646d338', {
                                          p0: quote.quotedUpperBound ?? ''
                                      })
                                    : '') ?? '',
                            p1:
                                (!budget && confirmable && quote?.runBudgetScope?.conversationBudget
                                    ? translate('components.assistant.assistant.approval.card.38d2f3d3', {
                                          p0: quote.runBudgetScope.conversationBudget.absoluteMaxCharge ?? '',
                                          p1: quote.runBudgetScope.conversationBudget.perCallMaxCharge ?? '',
                                          p2:
                                              (executionPreference === 'AUTO'
                                                  ? translate('components.assistant.assistant.approval.card.34c3352a')
                                                  : translate(
                                                        'components.assistant.assistant.approval.card.fb93bb80'
                                                    )) ?? ''
                                      })
                                    : '') ?? ''
                        })}
                    </p>
                </AssistantConfirmationSection>
            ) : null}
            {conversational && showPlanning && expired && !contractStale && !projectionInvalid && !approvalAccepted ? (
                <AssistantConfirmationSection
                    presentation={presentation}
                    role="status"
                    label={translate('components.assistant.assistant.approval.card.70653e92')}
                    actions={feeHint(
                        <Button
                            disabled={disabled || !capabilities.planningAvailable}
                            onClick={() => void requestQuote()}
                        >
                            {translate('components.assistant.assistant.approval.card.c36f5b04')}
                        </Button>,
                        feeBusyReason ||
                            (!capabilities.planningAvailable
                                ? translate('components.assistant.assistant.approval.card.bcdd883b')
                                : undefined)
                    )}
                >
                    <p>{translate('components.assistant.assistant.approval.card.8dd77ccd')}</p>
                </AssistantConfirmationSection>
            ) : null}
            {(contractStale || projectionInvalid) && !approvalAccepted ? (
                <AssistantConfirmationSection
                    presentation={presentation}
                    role="alert"
                    label={translate('components.assistant.assistant.approval.card.5217c8fa')}
                    actions={
                        <>
                            {conversational
                                ? feeHint(
                                      <Button
                                          disabled={disabled || !capabilities.planningAvailable}
                                          onClick={() => void requestQuote()}
                                      >
                                          {translate('components.assistant.assistant.approval.card.c36f5b04')}
                                      </Button>,
                                      feeBusyReason ||
                                          (!capabilities.planningAvailable
                                              ? translate('components.assistant.assistant.approval.card.bcdd883b')
                                              : undefined)
                                  )
                                : null}
                            {presentation === 'canvas' && projectionInvalid ? refreshApprovalAction : null}
                        </>
                    }
                >
                    <p>
                        {translate('components.assistant.assistant.approval.card.d9d98126', {
                            p0:
                                (contractStale
                                    ? translate('components.assistant.assistant.approval.card.2e3ab0fb')
                                    : translate('components.assistant.assistant.approval.card.66b157ee')) ?? ''
                        })}
                    </p>
                </AssistantConfirmationSection>
            ) : null}
            {projectionInvalid && approvalAccepted ? (
                presentation === 'canvas' ? (
                    <AssistantConfirmationSection
                        presentation={presentation}
                        label={translate('components.assistant.assistant.approval.card.4c9016e7')}
                        role="status"
                        actions={refreshApprovalAction}
                    >
                        <p>{translate('components.assistant.assistant.approval.card.6cf60f11')}</p>
                    </AssistantConfirmationSection>
                ) : (
                    <p role="status">{translate('components.assistant.assistant.approval.card.5182ee80')}</p>
                )
            ) : null}
            {projectionInvalid && presentation !== 'canvas' ? refreshApprovalAction : null}
        </>
    )
    if (conversational && budgetDecision && budget)
        return (
            <AssistantConfirmationSection
                presentation={presentation}
                label={translate('components.assistant.assistant.approval.card.f41f9830')}
                title={
                    budgetExpired
                        ? translate('components.assistant.assistant.approval.card.dc21f105')
                        : translate('components.assistant.assistant.approval.card.b40739e6')
                }
                actions={
                    !editingBudget && budgetRevisable
                        ? feeHint(
                              <Button
                                  type="primary"
                                  disabled={disabled || !budget.availableRunBudgetScope}
                                  onClick={() => setEditingBudget(true)}
                              >
                                  {budgetExpired
                                      ? translate('components.assistant.assistant.approval.card.9b78b81f')
                                      : translate('components.assistant.assistant.approval.card.73b1153a')}
                              </Button>,
                              feeEditReason
                          )
                        : null
                }
            >
                {snapshot.approval?.scopeKind === 'PLAN_EXECUTION' ? (
                    <p>
                        {translate('components.assistant.assistant.approval.card.92450497', {
                            p0:
                                (snapshot.approval.title ||
                                    translate('components.assistant.assistant.approval.card.55cffb5f')) ??
                                ''
                        })}
                        <strong>{snapshot.approval.maxCharge}</strong>{' '}
                        {translate('components.assistant.assistant.approval.card.26750350')}
                    </p>
                ) : null}
                {editingBudget && budgetRevisable && budget.availableRunBudgetScope ? (
                    presentation === 'canvas' ? (
                        <StudioCanvasAssistantBudget
                            renewal={budgetExpired}
                            key={'renew:' + budget.policyRevision + ':' + budget.availableRunBudgetScope.scopeDigest}
                            scope={budget.availableRunBudgetScope}
                            policy={budget}
                            disabled={disabled}
                            onSubmit={revise}
                            onCancel={() => setEditingBudget(false)}
                        />
                    ) : (
                        <AssistantRunBudgetEditor
                            renderDisabledHint={feeHint}
                            renewal={budgetExpired}
                            key={'renew:' + budget.policyRevision + ':' + budget.availableRunBudgetScope.scopeDigest}
                            scope={budget.availableRunBudgetScope}
                            policy={budget}
                            disabled={disabled}
                            submitLabel={
                                budgetExpired
                                    ? translate('components.assistant.assistant.approval.card.9b78b81f')
                                    : translate('components.assistant.assistant.approval.card.afe60ba0')
                            }
                            onSubmit={revise}
                            onCancel={() => setEditingBudget(false)}
                        />
                    )
                ) : (
                    <>
                        <p>
                            {budgetRevisable
                                ? translate('components.assistant.assistant.approval.card.25640df5')
                                : assistantBudgetRenewalBlockReason(budget)}
                        </p>
                        <p>
                            {translate('components.assistant.assistant.approval.card.a7182383', {
                                p0: budget.absoluteMaxCharge ?? '',
                                p1: budget.settled ?? '',
                                p2: budget.remaining ?? ''
                            })}
                        </p>
                        {previzBudgetNeedsReview ? (
                            <p role="status">
                                {translate('components.assistant.assistant.approval.card.2fa96aee', {
                                    p0: quote?.quotedUpperBound ?? ''
                                })}
                            </p>
                        ) : null}
                    </>
                )}
                {recoveryNotice ? <p role="status">{recoveryNotice}</p> : null}
                {error ? (
                    <div role="alert">
                        <p>{error}</p>
                        {refreshApprovalAction}
                    </div>
                ) : null}
            </AssistantConfirmationSection>
        )
    if (conversational)
        return (
            <>
                {pageRecovery}
                {approvalAccepted ? (
                    <p role="status">{translate('components.assistant.assistant.approval.card.07843a45')}</p>
                ) : null}
                {renewalNotice ? <p role="status">{renewalNotice}</p> : null}
                {(recoveryHeld || !store.hasAutomaticIntent(snapshot) || store.getSnapshot().automaticNotice) &&
                confirmable &&
                budgetAvailable ? (
                    <AssistantConfirmationSection
                        presentation={presentation}
                        label={translate('components.assistant.assistant.approval.card.eaff2823')}
                        fallbackClassName="assistant-generation-confirmation"
                        actions={feeHint(
                            <Button type="primary" disabled={disabled} onClick={() => void approve()}>
                                {translate('components.assistant.assistant.approval.card.fe86f6d6')}
                            </Button>,
                            feeBusyReason
                        )}
                    >
                        <p>
                            {translate('components.assistant.assistant.approval.card.b6a7bbbb', {
                                p0: quote?.quotedUpperBound ?? ''
                            })}
                        </p>
                    </AssistantConfirmationSection>
                ) : null}
                {waiting ? (
                    <AssistantExecutionPanel
                        snapshot={snapshot}
                        capabilities={capabilities}
                        budget={budget}
                        clock={clock}
                        store={store}
                        disabled={disabled}
                        preparing={loading || approvalReconciling}
                        conversational
                        presentation={presentation}
                        recoveryNotice={executionOwnsRecovery ? recoveryNotice : undefined}
                        onLocateTarget={onLocateTarget}
                    />
                ) : null}
                {waiting && planning && !capabilities.planningAvailable ? (
                    <p className="assistant-inline-error" role="status">
                        {capabilities.planningUnavailableReason ||
                            translate('components.assistant.assistant.approval.card.5c162296')}
                    </p>
                ) : null}
                {planningPreparationBlocked && !expired ? (
                    <AssistantConfirmationSection
                        presentation={presentation}
                        label={translate('components.assistant.assistant.approval.card.d40e238e')}
                        fallbackClassName="assistant-inline-error"
                        role="status"
                        actions={feeHint(
                            <Button
                                type={presentation === 'canvas' ? 'default' : 'link'}
                                disabled={disabled}
                                onClick={() => void requestQuote()}
                            >
                                {translate('components.assistant.assistant.approval.card.1692c64c')}
                            </Button>,
                            feeBusyReason
                        )}
                    >
                        <span>{translate('components.assistant.assistant.approval.card.ca241bf7')}</span>
                    </AssistantConfirmationSection>
                ) : null}
                {waiting && scopeStale ? (
                    <AssistantConfirmationSection
                        presentation={presentation}
                        label={translate('components.assistant.assistant.approval.card.e5dc1f9a')}
                        fallbackClassName="assistant-inline-error"
                        role="status"
                        actions={feeHint(
                            <Button
                                type={presentation === 'canvas' ? 'default' : 'link'}
                                disabled={disabled || !capabilities.planningAvailable}
                                onClick={() => void requestQuote()}
                            >
                                {translate('components.assistant.assistant.approval.card.1692c64c')}
                            </Button>,
                            feeBusyReason ||
                                (!capabilities.planningAvailable
                                    ? translate('components.assistant.assistant.approval.card.bcdd883b')
                                    : undefined)
                        )}
                    >
                        <span>{translate('components.assistant.assistant.approval.card.e2c69622')}</span>
                    </AssistantConfirmationSection>
                ) : null}
                {error ? (
                    <AssistantConfirmationSection
                        presentation={presentation}
                        label={translate('components.assistant.assistant.approval.card.b70ac756')}
                        fallbackClassName="assistant-inline-error"
                        role="alert"
                        actions={feeHint(
                            <Button
                                type={presentation === 'canvas' ? 'primary' : 'link'}
                                size="small"
                                disabled={busy || loading}
                                onClick={() => setRefreshEpoch((value) => value + 1)}
                            >
                                {presentation === 'canvas'
                                    ? translate('components.assistant.assistant.approval.card.e770b51f')
                                    : translate('components.assistant.assistant.approval.card.5894a012')}
                            </Button>,
                            busy || loading
                                ? translate('components.assistant.assistant.approval.card.7ced1bf8')
                                : undefined
                        )}
                    >
                        <span>{error}</span>
                    </AssistantConfirmationSection>
                ) : null}
            </>
        )
    return (
        <section
            className="assistant-card flex min-w-0 flex-col gap-3 rounded-xl border border-[var(--ant-color-border-secondary)] p-4"
            aria-label={translate('components.assistant.assistant.approval.card.198924ba')}
        >
            {pageRecovery}
            {approvalAccepted ? (
                <p role="status" className="m-0 text-xs">
                    {translate('components.assistant.assistant.approval.card.07843a45')}
                </p>
            ) : null}
            {renewalNotice ? (
                <p role="status" className="m-0 text-xs">
                    {renewalNotice}
                </p>
            ) : null}
            {budgetExpired && !budgetRevisable ? (
                <p role="status" className="m-0 text-xs">
                    {assistantBudgetRenewalBlockReason(budget)}
                </p>
            ) : null}
            {budgetExpired ? (
                <div
                    className="flex flex-wrap items-center gap-2"
                    aria-label={translate('components.assistant.assistant.approval.card.f41f9830')}
                >
                    <p role="status" className="m-0 text-sm">
                        {translate('components.assistant.assistant.approval.card.373c188a')}
                    </p>
                    <Button disabled={disabled || !budgetRevisable} onClick={() => setEditingBudget(true)}>
                        {translate('components.assistant.assistant.approval.card.9b78b81f')}
                    </Button>
                </div>
            ) : null}
            {budget ? (
                <details
                    className="assistant-run-budget"
                    open={editingBudget || budget.scopeState !== 'CURRENT' ? true : undefined}
                >
                    <summary>
                        {translate('components.assistant.assistant.approval.card.8de750b6', {
                            p0:
                                (budget.mode === 'AUTO'
                                    ? translate('components.assistant.assistant.approval.card.2e5bbca1')
                                    : translate('components.assistant.assistant.approval.card.5feb4028')) ?? '',
                            p1: budget.settled ?? ''
                        })}
                    </summary>
                    <div
                        className="flex min-w-0 flex-col gap-2"
                        aria-label={translate('components.assistant.assistant.approval.card.60b054bb')}
                    >
                        <strong className="text-sm">
                            {translate('components.assistant.assistant.approval.card.60b054bb')}
                        </strong>
                        <p className="m-0 text-sm leading-6">
                            {translate('components.assistant.assistant.approval.card.limitSummary', {
                                p0: budget.absoluteMaxCharge,
                                p1: budget.perCallMaxCharge
                            })}
                        </p>
                        <p className="m-0 text-xs leading-5">
                            {translate('components.assistant.assistant.approval.card.51748be9', {
                                p0: budget.reserved ?? '',
                                p1: budget.settled ?? '',
                                p2: budget.remaining ?? ''
                            })}
                        </p>
                        <p className="m-0 text-xs leading-5">
                            {translate('components.assistant.assistant.approval.card.1a20ba81', {
                                p0:
                                    budget.mode === 'AUTO'
                                        ? translate('components.assistant.assistant.approval.card.5a7d20f7')
                                        : translate('components.assistant.assistant.approval.card.94c66303'),
                                p1: budget.usedIterations,
                                p2: budget.maxIterations,
                                p3: budget.usedOperations,
                                p4: budget.maxOperations
                            })}
                            <br />
                            {translate('components.assistant.assistant.approval.card.954d10e8', {
                                p0: i18n.formatDate(budget.expiresAt)
                            })}
                        </p>
                        {budget.scopeState !== 'CURRENT' ? (
                            <p role="status" className="m-0 text-xs">
                                {translate('components.assistant.assistant.approval.card.924243d5')}
                            </p>
                        ) : null}
                        {budgetExpired ? (
                            <p role="status" className="m-0 text-xs">
                                {translate('components.assistant.assistant.approval.card.05532a3e')}
                            </p>
                        ) : null}
                        {!editingBudget || !budgetRevisable ? (
                            <Button
                                disabled={
                                    disabled ||
                                    !budgetRevisable ||
                                    !budget.availableRunBudgetScope ||
                                    ['STOPPED', 'SUCCEEDED', 'COMPLETED', 'FAILED'].includes(run.status)
                                }
                                onClick={() => setEditingBudget(true)}
                            >
                                {budgetExpired
                                    ? translate('components.assistant.assistant.approval.card.9b78b81f')
                                    : translate('components.assistant.assistant.approval.card.602d18b8')}
                            </Button>
                        ) : budget.availableRunBudgetScope ? (
                            <AssistantRunBudgetEditor
                                renewal={budgetExpired}
                                key={
                                    'revise:' +
                                    budget.status +
                                    ':' +
                                    budget.policyRevision +
                                    ':' +
                                    budget.availableRunBudgetScope.scopeDigest
                                }
                                scope={budget.availableRunBudgetScope}
                                policy={budget}
                                disabled={disabled}
                                submitLabel={
                                    budgetExpired
                                        ? translate('components.assistant.assistant.approval.card.9b78b81f')
                                        : translate('components.assistant.assistant.approval.card.9b78b81f')
                                }
                                onSubmit={revise}
                                onCancel={() => setEditingBudget(false)}
                            />
                        ) : null}
                    </div>
                </details>
            ) : null}
            {waiting ? (
                <AssistantExecutionPanel
                    snapshot={snapshot}
                    capabilities={capabilities}
                    budget={budget}
                    clock={clock}
                    store={store}
                    disabled={disabled}
                />
            ) : null}
            {showPlanning ? (
                <>
                    <strong className="text-sm">
                        {approval?.status === 'ACCEPTED'
                            ? translate('components.assistant.assistant.approval.card.153d8935')
                            : waiting && !planning
                              ? translate('components.assistant.assistant.approval.card.8876ba85')
                              : translate('components.assistant.assistant.approval.card.7dfc1245')}
                    </strong>
                    {quote ? (
                        <>
                            <p className="m-0 text-sm leading-6">
                                {translate('components.assistant.assistant.approval.card.quoteSummary', {
                                    p0: quote.estimatedAmount,
                                    p1: quote.quotedUpperBound
                                })}
                            </p>
                            <p className="m-0 text-xs leading-5 text-[var(--ant-color-text-secondary)]">
                                {translate('components.assistant.assistant.approval.card.89e657a7', {
                                    p0: quote.modelCode
                                })}
                                <br />
                                {translate('components.assistant.assistant.approval.card.98b717f0', {
                                    p0: i18n.formatDate(quote.expiresAt)
                                })}
                            </p>
                            <p className="m-0 text-xs leading-5 text-[var(--ant-color-text-secondary)]">
                                {translate('components.assistant.assistant.approval.card.18a67b5a')}
                            </p>
                            {!quoteValid || !quote.hardUpperBoundAvailable ? (
                                <p role="alert" className="m-0 text-xs text-[var(--ant-color-error)]">
                                    {translate('components.assistant.assistant.approval.card.84d8f8d5')}
                                </p>
                            ) : null}
                            {invalidated ? (
                                <p role="status" className="m-0 text-xs">
                                    {translate('components.assistant.assistant.approval.card.fa8651e0')}
                                </p>
                            ) : null}
                            {approval?.status === 'QUOTED' && expired ? (
                                <p role="status" className="m-0 text-xs">
                                    {translate('components.assistant.assistant.approval.card.f0f76f39')}
                                </p>
                            ) : null}
                            {approval?.status === 'QUOTED' && approval.runRevision !== run.stateRevision ? (
                                <p role="status" className="m-0 text-xs">
                                    {translate('components.assistant.assistant.approval.card.9b96b841')}
                                </p>
                            ) : null}
                            {approval?.status === 'ACCEPTED' ? (
                                <p role="status" className="m-0 text-xs leading-5">
                                    {translate('components.assistant.assistant.approval.card.ce77df79')}
                                </p>
                            ) : null}
                        </>
                    ) : null}
                    {waiting && !capabilities.planningAvailable ? (
                        <p className="m-0 text-sm leading-6 text-[var(--ant-color-text-secondary)]">
                            {translate('components.assistant.assistant.approval.card.c0fb9c72', {
                                p0:
                                    (capabilities.planningUnavailableReason ||
                                        translate('components.assistant.assistant.approval.card.af1ce728')) ??
                                    ''
                            })}
                        </p>
                    ) : null}
                    {scopeStale ? (
                        <p role="status" className="m-0 text-xs">
                            {translate('components.assistant.assistant.approval.card.32483480')}
                        </p>
                    ) : null}
                    {waiting &&
                    planning &&
                    !approvalAccepted &&
                    capabilities.planningAvailable &&
                    (!approval || invalidated || (approval.status === 'QUOTED' && expired)) ? (
                        <Button loading={loading} disabled={disabled} onClick={() => void requestQuote()}>
                            {expired || invalidated || scopeStale
                                ? translate('components.assistant.assistant.approval.card.c36f5b04')
                                : translate('components.assistant.assistant.approval.card.0cf54c40')}
                        </Button>
                    ) : null}
                    {confirmable && approval && !budget && quote?.runBudgetScope ? (
                        <AssistantRunBudgetEditor
                            key={'initial:' + approval.approvalId + ':' + quote.runBudgetScope.scopeDigest}
                            scope={quote.runBudgetScope}
                            preferredMode={executionPreference}
                            quoteUpperBound={quoteAmount}
                            disabled={disabled}
                            submitLabel={translate('components.assistant.assistant.approval.card.f12cd950')}
                            onSubmit={approve}
                        />
                    ) : null}
                    {confirmable && !budget && !quote?.runBudgetScope ? (
                        <p role="status" className="m-0 text-xs">
                            {translate('components.assistant.assistant.approval.card.bd6dd2c0')}
                        </p>
                    ) : null}
                    {waiting && planning && approval?.status === 'QUOTED' && !expired && budget ? (
                        <>
                            <Button
                                type="primary"
                                disabled={disabled || !confirmable || !budgetAvailable}
                                onClick={() => void approve()}
                            >
                                {recoveryHeld
                                    ? translate('components.assistant.assistant.approval.card.fe86f6d6')
                                    : translate('components.assistant.assistant.approval.card.becbaa6c')}
                            </Button>
                            {!budgetAvailable ? (
                                <p role="status" className="m-0 text-xs">
                                    {translate('components.assistant.assistant.approval.card.87ac3a7d')}
                                </p>
                            ) : null}
                        </>
                    ) : null}
                </>
            ) : null}
            {loading ? (
                <p role="status" className="m-0 text-xs">
                    {translate('components.assistant.assistant.approval.card.d27d329d')}
                </p>
            ) : null}
            {approvalReconciling ? (
                <p role="status" className="m-0 text-xs">
                    {translate('components.assistant.assistant.approval.card.8268227b')}
                </p>
            ) : null}
            {error ? (
                <>
                    <p className="m-0 text-xs text-[var(--ant-color-error)]" role="alert">
                        {error}
                    </p>
                    <Button disabled={busy || loading} onClick={() => setRefreshEpoch((value) => value + 1)}>
                        {translate('components.assistant.assistant.approval.card.91ae5b8b')}
                    </Button>
                </>
            ) : null}
        </section>
    )
}
