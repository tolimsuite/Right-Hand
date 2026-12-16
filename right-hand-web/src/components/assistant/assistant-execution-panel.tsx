'use client'

import {useI18n, useTranslation} from '@/locales'
import {assistantOperationQuoteAvailable} from '@/utils/assistant/assistant-operation-quote'
import {Button} from 'antd'
import type {ReactNode} from 'react'
import {AssistantConfirmationSection} from './assistant-confirmation-section'
import type {AssistantCapabilities, AssistantSessionSnapshot} from '@/types/assistant-api'
import type {AssistantRunBudgetPolicy} from '@/types/assistant-budget'
import type {AssistantSessionStore} from '@/utils/assistant/assistant-session-store'
import {
    assistantExecutionStatus,
    assistantOperationNeedsMediaConfirmation,
    assistantOperationTitle,
    assistantOperationWithinApprovedScope
} from '@/utils/assistant/assistant-execution'
import {assistantArtifactLabel} from '@/utils/assistant/assistant-artifacts'
import type {AssistantEffectHandler} from '@/types/assistant-effects'
import {
    assistantApprovalContentLabel,
    assistantApprovalPromptEffect,
    assistantConversationCharge
} from '@/utils/assistant/assistant-conversation-presentation'
import {assistantBudgetUnits} from '@/utils/assistant/assistant-budget'
import {useAssistantExecution} from '@/hooks/assistant/use-assistant-execution'
import {assistantBudgetRecoveryHeld} from '@/utils/assistant/assistant-budget-recovery'
import {CanvasTooltip} from '@/components/canvas/chrome/canvas-tooltip'
import {AssistantPromptAction} from './assistant-conversation-timeline'
import {ASSISTANT_APPROVAL_RANGE_PATTERN, assistantApprovalMediaKind} from '@/utils/assistant/assistant-compatibility'

