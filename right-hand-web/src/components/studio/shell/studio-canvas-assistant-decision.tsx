'use client'

import {useI18n, useTranslation} from '@/locales'
import type {ReactNode} from 'react'
import {ArrowRightOutlined} from '@ant-design/icons'
import {
    type AssistantApprovalStateProps,
    useAssistantApprovalState
} from '@/hooks/assistant/use-assistant-approval-state'
import {useAssistantExecution} from '@/hooks/assistant/use-assistant-execution'
import {assistantExecutionStatus, assistantOperationTitle} from '@/utils/assistant/assistant-execution'
import {StudioCanvasAssistantAction, StudioCanvasAssistantTurn} from './studio-canvas-assistant-turn'
import {assistantBudgetRenewalBlockReason} from '@/utils/assistant/assistant-budget-recovery'
import {StudioCanvasAssistantBudget} from './studio-canvas-assistant-budget'

export function StudioCanvasAssistantDecision({
    records,
    ...props
}: AssistantApprovalStateProps & {
    records: ReactNode
}) {
    const i18n = useI18n()
    const translate = useTranslation()
    const state = useAssistantApprovalState({...props, blockStopped: true})
    const {snapshot, capabilities, store} = props
    const {
        run,
        plan,
        approval: operation,
        confirmPlan,
        canApprove,
        approve: approveOperation
    } = useAssistantExecution({
        snapshot,
        capabilities,
        store,
        budget: state.budget,
        clock: state.clock,
        disabled: state.disabled
    })
    if (!run)
        return snapshot.messages.length ? (
            <details className="canvas-assistant-records">
                <summary>{translate('components.studio.shell.studio.canvas.assistant.decision.a2d0b60c')}</summary>
                <div className="canvas-assistant-records__body">{records}</div>
            </details>
        ) : null
    const terminal = ['COMPLETED', 'SUCCEEDED', 'FAILED', 'STOPPED', 'CANCELLED'].includes(run.status)
    const waiting = run.status === 'WAITING_APPROVAL' && !run.stopRequested
    const planWaiting = waiting && !operation && plan?.allowedActions.includes('APPROVE_PLAN')
    const {budget, quote} = state
    const planBlocked =
        state.disabled ||
        !capabilities.executionAvailable ||
        Boolean(plan?.replanRequired) ||
        !/^[a-f0-9]{64}$/.test(plan?.definitionDigest || '')
    const planReason = state.disabled
        ? translate('components.studio.shell.studio.canvas.assistant.decision.1eb61c38')
        : plan?.replanRequired
          ? translate('components.studio.shell.studio.canvas.assistant.decision.43f72b11')
          : planBlocked
            ? translate('components.studio.shell.studio.canvas.assistant.decision.003802c8')
            : undefined
    const reviseNeeded =
        waiting && budget && ((!state.budgetAvailable && state.showPlanning) || budget.scopeState !== 'CURRENT')
    const formatDependencies = (
        step: NonNullable<typeof plan>['steps'][number],
        steps: NonNullable<typeof plan>['steps']
    ) =>
        step.dependsOn.length
            ? translate('components.studio.shell.studio.canvas.assistant.decision.9237be7b', {
                  p0: step.dependsOn
                      .map((id) => {
                          const index = steps.findIndex((item) => item.stableStepId === id)
                          return index < 0
                              ? translate('components.studio.shell.studio.canvas.assistant.decision.c9b941ba')
                              : String(index + 1)
                      })
                      .join(translate('components.shared.bac0ba03'))
              })
            : translate('components.studio.shell.studio.canvas.assistant.decision.e9f46246')
    const planDetails = plan ? (
        <details className="canvas-assistant-disclosure">
            <summary>
                {translate('components.studio.shell.studio.canvas.assistant.decision.7b1b5db5', {
                    p0: plan.steps.length
                })}
            </summary>
            <ol className="canvas-assistant-plan-details">
                {plan.steps.map((step) => (
                    <li key={step.stableStepId}>
                        <strong>{step.title || assistantOperationTitle(step.operationKind)}</strong>
                        <p>{step.summary}</p>
                        <p>
                            {[
                                formatDependencies(step, plan.steps),
                                step.maxAttempts
                                    ? translate('components.studio.shell.studio.canvas.assistant.decision.a04456f3', {
                                          p0: step.maxAttempts
                                      })
                                    : ''
                            ]
                                .filter(Boolean)
                                .join(' · ')}
                        </p>
                        {step.bindingCode ? (
                            <p>
                                {translate('components.studio.shell.studio.canvas.assistant.decision.54bdcac7', {
                                    p0: step.bindingCode
                                })}
                            </p>
                        ) : null}
                        {step.inputArtifactBindings?.map((binding, index) => (
                            <p key={index}>
                                {translate('components.studio.shell.studio.canvas.assistant.decision.7b9362b6', {
                                    p0:
                                        plan.steps.findIndex(
                                            (item) => item.stableStepId === binding.sourceStableStepId
                                        ) + 1,
                                    p1: binding.logicalArtifactId,
                                    p2: binding.artifactType
                                })}
                            </p>
                        ))}
                        {step.inputArtifactRefs?.map((ref) => (
                            <p key={ref}>
                                {translate('components.studio.shell.studio.canvas.assistant.decision.70728c09', {
                                    p0: ref
                                })}
                            </p>
                        ))}
                        {step.resolvedInputArtifactRefs?.map((ref) => (
                            <p key={ref}>
                                {translate('components.studio.shell.studio.canvas.assistant.decision.84420d4f', {
                                    p0: ref
                                })}
                            </p>
                        ))}
                        {step.inputArtifactBindings?.length ? (
                            <p>
                                {step.inputsResolved
                                    ? translate('components.studio.shell.studio.canvas.assistant.decision.98c995e0')
                                    : translate('components.studio.shell.studio.canvas.assistant.decision.5cb12a69')}
                            </p>
                        ) : null}
                    </li>
                ))}
            </ol>
            {plan.assumptions.map((item, index) => (
                <p key={index}>
                    {translate('components.studio.shell.studio.canvas.assistant.decision.d5fe8f03', {p0: item})}
                </p>
            ))}
            {plan.completionCriteria.map((item) => (
                <p key={item.criterionId}>
                    {translate('components.studio.shell.studio.canvas.assistant.decision.dd7c1b3a', {
                        p0: item.description
                    })}
                </p>
            ))}
        </details>
    ) : null
    return (
        <>
            {state.budgetExpired && budget ? (
                <div
                    className="canvas-assistant-actions"
                    aria-label={translate('components.studio.shell.studio.canvas.assistant.decision.f41f9830')}
                >
                    <p className="canvas-assistant-muted" role="status">
                        {translate('components.studio.shell.studio.canvas.assistant.decision.a201328c')}
                    </p>
                    {state.editingBudget && state.budgetRevisable && budget.availableRunBudgetScope ? (
                        <StudioCanvasAssistantBudget
                            renewal
                            scope={budget.availableRunBudgetScope}
                            policy={budget}
                            disabled={state.disabled || terminal}
                            onSubmit={state.revise}
                            onCancel={() => state.setEditingBudget(false)}
                        />
                    ) : (
                        <StudioCanvasAssistantAction
                            disabled={state.disabled || !state.budgetRevisable || terminal}
                            reason={
                                !state.budgetRevisable
                                    ? assistantBudgetRenewalBlockReason(budget)
                                    : state.disabled
                                      ? translate('components.studio.shell.studio.canvas.assistant.decision.2957fb85')
                                      : undefined
                            }
                            onClick={() => state.setEditingBudget(true)}
                        >
                            {translate('components.studio.shell.studio.canvas.assistant.decision.9b78b81f')}
                        </StudioCanvasAssistantAction>
                    )}
                </div>
            ) : null}
            {waiting && state.loading ? (
                <p className="canvas-assistant-muted" role="status">
                    {translate('components.studio.shell.studio.canvas.assistant.decision.bf2881a5')}
                </p>
            ) : null}
            {waiting && state.approvalReconciling ? (
                <StudioCanvasAssistantTurn
                    label={translate('components.studio.shell.studio.canvas.assistant.decision.4421c665')}
                >
                    <h3>{translate('components.studio.shell.studio.canvas.assistant.decision.92f4616e')}</h3>
                    <p>{translate('components.studio.shell.studio.canvas.assistant.decision.5b902b10')}</p>
                </StudioCanvasAssistantTurn>
            ) : null}
            {waiting && !state.loading && !state.approvalReconciling ? (
                operation ? (
                    <StudioCanvasAssistantTurn
                        label={translate('components.studio.shell.studio.canvas.assistant.decision.7458d243')}
                        className="canvas-assistant-decision"
                    >
                        <span className="canvas-assistant-eyebrow">
                            {budget?.mode === 'AUTO'
                                ? translate('components.studio.shell.studio.canvas.assistant.decision.b6e3c718')
                                : translate('components.studio.shell.studio.canvas.assistant.decision.5feb4028')}
                        </span>
                        <h3>{operation.title || assistantOperationTitle(operation.operationKind)}</h3>
                        <p>{translate('components.studio.shell.studio.canvas.assistant.decision.cacc0ddc')}</p>
                        <div className="canvas-assistant-quote">
                            <span>
                                {translate('components.studio.shell.studio.canvas.assistant.decision.d7b3c02c')}
                            </span>
                            <strong>
                                {operation.maxCharge}
                                <small>
                                    {translate('components.studio.shell.studio.canvas.assistant.decision.52332f6b')}
                                </small>
                            </strong>
                        </div>
                        <p className="canvas-assistant-muted">
                            {translate('components.studio.shell.studio.canvas.assistant.decision.5207a2bf')}
                        </p>
                        <details className="canvas-assistant-disclosure">
                            <summary>
                                {translate('components.studio.shell.studio.canvas.assistant.decision.8fd0faaf')}
                            </summary>
                            <p>{operation.modelCode || operation.toolCode || operation.skillCode}</p>
                            <p>
                                {translate('components.studio.shell.studio.canvas.assistant.decision.da286d42', {
                                    p0: operation.expiresAt
                                        ? i18n.formatDate(operation.expiresAt)
                                        : translate('components.studio.shell.studio.canvas.assistant.decision.c9b941ba')
                                })}
                            </p>
                            {operation.targetRefs.map((ref, i) => (
                                <p key={i}>{JSON.stringify(ref)}</p>
                            ))}
                        </details>
                        {operation.status === 'QUOTED' ? (
                            <div className="canvas-assistant-actions">
                                <StudioCanvasAssistantAction
                                    primary
                                    disabled={state.disabled || !canApprove}
                                    reason={
                                        state.disabled
                                            ? translate(
                                                  'components.studio.shell.studio.canvas.assistant.decision.2bf06aad'
                                              )
                                            : !canApprove
                                              ? translate(
                                                    'components.studio.shell.studio.canvas.assistant.decision.04e06593'
                                                )
                                              : undefined
                                    }
                                    onClick={approveOperation}
                                >
                                    {translate('components.studio.shell.studio.canvas.assistant.decision.ea8cfe2e')}
                                    <ArrowRightOutlined aria-hidden />
                                </StudioCanvasAssistantAction>
                            </div>
                        ) : (
                            <p role="status">
                                {translate('components.studio.shell.studio.canvas.assistant.decision.52cc681d', {
                                    p0: assistantExecutionStatus(operation.status) ?? ''
                                })}
                            </p>
                        )}
                        {!canApprove && operation.status === 'QUOTED' ? (
                            <p className="canvas-assistant-feedback" role="status">
                                {translate('components.studio.shell.studio.canvas.assistant.decision.4961ef13')}
                            </p>
                        ) : null}
                    </StudioCanvasAssistantTurn>
                ) : planWaiting && plan ? (
                    <StudioCanvasAssistantTurn
                        label={translate('components.studio.shell.studio.canvas.assistant.decision.80772f17')}
                        className="canvas-assistant-decision"
                    >
                        <span className="canvas-assistant-eyebrow">
                            {translate('components.studio.shell.studio.canvas.assistant.decision.23646be4', {
                                p0: plan.revision ?? ''
                            })}
                        </span>
                        <h3>
                            {plan.title ||
                                translate('components.studio.shell.studio.canvas.assistant.decision.76eb3e64')}
                        </h3>
                        <p>{plan.summary || plan.goal}</p>
                        <div className="canvas-assistant-deliverables">
                            <span>
                                {translate('components.studio.shell.studio.canvas.assistant.decision.0cad5769')}
                            </span>
                            {plan.deliverables.map((value, index) => (
                                <p key={index}>{value}</p>
                            ))}
                        </div>
                        <ol className="canvas-assistant-plan-preview">
                            {plan.steps.slice(0, 4).map((step, index) => (
                                <li key={step.stableStepId}>
                                    <span>{index + 1}</span>
                                    <div>
                                        <strong>{step.title || assistantOperationTitle(step.operationKind)}</strong>
                                        {step.summary ? <p>{step.summary}</p> : null}
                                    </div>
                                </li>
                            ))}
                        </ol>
                        {plan.steps.length > 4 ? (
                            <p className="canvas-assistant-muted">
                                {translate('components.studio.shell.studio.canvas.assistant.decision.d675891d', {
                                    p0: plan.steps.length - 4
                                })}
                            </p>
                        ) : null}
                        {planDetails}
                        <p className="canvas-assistant-muted">
                            {budget?.mode === 'AUTO'
                                ? translate('components.studio.shell.studio.canvas.assistant.decision.59264c10')
                                : translate('components.studio.shell.studio.canvas.assistant.decision.34e6ffe3')}
                        </p>
                        {plan.replanRequired ? (
                            <p className="canvas-assistant-feedback" role="status">
                                {translate('components.studio.shell.studio.canvas.assistant.decision.88e6041e')}
                            </p>
                        ) : null}
                        <div className="canvas-assistant-actions">
                            <StudioCanvasAssistantAction
                                primary
                                disabled={planBlocked}
                                reason={planReason}
                                onClick={confirmPlan}
                            >
                                {translate('components.studio.shell.studio.canvas.assistant.decision.305d1366')}
                                <ArrowRightOutlined aria-hidden />
                            </StudioCanvasAssistantAction>
                        </div>
                    </StudioCanvasAssistantTurn>
                ) : state.showPlanning ? (
                    <StudioCanvasAssistantTurn
                        label={translate('components.studio.shell.studio.canvas.assistant.decision.3a55b58e')}
                        className="canvas-assistant-decision"
                    >
                        <h3>
                            {budget
                                ? translate('components.studio.shell.studio.canvas.assistant.decision.2db63bad')
                                : translate('components.studio.shell.studio.canvas.assistant.decision.041622c7')}
                        </h3>
                        <p>
                            {budget
                                ? translate('components.studio.shell.studio.canvas.assistant.decision.52faf68e')
                                : translate('components.studio.shell.studio.canvas.assistant.decision.e3a3efa7')}
                        </p>
                        {quote ? (
                            <>
                                <div className="canvas-assistant-quote">
                                    <span>
                                        {translate('components.studio.shell.studio.canvas.assistant.decision.817d5a8a')}
                                    </span>
                                    <strong>
                                        {quote.quotedUpperBound}
                                        <small>
                                            {translate(
                                                'components.studio.shell.studio.canvas.assistant.decision.52332f6b'
                                            )}
                                        </small>
                                    </strong>
                                </div>
                                <details className="canvas-assistant-disclosure">
                                    <summary>
                                        {translate('components.studio.shell.studio.canvas.assistant.decision.6b1c2335')}
                                    </summary>
                                    <p>
                                        {translate(
                                            'components.studio.shell.studio.canvas.assistant.decision.99c5211b',
                                            {
                                                p0: quote.estimatedAmount ?? '',
                                                p1: quote.modelCode ?? ''
                                            }
                                        )}
                                    </p>
                                    <p>
                                        {translate(
                                            'components.studio.shell.studio.canvas.assistant.decision.da286d42',
                                            {p0: i18n.formatDate(quote.expiresAt)}
                                        )}
                                    </p>
                                </details>
                            </>
                        ) : null}
                        {!capabilities.planningAvailable ? (
                            <p role="status">
                                {translate('components.studio.shell.studio.canvas.assistant.decision.c8daa3a7', {
                                    p0:
                                        (capabilities.planningUnavailableReason ||
                                            translate(
                                                'components.studio.shell.studio.canvas.assistant.decision.ee6e1efe'
                                            )) ??
                                        ''
                                })}
                            </p>
                        ) : null}
                        {state.scopeStale ? (
                            <p className="canvas-assistant-feedback" role="status">
                                {translate('components.studio.shell.studio.canvas.assistant.decision.1df01ebd')}
                            </p>
                        ) : null}
                        {quote && (!state.quoteValid || !quote.hardUpperBoundAvailable) ? (
                            <p className="canvas-assistant-feedback" role="alert">
                                {translate('components.studio.shell.studio.canvas.assistant.decision.84d8f8d5')}
                            </p>
                        ) : null}
                        {state.expired ||
                        state.invalidated ||
                        (state.approval?.status === 'QUOTED' && state.approval.runRevision !== run.stateRevision) ? (
                            <p className="canvas-assistant-feedback" role="status">
                                {translate('components.studio.shell.studio.canvas.assistant.decision.299db970')}
                            </p>
                        ) : null}
                        {capabilities.planningAvailable && (!state.approval || state.invalidated || state.expired) ? (
                            <StudioCanvasAssistantAction
                                primary
                                disabled={state.disabled}
                                reason={
                                    state.disabled
                                        ? translate('components.studio.shell.studio.canvas.assistant.decision.9a26614e')
                                        : undefined
                                }
                                onClick={() => void state.requestQuote()}
                            >
                                {state.expired || state.invalidated || state.scopeStale
                                    ? translate('components.studio.shell.studio.canvas.assistant.decision.71a87d2e')
                                    : translate('components.studio.shell.studio.canvas.assistant.decision.0cf54c40')}
                                <ArrowRightOutlined aria-hidden />
                            </StudioCanvasAssistantAction>
                        ) : null}
                        {state.confirmable && !budget && quote?.runBudgetScope ? (
                            <StudioCanvasAssistantBudget
                                key={'initial:' + state.approval!.approvalId + ':' + quote.runBudgetScope.scopeDigest}
                                scope={quote.runBudgetScope}
                                preferredMode={props.executionPreference}
                                quoteUpperBound={state.quoteAmount}
                                disabled={state.disabled}
                                onSubmit={state.approve}
                            />
                        ) : null}
                        {state.confirmable && !budget && !quote?.runBudgetScope ? (
                            <p role="status">
                                {translate('components.studio.shell.studio.canvas.assistant.decision.0fb9c66c')}
                            </p>
                        ) : null}
                        {budget && state.approval?.status === 'QUOTED' && !state.expired ? (
                            <div className="canvas-assistant-actions">
                                <StudioCanvasAssistantAction
                                    primary
                                    disabled={state.disabled || !state.confirmable || !state.budgetAvailable}
                                    reason={
                                        state.disabled
                                            ? translate(
                                                  'components.studio.shell.studio.canvas.assistant.decision.536eefad'
                                              )
                                            : !state.budgetAvailable
                                              ? translate(
                                                    'components.studio.shell.studio.canvas.assistant.decision.d7d33a88'
                                                )
                                              : undefined
                                    }
                                    onClick={() => void state.approve()}
                                >
                                    {state.recoveryHeld
                                        ? translate('components.studio.shell.studio.canvas.assistant.decision.fe86f6d6')
                                        : translate(
                                              'components.studio.shell.studio.canvas.assistant.decision.fc8de680'
                                          )}
                                    <ArrowRightOutlined aria-hidden />
                                </StudioCanvasAssistantAction>
                            </div>
                        ) : null}
                    </StudioCanvasAssistantTurn>
                ) : (
                    <StudioCanvasAssistantTurn
                        label={translate('components.studio.shell.studio.canvas.assistant.decision.6bd51b24')}
                    >
                        <h3>{translate('components.studio.shell.studio.canvas.assistant.decision.bb03096e')}</h3>
                        <p>{translate('components.studio.shell.studio.canvas.assistant.decision.21f268c7')}</p>
                        <StudioCanvasAssistantAction
                            disabled={props.busy}
                            reason={
                                props.busy
                                    ? translate('components.studio.shell.studio.canvas.assistant.decision.9a26614e')
                                    : undefined
                            }
                            onClick={() => void store.refresh()}
                        >
                            {translate('components.studio.shell.studio.canvas.assistant.decision.e0bc4870')}
                        </StudioCanvasAssistantAction>
                    </StudioCanvasAssistantTurn>
                )
            ) : null}
            {state.budgetExpired && !state.budgetRevisable ? (
                <p className="canvas-assistant-feedback" role="status">
                    {assistantBudgetRenewalBlockReason(budget)}
                </p>
            ) : null}
            {state.approvalAccepted ? (
                <p className="canvas-assistant-feedback" role="status">
                    {translate('components.studio.shell.studio.canvas.assistant.decision.07843a45')}
                </p>
            ) : null}
            {state.renewalNotice ? (
                <p className="canvas-assistant-feedback" role="status">
                    {state.renewalNotice}
                </p>
            ) : null}
            {state.error && !terminal ? (
                <div className="canvas-assistant-feedback" role="alert">
                    <p>{state.error}</p>
                    <StudioCanvasAssistantAction
                        disabled={props.busy || state.loading}
                        onClick={() => state.setRefreshEpoch((value) => value + 1)}
                    >
                        {translate('components.studio.shell.studio.canvas.assistant.decision.403071e0')}
                    </StudioCanvasAssistantAction>
                </div>
            ) : null}
            <details className="canvas-assistant-records">
                <summary>{translate('components.studio.shell.studio.canvas.assistant.decision.4e12fb3e')}</summary>
                <div className="canvas-assistant-records__body">
                    {budget ? (
                        <section
                            aria-label={translate('components.studio.shell.studio.canvas.assistant.decision.60b054bb')}
                        >
                            <h4>
                                {translate('components.studio.shell.studio.canvas.assistant.decision.cbf10d25', {
                                    p0:
                                        budget.mode === 'AUTO'
                                            ? translate(
                                                  'components.studio.shell.studio.canvas.assistant.decision.34c3352a'
                                              )
                                            : translate(
                                                  'components.studio.shell.studio.canvas.assistant.decision.fb93bb80'
                                              )
                                })}
                            </h4>
                            <p>
                                {translate('components.studio.shell.studio.canvas.assistant.decision.281c698d', {
                                    p0: budget.absoluteMaxCharge ?? '',
                                    p1: budget.perCallMaxCharge ?? ''
                                })}
                            </p>
                            <p>
                                {translate('components.studio.shell.studio.canvas.assistant.decision.ff422676', {
                                    p0: budget.settled ?? '',
                                    p1: budget.reserved ?? '',
                                    p2: budget.remaining ?? ''
                                })}
                            </p>
                            <p>
                                {translate('components.studio.shell.studio.canvas.assistant.decision.6cdb6cbc', {
                                    p0: budget.usedIterations ?? '',
                                    p1: budget.maxIterations ?? '',
                                    p2: budget.usedOperations ?? '',
                                    p3: budget.maxOperations ?? ''
                                })}
                            </p>
                            <p>
                                {translate('components.studio.shell.studio.canvas.assistant.decision.da286d42', {
                                    p0: i18n.formatDate(budget.expiresAt)
                                })}
                            </p>
                            {budget.scopeState !== 'CURRENT' ? (
                                <p role="status">
                                    {translate('components.studio.shell.studio.canvas.assistant.decision.04c1ca5f')}
                                </p>
                            ) : null}
                            {state.budgetExpired ? (
                                <p role="status">
                                    {translate('components.studio.shell.studio.canvas.assistant.decision.163ba696')}
                                </p>
                            ) : null}
                            {!reviseNeeded && !state.budgetExpired ? (
                                state.editingBudget && state.budgetRevisable && budget.availableRunBudgetScope ? (
                                    <StudioCanvasAssistantBudget
                                        renewal={state.budgetExpired}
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
                                        disabled={state.disabled || terminal}
                                        onSubmit={state.revise}
                                        onCancel={() => state.setEditingBudget(false)}
                                    />
                                ) : (
                                    <StudioCanvasAssistantAction
                                        disabled={
                                            state.disabled ||
                                            !state.budgetRevisable ||
                                            !budget.availableRunBudgetScope ||
                                            terminal
                                        }
                                        reason={
                                            terminal
                                                ? translate(
                                                      'components.studio.shell.studio.canvas.assistant.decision.ca06504f'
                                                  )
                                                : !state.budgetRevisable
                                                  ? assistantBudgetRenewalBlockReason(budget)
                                                  : state.disabled
                                                    ? translate(
                                                          'components.studio.shell.studio.canvas.assistant.decision.9a26614e'
                                                      )
                                                    : undefined
                                        }
                                        onClick={() => state.setEditingBudget(true)}
                                    >
                                        {state.budgetExpired
                                            ? translate(
                                                  'components.studio.shell.studio.canvas.assistant.decision.9b78b81f'
                                              )
                                            : translate(
                                                  'components.studio.shell.studio.canvas.assistant.decision.a348b57d'
                                              )}
                                    </StudioCanvasAssistantAction>
                                )
                            ) : null}
                        </section>
                    ) : null}
                    {plan && !planWaiting ? planDetails : null}
                    {records}
                </div>
            </details>
            {reviseNeeded && !state.budgetExpired ? (
                <div className="canvas-assistant-feedback" role="status">
                    <p>{translate('components.studio.shell.studio.canvas.assistant.decision.6e914872')}</p>
                    {state.budgetRevisable && budget?.availableRunBudgetScope ? (
                        <StudioCanvasAssistantBudget
                            renewal={state.budgetExpired}
                            key={
                                'required:' +
                                budget.status +
                                ':' +
                                budget.policyRevision +
                                ':' +
                                budget.availableRunBudgetScope.scopeDigest
                            }
                            scope={budget.availableRunBudgetScope}
                            policy={budget}
                            quoteUpperBound={state.quoteAmount}
                            disabled={state.disabled}
                            onSubmit={state.revise}
                        />
                    ) : null}
                </div>
            ) : null}
        </>
    )
}