export function AssistantExecutionPanel({
    snapshot,
    capabilities,
    budget,
    clock,
    store,
    disabled,
    preparing = false,
    conversational = false,
    onLocateTarget,
    presentation,
    recoveryNotice
}: {
    snapshot: AssistantSessionSnapshot
    capabilities: AssistantCapabilities
    budget: AssistantRunBudgetPolicy | null
    clock: number
    store: AssistantSessionStore
    disabled: boolean
    preparing?: boolean
    conversational?: boolean
    presentation?: 'canvas'
    onLocateTarget?: AssistantEffectHandler
    recoveryNotice?: string | null
}) {
    const translate = useTranslation()
    const i18n = useI18n()
    const {run, plan, approval, confirmPlan, canApprove, approve, confirming, planAccepted, operationAccepted} =
        useAssistantExecution({snapshot, capabilities, budget, clock, store, disabled, conversational, presentation})
    if (!run) return null
    const blockedDependencyCount = conversational
        ? (plan?.steps.filter((step) => step.inputResolutionErrorCode === 'PLAN_DEPENDENCY_FAILED').length ?? 0)
        : 0
    const withRecovery = (content: ReactNode) => (
        <>
            {recoveryNotice ? (
                <p className="assistant-inline-status" role="status">
                    {recoveryNotice}
                </p>
            ) : null}
            {blockedDependencyCount > 0 ? (
                <p className="assistant-inline-error" role="status">
                    {translate('components.assistant.assistant.execution.panel.b8463018', {
                        p0: blockedDependencyCount ?? ''
                    })}
                </p>
            ) : null}
            {content}
        </>
    )
    if (
        (budget?.mode || run.executionPreference) === 'AUTO' &&
        run.nextAction === 'PLAN_EXECUTION_APPROVAL_REQUIRED' &&
        !run.stopRequested
    )
        return withRecovery(
            <p className="assistant-inline-status" role="status">
                {translate('components.assistant.assistant.execution.panel.de98da1a')}
            </p>
        )
    const referenceChallenge = store.operationReferenceChallenge(snapshot)
    const referenceActive = !!referenceChallenge && Date.parse(referenceChallenge.expiresAt) > clock
    const referenceSummary = referenceChallenge ? (
        <div role="status" aria-label={translate('components.assistant.assistant.execution.panel.57ca1c70')}>
            <p>{translate('components.assistant.assistant.execution.panel.896099d9')}</p>
            <ul>
                {referenceChallenge.resources.map((resource) => (
                    <li key={resource.resourceId} className="break-all">
                        {translate('components.assistant.assistant.execution.panel.c72f9e89', {
                            p0: resource.resourceId ?? '',
                            p1: resource.mediaType ?? '',
                            p2: resource.identityHash ?? ''
                        })}
                    </li>
                ))}
            </ul>
            {!referenceActive ? <p>{translate('components.assistant.assistant.execution.panel.b9f118a2')}</p> : null}
        </div>
    ) : null
    const quoteLabel = referenceChallenge
        ? referenceActive
            ? translate('components.assistant.assistant.execution.panel.f0fa4e43')
            : translate('components.assistant.assistant.execution.panel.7e38a296')
        : translate('components.assistant.assistant.execution.panel.c36f5b04')
    const quoteReceipt = store.operationQuoteReceipt(snapshot)
    const quoteSynchronizing = store.operationQuoteSynchronizing(snapshot)
    const confirmOffered =
        !!approval && approval.status === 'QUOTED' && approval.allowedActions.includes('CONFIRM_APPROVAL')
    const quoteExpired =
        !!approval?.expiresAt &&
        Number.isFinite(Date.parse(approval.expiresAt)) &&
        Date.parse(approval.expiresAt) <= clock &&
        clock > 0
    const operationQuoteNeeded =
        !confirmOffered && (!!referenceChallenge || quoteExpired || approval?.status === 'INVALIDATED')
    const sessionState = store.getSnapshot()
    const quoteScopeRejected =
        sessionState.lastRejectedCommand?.action === 'operationQuote' &&
        sessionState.lastRejectedCommand.source === 'ACKNOWLEDGED_REJECTION' &&
        sessionState.lastRejectedCommand.sessionId === snapshot.sessionId &&
        (sessionState.lastRejectedCommand.errorCode === 'OPERATION_SCOPE_INVALID' ||
            ASSISTANT_APPROVAL_RANGE_PATTERN.test(sessionState.error || ''))
    const outsideApprovedScope =
        !!approval && !!budget && !assistantOperationWithinApprovedScope(approval, budget, clock)
    const scopeBlocked = operationQuoteNeeded && !referenceChallenge && (quoteScopeRejected || outsideApprovedScope)
    const canRequote =
        !disabled &&
        !operationAccepted &&
        !quoteSynchronizing &&
        capabilities.executionAvailable &&
        assistantOperationQuoteAvailable(snapshot, budget, clock)
    if (quoteSynchronizing && quoteReceipt && !confirming)
        return withRecovery(
            <AssistantConfirmationSection
                presentation={presentation}
                label={translate('components.assistant.assistant.execution.panel.9281c474')}
                role="status"
                approvalId={quoteReceipt.result.approvalId}
                fallbackClassName="flex flex-col gap-2"
                actions={
                    presentation === 'canvas' && disabled ? (
                        <CanvasTooltip title={translate('components.assistant.assistant.execution.panel.2262f85b')}>
                            <Button disabled onClick={() => void store.refresh()}>
                                {translate('components.assistant.assistant.execution.panel.e770b51f')}
                            </Button>
                        </CanvasTooltip>
                    ) : (
                        <Button disabled={disabled} onClick={() => void store.refresh()}>
                            {translate('components.assistant.assistant.execution.panel.e770b51f')}
                        </Button>
                    )
                }
            >
                <p>
                    {translate('components.assistant.assistant.execution.panel.58373c1b', {
                        p0: quoteReceipt.result.quote.quotedUpperBound,
                        p1: i18n.formatDate(quoteReceipt.result.quote.expiresAt)
                    })}
                </p>
                <p>{translate('components.assistant.assistant.execution.panel.b5741dc4')}</p>
            </AssistantConfirmationSection>
        )
    const requestOperationQuote = () => {
        if (canRequote)
            void store.requestOperationQuote(
                snapshot,
                referenceActive ? referenceChallenge!.referenceRevalidationToken : undefined
            )
    }

    const automaticOwner =
        store.hasAutomaticIntent(snapshot) &&
        !store.getSnapshot().automaticNotice &&
        !assistantBudgetRecoveryHeld(store, snapshot, budget)
    if (conversational) {
        if (operationAccepted)
            return withRecovery(
                <p className="assistant-inline-status" role="status">
                    {translate('components.assistant.assistant.execution.panel.074ca526')}
                </p>
            )
        if (planAccepted && !approval)
            return withRecovery(
                <p className="assistant-inline-status" role="status">
                    {translate('components.assistant.assistant.execution.panel.7f3371a8')}
                </p>
            )
        if (plan?.replanRequired)
            return withRecovery(
                <p
                    className={`assistant-inline-error${presentation === 'canvas' ? ' canvas-assistant-status-shimmer' : ''}`}
                    role="status"
                >
                    {translate('components.assistant.assistant.execution.panel.2248a650')}
                </p>
            )
        if (!capabilities.executionAvailable && (plan || approval))
            return withRecovery(
                <p className="assistant-inline-error" role="status">
                    {capabilities.executionUnavailableReason ||
                        translate('components.assistant.assistant.execution.panel.c115358a')}
                </p>
            )
        if (
            plan &&
            !approval &&
            (budget?.mode || run.executionPreference) !== 'AUTO' &&
            plan.allowedActions.includes('APPROVE_PLAN')
        ) {
            const canConfirm =
                !planAccepted &&
                !plan.replanRequired &&
                run.status === 'WAITING_APPROVAL' &&
                !run.stopRequested &&
                capabilities.executionAvailable &&
                plan.allowedActions.includes('APPROVE_PLAN') &&
                /^[a-f0-9]{64}$/.test(plan.definitionDigest)
            const button = (
                <Button
                    type={presentation === 'canvas' ? 'primary' : 'default'}
                    disabled={disabled || !canConfirm}
                    onClick={confirmPlan}
                >
                    {translate('components.assistant.assistant.execution.panel.94a14ecf')}
                </Button>
            )
            return (
                <AssistantConfirmationSection
                    presentation={presentation}
                    label={translate('components.assistant.assistant.execution.panel.a33e2fc0')}
                    actions={
                        presentation === 'canvas' && (disabled || !canConfirm) ? (
                            <CanvasTooltip title={translate('components.assistant.assistant.execution.panel.cab6ebeb')}>
                                {button}
                            </CanvasTooltip>
                        ) : (
                            button
                        )
                    }
                >
                    <p role="status">
                        {recoveryNotice || translate('components.assistant.assistant.execution.panel.0240d525')}
                    </p>
                    {recoveryNotice ? (
                        <p>{translate('components.assistant.assistant.execution.panel.c90f5a1e')}</p>
                    ) : null}
                </AssistantConfirmationSection>
            )
        }
        if (!approval || !['QUOTED', 'INVALIDATED'].includes(approval.status)) return withRecovery(null)
        const amount = assistantConversationCharge(approval.maxCharge)
        if (
            !operationQuoteNeeded &&
            automaticOwner &&
            !assistantOperationNeedsMediaConfirmation(snapshot) &&
            (assistantBudgetUnits(approval.maxCharge) === 0n ||
                (budget?.mode === 'AUTO' &&
                    !budget.automaticForbiddenOperationKinds.includes(approval.operationKind || '')))
        )
            return canApprove || (presentation === 'canvas' && preparing) ? null : (
                <p className="assistant-inline-error" role="status">
                    {translate('components.assistant.assistant.execution.panel.6cfc6215')}
                </p>
            )
        const decline = (
            <Button
                type="text"
                disabled={disabled || !run.allowedActions.includes('STOP')}
                onClick={() => void store.control('stop')}
            >
                {translate('components.assistant.assistant.execution.panel.b849e17b')}
            </Button>
        )
        if (operationQuoteNeeded && scopeBlocked) {
            const sync = (
                <Button type="primary" disabled={disabled} onClick={() => void store.refresh()}>
                    {translate('components.assistant.assistant.execution.panel.e770b51f')}
                </Button>
            )
            return withRecovery(
                <AssistantConfirmationSection
                    presentation={presentation}
                    label={translate('components.assistant.assistant.execution.panel.035412e9')}
                    title={translate('components.assistant.assistant.execution.panel.8b4f78a7')}
                    role="alert"
                    approvalId={approval.approvalId}
                    actions={
                        <>
                            {sync}
                            {presentation === 'canvas' ? decline : null}
                        </>
                    }
                >
                    <div className="assistant-generation-confirmation-detail">
                        <span>
                            {quoteScopeRejected && sessionState.error
                                ? sessionState.error
                                : translate('components.assistant.assistant.execution.panel.cef10560')}
                        </span>
                        <span>{translate('components.assistant.assistant.execution.panel.4a8b62af')}</span>
                        {amount !== null ? (
                            <span>
                                {translate('components.assistant.assistant.execution.panel.53cf92c1')}
                                <strong className="assistant-generation-confirmation-amount">{amount}</strong>{' '}
                                {translate('components.assistant.assistant.execution.panel.26750350')}
                            </span>
                        ) : null}
                    </div>
                </AssistantConfirmationSection>
            )
        }
        if (operationQuoteNeeded) {
            const button = (
                <Button type="primary" disabled={!canRequote} onClick={requestOperationQuote}>
                    {quoteLabel}
                </Button>
            )
            return withRecovery(
                <AssistantConfirmationSection
                    presentation={presentation}
                    label={translate('components.assistant.assistant.execution.panel.2153c507')}
                    title={
                        referenceChallenge
                            ? translate('components.assistant.assistant.execution.panel.bc13aeef')
                            : translate('components.assistant.assistant.execution.panel.38e06cec')
                    }
                    approvalId={approval.approvalId}
                    actions={
                        <>
                            {presentation === 'canvas' && !canRequote ? (
                                <CanvasTooltip
                                    title={translate('components.assistant.assistant.execution.panel.c418cb85')}
                                >
                                    {button}
                                </CanvasTooltip>
                            ) : (
                                button
                            )}
                            {presentation === 'canvas' ? decline : null}
                        </>
                    }
                >
                    <div className="assistant-generation-confirmation-detail">
                        {amount !== null ? (
                            <span>
                                {translate('components.assistant.assistant.execution.panel.53cf92c1')}
                                <strong className="assistant-generation-confirmation-amount">{amount}</strong>{' '}
                                {translate('components.assistant.assistant.execution.panel.26750350')}
                            </span>
                        ) : null}
                        <span>{translate('components.assistant.assistant.execution.panel.ef6dea6a')}</span>
                    </div>
                    {referenceSummary}
                </AssistantConfirmationSection>
            )
        }
        const effect = assistantApprovalPromptEffect(snapshot, approval)
        const label = assistantApprovalContentLabel(approval)
        const title =
            approval.title && approval.title !== approval.toolCode && approval.title !== approval.skillCode
                ? approval.title
                : translate('components.assistant.assistant.execution.panel.2db1b1b9', {p0: label ?? ''})
        const mediaKind = assistantApprovalMediaKind(approval.mediaTypes)
        const confirmationTitle =
            mediaKind === 'image'
                ? translate('components.assistant.assistant.execution.panel.33c5f831')
                : mediaKind === 'video'
                  ? translate('components.assistant.assistant.execution.panel.9d70f727')
                  : title
        return withRecovery(
            <AssistantConfirmationSection
                presentation={presentation}
                label={translate('components.assistant.assistant.execution.panel.e406c4d0')}
                title={confirmationTitle}
                approvalId={approval.approvalId}
                modelCode={approval.modelCode}
                toolCode={approval.toolCode}
                detail={
                    effect ? (
                        <AssistantPromptAction
                            effect={effect}
                            onLocateTarget={onLocateTarget}
                            label={translate('components.assistant.assistant.execution.panel.249b18db')}
                        />
                    ) : null
                }
                actions={
                    <>
                        <Button
                            type="primary"
                            loading={confirming}
                            disabled={disabled || !canApprove || confirming}
                            onClick={approve}
                        >
                            {translate('components.assistant.assistant.execution.panel.e406c4d0')}
                        </Button>
                        {decline}
                    </>
                }
            >
                <div className="assistant-decision__cost">
                    {amount === null ? (
                        <span>{translate('components.assistant.assistant.execution.panel.83cb48aa')}</span>
                    ) : (
                        <>
                            <span>{translate('components.assistant.assistant.execution.panel.46142bc1')}</span>
                            <span>
                                <strong>{amount}</strong>{' '}
                                {translate('components.assistant.assistant.execution.panel.26750350')}
                            </span>
                        </>
                    )}
                </div>
                {confirming ? (
                    <p role="status" className="canvas-assistant-status-shimmer">
                        {translate('components.assistant.assistant.execution.panel.8ff02e8b')}
                    </p>
                ) : quoteReceipt ? (
                    <p role="status">{translate('components.assistant.assistant.execution.panel.b1ab3c57')}</p>
                ) : null}
                {!canApprove && !confirming ? (
                    <p
                        className={presentation === 'canvas' ? 'assistant-inline-status' : 'assistant-inline-error'}
                        role="status"
                    >
                        {presentation === 'canvas'
                            ? translate('components.assistant.assistant.execution.panel.9112941e')
                            : translate('components.assistant.assistant.execution.panel.1cce360a')}
                    </p>
                ) : null}
            </AssistantConfirmationSection>
        )
    }
    return (
        <>
            {plan ? (
                <section
                    aria-label={translate('components.assistant.assistant.execution.panel.80772f17')}
                    className="flex flex-col gap-2"
                >
                    <strong className="text-sm">
                        {translate('components.assistant.assistant.execution.panel.a08e2243', {
                            p0:
                                (plan.title || translate('components.assistant.assistant.execution.panel.80772f17')) ??
                                '',
                            p1: plan.revision ?? '',
                            p2: assistantExecutionStatus(plan.status) ?? ''
                        })}
                    </strong>
                    {plan.goal ? <p className="whitespace-pre-wrap text-sm leading-6">{plan.goal}</p> : null}
                    {plan.replanRequired ? (
                        <p role="status" className="text-xs">
                            {translate('components.assistant.assistant.execution.panel.6819d9d6')}
                        </p>
                    ) : null}
                    {plan.assumptions.length ? (
                        <details>
                            <summary className="cursor-pointer text-xs">
                                {translate('components.assistant.assistant.execution.panel.bcf4b34e')}
                            </summary>
                            <ul className="list-inside list-disc text-xs leading-6">
                                {plan.assumptions.map((value, i) => (
                                    <li key={i}>{value}</li>
                                ))}
                            </ul>
                        </details>
                    ) : null}
                    {plan.deliverables.length ? (
                        <div className="text-xs">
                            <span>{translate('components.assistant.assistant.execution.panel.51bb4d9d')}</span>
                            <ul className="list-inside list-disc leading-6">
                                {plan.deliverables.map((value, i) => (
                                    <li key={i}>{value}</li>
                                ))}
                            </ul>
                        </div>
                    ) : null}
                    <ol className="list-inside list-decimal space-y-2 text-xs leading-6">
                        {plan.steps.map((step) => {
                            const dependencyFailed = step.inputResolutionErrorCode === 'PLAN_DEPENDENCY_FAILED'
                            const operationTitle = assistantOperationTitle(step.operationKind)
                            return (
                                <li key={step.stableStepId}>
                                    {step.bindingCode
                                        ? translate(
                                              'components.assistant.assistant.execution.panel.operationWithDetail',
                                              {
                                                  p0: operationTitle,
                                                  p1: step.bindingCode
                                              }
                                          )
                                        : operationTitle}
                                    {dependencyFailed ? (
                                        <span className="block" role="status">
                                            {translate('components.assistant.assistant.execution.panel.ef2bc86f')}
                                        </span>
                                    ) : null}
                                    {!dependencyFailed && step.dependsOn.length ? (
                                        <span className="block">
                                            {translate('components.assistant.assistant.execution.panel.8eecf94b', {
                                                p0: step.dependsOn
                                                    .map((id) => {
                                                        const index = plan.steps.findIndex(
                                                            (item) => item.stableStepId === id
                                                        )
                                                        return index >= 0
                                                            ? String(index + 1)
                                                            : translate(
                                                                  'components.assistant.assistant.execution.panel.c9b941ba'
                                                              )
                                                    })
                                                    .join(translate('components.shared.bac0ba03'))
                                            })}
                                        </span>
                                    ) : null}
                                    {(step.inputArtifactBindings || []).length ? (
                                        <div
                                            className="rounded border border-[var(--ant-color-border-secondary)] p-2"
                                            aria-label={translate(
                                                'components.assistant.assistant.execution.panel.0928cc43'
                                            )}
                                        >
                                            <strong>
                                                {translate('components.assistant.assistant.execution.panel.b04e5730')}
                                            </strong>
                                            <ul className="list-inside list-disc">
                                                {step.inputArtifactBindings.map((binding, index) => {
                                                    const sourceIndex = plan.steps.findIndex(
                                                        (item) => item.stableStepId === binding.sourceStableStepId
                                                    )
                                                    const source = sourceIndex >= 0 ? plan.steps[sourceIndex] : null
                                                    return (
                                                        <li key={index} className="break-all">
                                                            {translate(
                                                                'components.assistant.assistant.execution.panel.7a056009',
                                                                {
                                                                    p0: source
                                                                        ? source.title
                                                                            ? translate(
                                                                                  'components.assistant.assistant.execution.panel.sourceStepWithTitle',
                                                                                  {
                                                                                      p0: sourceIndex + 1,
                                                                                      p1: source.title
                                                                                  }
                                                                              )
                                                                            : translate(
                                                                                  'components.assistant.assistant.execution.panel.sourceStep',
                                                                                  {p0: sourceIndex + 1}
                                                                              )
                                                                        : translate(
                                                                              'components.assistant.assistant.execution.panel.465ff9e2'
                                                                          ),
                                                                    p1: binding.sourceStableStepId,
                                                                    p2: binding.logicalArtifactId,
                                                                    p3: assistantArtifactLabel(binding.artifactType)
                                                                }
                                                            )}
                                                        </li>
                                                    )
                                                })}
                                            </ul>
                                            {!dependencyFailed ? (
                                                <p>
                                                    {step.inputResolutionErrorCode
                                                        ? translate(
                                                              'components.assistant.assistant.execution.panel.dc30b418'
                                                          )
                                                        : step.inputsResolved === true
                                                          ? translate(
                                                                'components.assistant.assistant.execution.panel.f79a0da8'
                                                            )
                                                          : translate(
                                                                'components.assistant.assistant.execution.panel.5206f465'
                                                            )}
                                                </p>
                                            ) : null}
                                        </div>
                                    ) : null}
                                    {(step.inputArtifactRefs || []).length ? (
                                        <details>
                                            <summary className="cursor-pointer">
                                                {translate('components.assistant.assistant.execution.panel.14feb919')}
                                            </summary>
                                            <ul>
                                                {step.inputArtifactRefs.map((ref) => (
                                                    <li key={ref} className="break-all">
                                                        {ref}
                                                    </li>
                                                ))}
                                            </ul>
                                        </details>
                                    ) : null}
                                    {step.inputsResolved === true && (step.resolvedInputArtifactRefs || []).length ? (
                                        <details>
                                            <summary className="cursor-pointer">
                                                {translate('components.assistant.assistant.execution.panel.f96d8606')}
                                            </summary>
                                            <ul>
                                                {step.resolvedInputArtifactRefs.map((ref) => (
                                                    <li key={ref} className="break-all">
                                                        {ref}
                                                    </li>
                                                ))}
                                            </ul>
                                        </details>
                                    ) : null}
                                    {step.maxAttempts && !dependencyFailed ? (
                                        <span className="block">
                                            {translate('components.assistant.assistant.execution.panel.e43eeb2b', {
                                                p0: step.maxAttempts ?? ''
                                            })}
                                        </span>
                                    ) : null}
                                </li>
                            )
                        })}
                    </ol>
                    {plan.completionCriteria.length ? (
                        <details>
                            <summary className="cursor-pointer text-xs">
                                {translate('components.assistant.assistant.execution.panel.cb401459')}
                            </summary>
                            <ul className="list-inside list-disc text-xs leading-6">
                                {plan.completionCriteria.map((item) => (
                                    <li key={item.criterionId}>{item.description}</li>
                                ))}
                            </ul>
                        </details>
                    ) : null}
                    {plan.allowedActions.includes('APPROVE_PLAN') ? (
                        <>
                            <p className="text-xs">
                                {translate('components.assistant.assistant.execution.panel.522bb6e2')}
                            </p>
                            <Button
                                type="primary"
                                disabled={
                                    disabled ||
                                    planAccepted ||
                                    !!plan.replanRequired ||
                                    run.status !== 'WAITING_APPROVAL' ||
                                    !capabilities.executionAvailable ||
                                    !/^[a-f0-9]{64}$/.test(plan.definitionDigest)
                                }
                                onClick={confirmPlan}
                            >
                                {translate('components.assistant.assistant.execution.panel.94a14ecf')}
                            </Button>
                        </>
                    ) : null}
                </section>
            ) : null}
            {approval ? (
                <section
                    aria-label={translate('components.assistant.assistant.execution.panel.7458d243')}
                    data-assistant-operation-approval-id={approval.approvalId}
                    data-assistant-operation-model-code={approval.modelCode}
                    data-assistant-operation-tool-code={approval.toolCode}
                    className="flex flex-col gap-2"
                >
                    <strong className="text-sm">
                        {approval.status === 'ACCEPTED'
                            ? translate('components.assistant.assistant.execution.panel.7825f5f7')
                            : translate('components.assistant.assistant.execution.panel.6d48ec20')}
                    </strong>
                    <p className="text-sm">
                        {approval.title
                            ? translate('components.assistant.assistant.execution.panel.operationWithDetail', {
                                  p0: assistantOperationTitle(approval.operationKind),
                                  p1: approval.title
                              })
                            : assistantOperationTitle(approval.operationKind)}
                    </p>
                    {approval.modelCode ? (
                        <p className="text-xs">
                            {translate('components.assistant.assistant.execution.panel.89e657a7', {
                                p0: approval.modelCode ?? ''
                            })}
                        </p>
                    ) : null}
                    {approval.toolCode || approval.skillCode ? (
                        <p className="text-xs">
                            {approval.toolCode
                                ? translate('components.assistant.assistant.execution.panel.toolName', {
                                      p0: approval.toolCode
                                  })
                                : translate('components.assistant.assistant.execution.panel.skillName', {
                                      p0: approval.skillCode
                                  })}
                        </p>
                    ) : null}
                    <p className="text-sm">
                        {translate('components.assistant.assistant.execution.panel.fe98b125')}
                        <strong>{approval.maxCharge}</strong>{' '}
                        {translate('components.assistant.assistant.execution.panel.f67a9422')}
                    </p>
                    {approval.expiresAt ? (
                        <p className="text-xs">
                            {translate('components.assistant.assistant.execution.panel.9fef12dc', {
                                p0: i18n.formatDate(approval.expiresAt)
                            })}
                        </p>
                    ) : null}
                    {approval.targetRefs.length ? (
                        <details>
                            <summary className="cursor-pointer text-xs">
                                {translate('components.assistant.assistant.execution.panel.09942dfa')}
                            </summary>
                            <ul className="list-inside list-disc text-xs leading-6">
                                {approval.targetRefs.map((ref, index) => (
                                    <li key={index} className="break-all">
                                        {JSON.stringify(ref)}
                                    </li>
                                ))}
                            </ul>
                        </details>
                    ) : null}
                    {operationAccepted ? (
                        <p role="status" className="text-xs">
                            {translate('components.assistant.assistant.execution.panel.074ca526')}
                        </p>
                    ) : scopeBlocked ? (
                        <p role="status" className="text-xs">
                            {translate('components.assistant.assistant.execution.panel.23e76408')}
                        </p>
                    ) : operationQuoteNeeded && ['QUOTED', 'INVALIDATED'].includes(approval.status) ? (
                        <>
                            <p role="status" className="text-xs">
                                {translate('components.assistant.assistant.execution.panel.1f260cac')}
                            </p>
                            {referenceSummary}
                            <Button disabled={!canRequote} onClick={requestOperationQuote}>
                                {quoteLabel}
                            </Button>
                        </>
                    ) : approval.status === 'QUOTED' ? (
                        <>
                            <Button type="primary" disabled={disabled || !canApprove} onClick={approve}>
                                {translate('components.assistant.assistant.execution.panel.b8d7b918')}
                            </Button>
                            {!canApprove ? (
                                <p role="status" className="text-xs">
                                    {translate('components.assistant.assistant.execution.panel.0577994a')}
                                </p>
                            ) : null}
                        </>
                    ) : (
                        <p role="status" className="text-xs">
                            {translate('components.assistant.assistant.execution.panel.b2ec722c', {
                                p0: assistantExecutionStatus(approval.status) ?? ''
                            })}
                        </p>
                    )}
                </section>
            ) : null}
            {!capabilities.executionAvailable && (plan || approval) ? (
                <p role="status" className="text-xs">
                    {capabilities.executionUnavailableReason ||
                        translate('components.assistant.assistant.execution.panel.fb840160')}
                </p>
            ) : null}
        </>
    )
}
