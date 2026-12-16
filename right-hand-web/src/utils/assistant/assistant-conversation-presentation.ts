import {translate as translateGlobal} from '@/locales'
import {computeResourceStatusMessage} from '@/utils/compute/resource-wait-message'
import {assistantTaskPhase} from './assistant-task-phase'
import type {
    AssistantArtifact,
    AssistantInputRequest,
    AssistantMessage,
    AssistantMessageReference,
    AssistantOperationApproval,
    AssistantRunStep,
    AssistantSessionSnapshot,
    AssistantTask
} from '@/types/assistant-api'
import type {AssistantTargetEffect} from '@/types/assistant-effects'
import {canLocateAssistantEffect} from './assistant-effects'
import {assistantBudgetUnits} from './assistant-budget'
import {assistantOperationFailedPause} from './assistant-paused-resume'
import {assistantArtifactIsDeliverable} from './assistant-artifact-presentation'
import {assistantExecutionStatus, assistantOperationTitle} from './assistant-execution'

export const assistantConversationTerminal = (status: string): boolean =>
    [
        'COMPLETED',
        'SUCCEEDED',
        'FAILED',
        'STOPPED',
        'CANCELLED',
        'FAILED_PRETASK',
        'CANCELLED_PRETASK',
        'SKIPPED'
    ].includes(status)

export const assistantConversationReconciling = (status?: string, providerAcceptanceState?: string): boolean =>
    status === 'RECONCILING' || providerAcceptanceState === 'UNKNOWN'

const reconciliationSubjectKeys: Record<string, string> = {
    'studio.model.query': 'components.supporting.assistant.presentation.subject.model',
    'studio.skill.resolve-version': 'components.supporting.assistant.presentation.subject.skill_version',
    'studio.skill.read-resource': 'components.supporting.assistant.presentation.subject.skill_file',
    'studio.agent.resolve-version': 'components.supporting.assistant.presentation.subject.agent_version',
    'studio.agent.read-resource': 'components.supporting.assistant.presentation.subject.agent_file',
    'studio.previz.preview': 'components.supporting.assistant.presentation.subject.previz_preview',
    'studio.previz.render-preview': 'components.supporting.assistant.presentation.subject.previz_preview',
    'studio.previz.build': 'components.supporting.assistant.presentation.subject.previz_build',
    'studio.previz.build-scoped': 'components.supporting.assistant.presentation.subject.previz_build',
    'canvas.node.read': 'components.supporting.assistant.presentation.subject.canvas_node',
    'canvas.project.read': 'components.supporting.assistant.presentation.subject.project',
    'canvas.story.project.inspect': 'components.supporting.assistant.presentation.subject.story_project',
    'canvas.story.source.read': 'components.supporting.assistant.presentation.subject.story_source',
    'canvas.story.artifact.read': 'components.supporting.assistant.presentation.subject.story_content'
}

export function assistantConversationReconciliationLabel(step?: AssistantRunStep): string {
    const resourceStatus = computeResourceStatusMessage(step)
    if (resourceStatus) return resourceStatus
    const subjectKey = reconciliationSubjectKeys[step?.toolCode || '']
    const subject = subjectKey ? translateGlobal(subjectKey) : undefined
    return translateGlobal('components.supporting.utils.assistant.assistant.conversation.presentation.2e06c7c7', {
        p0:
            (subject ||
                translateGlobal(
                    'components.supporting.utils.assistant.assistant.conversation.presentation.f8ab5f1c'
                )) ??
            ''
    })
}

export function assistantConversationActiveAnalysis(snapshot: AssistantSessionSnapshot): AssistantRunStep | undefined {
    return [...snapshot.steps]
        .reverse()
        .find(
            (step) =>
                (step.stepKind === 'MAIN_AGENT' || step.operationKind === 'ASSISTANT_DECISION') &&
                !assistantConversationTerminal(step.status) &&
                step.status !== 'DECISION_READY'
        )
}

export function assistantConversationAnalysisTask(
    snapshot: AssistantSessionSnapshot,
    step?: AssistantRunStep
): AssistantTask | undefined {
    return step?.mediaTaskId
        ? snapshot.tasks.find((task) => task.taskId === step.mediaTaskId && task.stepId === step.stepId)
        : undefined
}

export function assistantConversationThinkingLive(
    snapshot: AssistantSessionSnapshot,
    streamLive: boolean,
    reasoningText: string
): boolean {
    const run = snapshot.activeRun
    if (
        !run ||
        !streamLive ||
        !reasoningText.trim() ||
        assistantConversationTerminal(run.status) ||
        ['WAITING_INPUT', 'WAITING_APPROVAL', 'PAUSED', 'PAUSING', 'RECONCILING', 'STOPPING'].includes(run.status) ||
        run.stopRequested
    )
        return false
    const step = assistantConversationActiveAnalysis(snapshot)
    if (step?.providerAcceptanceState === 'UNKNOWN' || step?.status === 'RECONCILING') return false
    const task = assistantConversationAnalysisTask(snapshot, step)
    return task?.status !== 'QUEUED' && (!task || !assistantConversationTerminal(task.status))
}

export function assistantConversationContextBlocked(snapshot: AssistantSessionSnapshot): boolean {
    if (
        snapshot.activeRun?.status === 'PAUSED' &&
        snapshot.activeRun.pauseReason === 'OPERATION_PREPARATION_REJECTED' &&
        snapshot.plan?.status === 'APPROVED'
    ) {
        const latest = [...snapshot.steps].reverse().find((step) => step.planRevision === snapshot.plan?.revision)
        if (
            latest?.status === 'FAILED_PRETASK' &&
            latest.providerAcceptanceState === 'NOT_SUBMITTED' &&
            latest.errorCode === 'TOOL_PREPARATION_REFERENCE_CONTEXT_INVALID'
        )
            return true
    }
    const step = assistantConversationActiveAnalysis(snapshot)
    return (
        snapshot.activeRun?.status === 'PAUSED' &&
        snapshot.activeRun.nextAction === 'REPLANNING_REQUIRED' &&
        step?.status === 'READY' &&
        !step.mediaTaskId &&
        ['ASSISTANT_CONTEXT_STALE', 'ASSISTANT_SCOPE_DENIED'].includes(step.errorCode || '')
    )
}

export function assistantConversationOperationFailed(snapshot: AssistantSessionSnapshot): boolean {
    return assistantOperationFailedPause(snapshot)
}

export function assistantContextRecoveryAction(
    snapshot: AssistantSessionSnapshot
): 'REFRESH' | 'END_QUESTION' | 'UNAVAILABLE' {
    const run = snapshot.activeRun
    if (!run || run.stopRequested) return 'UNAVAILABLE'
    if (['WAITING_APPROVAL', 'PAUSED'].includes(run.status)) return 'REFRESH'
    return run.status === 'WAITING_INPUT' && run.allowedActions.includes('STOP') ? 'END_QUESTION' : 'UNAVAILABLE'
}

export function assistantConversationLatestStepFailed(snapshot: AssistantSessionSnapshot): boolean {
    const latest = snapshot.steps.at(-1)
    return !!latest && ['FAILED', 'FAILED_PRETASK'].includes(latest.status)
}

export function assistantConversationPreparingAutomatically(run?: AssistantSessionSnapshot['activeRun']): boolean {
    return (
        run?.status === 'WAITING_APPROVAL' &&
        run.automaticTextExecution === true &&
        ['INITIAL_PLANNING_REQUIRED', 'REPLANNING_REQUIRED', 'CONTINUE_AGENT_REQUIRED'].includes(run.nextAction || '')
    )
}

export function assistantConversationRunStage(
    snapshot: AssistantSessionSnapshot,
    thinkingLive: boolean,
    hasReasoning: boolean,
    analysisStreamStatus?: 'COMPLETED' | 'FAILED' | 'STOPPED'
): string {
    const run = snapshot.activeRun
    if (!run)
        return translateGlobal('components.supporting.utils.assistant.assistant.conversation.presentation.c60cb50f')
    if (run.status === 'STOPPED' || run.status === 'CANCELLED')
        return translateGlobal('components.supporting.utils.assistant.assistant.conversation.presentation.25ede959')
    if (run.status === 'FAILED')
        return translateGlobal('components.supporting.utils.assistant.assistant.conversation.presentation.ea47bbbe')
    if (['COMPLETED', 'SUCCEEDED'].includes(run.status))
        return translateGlobal('components.supporting.utils.assistant.assistant.conversation.presentation.7b0fa731')
    if (run.status === 'WAITING_INPUT')
        return translateGlobal('components.supporting.utils.assistant.assistant.conversation.presentation.fed3e0cd')
    if (run.status === 'WAITING_APPROVAL') {
        if (assistantConversationPreparingAutomatically(run))
            return translateGlobal('components.supporting.utils.assistant.assistant.conversation.presentation.a489d841')
        if (run.nextAction === 'REPLANNING_REQUIRED')
            return translateGlobal('components.supporting.utils.assistant.assistant.conversation.presentation.3e7bf287')
        if (run.nextAction === 'CONTINUE_AGENT_REQUIRED') {
            return assistantConversationLatestStepFailed(snapshot)
                ? translateGlobal('components.supporting.utils.assistant.assistant.conversation.presentation.4321f6d0')
                : translateGlobal('components.supporting.utils.assistant.assistant.conversation.presentation.f4147d48')
        }
        return snapshot.approval?.status === 'QUOTED'
            ? translateGlobal('components.supporting.utils.assistant.assistant.conversation.presentation.05371da3')
            : translateGlobal('components.supporting.utils.assistant.assistant.conversation.presentation.f4147d48')
    }
    if (run.status === 'PAUSED')
        return assistantConversationContextBlocked(snapshot)
            ? translateGlobal('components.supporting.utils.assistant.assistant.conversation.presentation.29637a1a')
            : assistantConversationOperationFailed(snapshot)
              ? translateGlobal('components.supporting.utils.assistant.assistant.conversation.presentation.9047e6e3')
              : translateGlobal('components.supporting.utils.assistant.assistant.conversation.presentation.8e042318')
    if (run.status === 'PAUSING')
        return translateGlobal('components.supporting.utils.assistant.assistant.conversation.presentation.be06b797')
    if (run.status === 'RECONCILING')
        return assistantConversationReconciliationLabel(
            [...snapshot.steps]
                .reverse()
                .find((step) => assistantConversationReconciling(step.status, step.providerAcceptanceState))
        )
    if (run.status === 'STOPPING' || run.stopRequested)
        return translateGlobal('components.supporting.utils.assistant.assistant.conversation.presentation.e539d8a7')
    const analysis = assistantConversationActiveAnalysis(snapshot)
    if (assistantConversationReconciling(analysis?.status, analysis?.providerAcceptanceState))
        return assistantConversationReconciliationLabel(analysis)
    const task = assistantConversationAnalysisTask(snapshot, analysis)
    if (task?.status === 'QUEUED')
        return translateGlobal('components.supporting.utils.assistant.assistant.conversation.presentation.494173e3')
    if (task && assistantConversationTerminal(task.status))
        return ['SUCCEEDED', 'COMPLETED'].includes(task.status)
            ? translateGlobal('components.supporting.utils.assistant.assistant.conversation.presentation.6a38cd30')
            : translateGlobal('components.supporting.utils.assistant.assistant.conversation.presentation.1603b7fe')
    if (analysisStreamStatus === 'FAILED')
        return translateGlobal('components.supporting.utils.assistant.assistant.conversation.presentation.ef359d9c')
    if (analysisStreamStatus === 'STOPPED')
        return translateGlobal('components.supporting.utils.assistant.assistant.conversation.presentation.78bab95c')
    if (analysisStreamStatus === 'COMPLETED')
        return translateGlobal('components.supporting.utils.assistant.assistant.conversation.presentation.6a38cd30')
    if (analysis && !thinkingLive)
        return !analysis.mediaTaskId
            ? translateGlobal('components.supporting.utils.assistant.assistant.conversation.presentation.105f618a')
            : hasReasoning
              ? translateGlobal('components.supporting.utils.assistant.assistant.conversation.presentation.c92899b5')
              : translateGlobal('components.supporting.utils.assistant.assistant.conversation.presentation.44558549')
    return thinkingLive
        ? translateGlobal('components.supporting.utils.assistant.assistant.conversation.presentation.3f460800')
        : hasReasoning
          ? translateGlobal('components.supporting.utils.assistant.assistant.conversation.presentation.c92899b5')
          : snapshot.steps.length
            ? translateGlobal('components.supporting.utils.assistant.assistant.conversation.presentation.c60cb50f')
            : translateGlobal('components.supporting.utils.assistant.assistant.conversation.presentation.a489d841')
}

export function assistantConversationStepDisplay(
    step: AssistantRunStep,
    tasks: AssistantTask[],
    run?: AssistantSessionSnapshot['activeRun']
): {
    label: string
    state: 'active' | 'waiting' | 'complete' | 'failed'
    spinning: boolean
} {
    const title = assistantConversationStepTitle(step, tasks)
    const task = step.mediaTaskId
        ? tasks.find((item) => item.taskId === step.mediaTaskId && item.stepId === step.stepId)
        : undefined
    const failed =
        ['FAILED', 'FAILED_PRETASK'].includes(step.status) ||
        (!!task && ['FAILED', 'FAILED_PRETASK'].includes(task.status))
    if (failed)
        return {
            label:
                task &&
                ['FAILED', 'FAILED_PRETASK'].includes(task.status) &&
                !['FAILED', 'FAILED_PRETASK'].includes(step.status)
                    ? assistantConversationTaskTitle(task, [step]) + ' · ' + assistantExecutionStatus(task.status)
                    : title,
            state: 'failed',
            spinning: false
        }
    if (assistantConversationTerminal(step.status) || step.status === 'DECISION_READY')
        return {
            label: title,
            state: 'complete',
            spinning: false
        }
    if (assistantConversationReconciling(step.status, step.providerAcceptanceState))
        return {
            label: assistantConversationReconciliationLabel(step),
            state: 'waiting',
            spinning: false
        }
    const held =
        !run ||
        assistantConversationTerminal(run.status) ||
        ['PAUSED', 'WAITING_INPUT', 'WAITING_APPROVAL', 'STOPPING', 'PAUSING', 'RECONCILING'].includes(run.status) ||
        run.stopRequested
    if (held) {
        const label =
            task && assistantConversationTerminal(task.status)
                ? translateGlobal('components.supporting.utils.assistant.assistant.conversation.presentation.fdcac95e')
                : task
                  ? translateGlobal(
                        'components.supporting.utils.assistant.assistant.conversation.presentation.7abce95d'
                    )
                  : ['ASSISTANT_CONTEXT_STALE', 'ASSISTANT_SCOPE_DENIED'].includes(step.errorCode || '')
                    ? translateGlobal(
                          'components.supporting.utils.assistant.assistant.conversation.presentation.29637a1a'
                      )
                    : run && assistantConversationTerminal(run.status)
                      ? translateGlobal(
                            'components.supporting.utils.assistant.assistant.conversation.presentation.efcc8277'
                        )
                      : run?.status === 'WAITING_INPUT'
                        ? translateGlobal(
                              'components.supporting.utils.assistant.assistant.conversation.presentation.8549f47f'
                          )
                        : run?.status === 'WAITING_APPROVAL'
                          ? translateGlobal(
                                'components.supporting.utils.assistant.assistant.conversation.presentation.d8f864b1'
                            )
                          : translateGlobal(
                                'components.supporting.utils.assistant.assistant.conversation.presentation.b5e8c26d'
                            )
        return {label, state: 'waiting', spinning: false}
    }
    if (task && assistantConversationTerminal(task.status)) return {label: title, state: 'waiting', spinning: false}
    return {label: title, state: task?.status === 'QUEUED' ? 'waiting' : 'active', spinning: task?.status !== 'QUEUED'}
}

export function assistantConversationActivity(snapshot: AssistantSessionSnapshot): {
    step?: AssistantRunStep
    label: string
    spinning: boolean
} {
    const run = snapshot.activeRun
    const step = [...snapshot.steps]
        .reverse()
        .find((item) => !assistantConversationTerminal(item.status) && item.status !== 'DECISION_READY')
    if (assistantConversationPreparingAutomatically(run) && !run?.stopRequested)
        return {
            label: translateGlobal(
                'components.supporting.utils.assistant.assistant.conversation.presentation.a489d841'
            ),
            spinning: true
        }
    if (
        !run ||
        assistantConversationTerminal(run.status) ||
        ['WAITING_INPUT', 'WAITING_APPROVAL', 'PAUSED', 'PAUSING', 'STOPPING', 'RECONCILING'].includes(run.status) ||
        run.stopRequested
    ) {
        return {step, label: assistantConversationRunStage(snapshot, false, false), spinning: false}
    }
    if (!step)
        return {
            label: snapshot.steps.length
                ? translateGlobal('components.supporting.utils.assistant.assistant.conversation.presentation.9b9264ce')
                : translateGlobal('components.supporting.utils.assistant.assistant.conversation.presentation.65002ad8'),
            spinning: true
        }
    const display = assistantConversationStepDisplay(step, snapshot.tasks, run)
    if ((step.stepKind !== 'MAIN_AGENT' && step.operationKind !== 'ASSISTANT_DECISION') || !display.spinning)
        return {
            step,
            label: display.label,
            spinning: display.spinning
        }
    const preceding = snapshot.steps
        .slice(0, snapshot.steps.indexOf(step))
        .reverse()
        .find(
            (item) =>
                ['SUCCEEDED', 'COMPLETED', 'DECISION_READY'].includes(item.status) &&
                item.stepKind !== 'MAIN_AGENT' &&
                item.operationKind !== 'ASSISTANT_DECISION'
        )
    if (preceding?.stepKind === 'SKILL' || preceding?.operationKind === 'ASSISTANT_SKILL')
        return {
            step,
            label: translateGlobal(
                'components.supporting.utils.assistant.assistant.conversation.presentation.f1421453'
            ),
            spinning: true
        }
    const createdKind = assistantConversationNodeCreationKind(preceding?.toolCode)
    if (createdKind)
        return {
            step,
            label: translateGlobal(
                'components.supporting.utils.assistant.assistant.conversation.presentation.41801641',
                {p0: localizedMediaLabel(createdKind.toUpperCase()) ?? ''}
            ),
            spinning: true
        }
    if (preceding)
        return {
            step,
            label: translateGlobal(
                'components.supporting.utils.assistant.assistant.conversation.presentation.37337823'
            ),
            spinning: true
        }
    return {
        step,
        label: step.mediaTaskId
            ? translateGlobal('components.supporting.utils.assistant.assistant.conversation.presentation.5cc8b08e')
            : translateGlobal('components.supporting.utils.assistant.assistant.conversation.presentation.65002ad8'),
        spinning: true
    }
}

export function assistantMessageReferenceLabel(
    ref: Pick<AssistantMessageReference, 'label' | 'kind' | 'mediaKind'>
): string {
    if (typeof ref.label === 'string' && ref.label.trim()) return ref.label.trim()
    const labels = {
        TEXT: translateGlobal('components.supporting.utils.assistant.assistant.conversation.presentation.1b3614f6'),
        IMAGE: translateGlobal('components.supporting.utils.assistant.assistant.conversation.presentation.20cd08c7'),
        VIDEO: translateGlobal('components.supporting.utils.assistant.assistant.conversation.presentation.725005ce'),
        AUDIO: translateGlobal('components.supporting.utils.assistant.assistant.conversation.presentation.2d29f91c'),
        DOCUMENT: translateGlobal('components.supporting.utils.assistant.assistant.conversation.presentation.37d37ce7'),
        OTHER: translateGlobal('components.supporting.utils.assistant.assistant.conversation.presentation.2ae22b7a')
    }
    return ref.mediaKind
        ? labels[ref.mediaKind]
        : ref.kind === 'DOCUMENT'
          ? translateGlobal('components.supporting.utils.assistant.assistant.conversation.presentation.37d37ce7')
          : ref.kind === 'SCRIPT'
            ? translateGlobal('components.supporting.utils.assistant.assistant.conversation.presentation.5a39055b')
            : translateGlobal('components.supporting.utils.assistant.assistant.conversation.presentation.2ae22b7a')
}

export function assistantReferencePreviewUrl(value: unknown): string | undefined {
    if (typeof value !== 'string' || /[\u0000-\u0020\\]/.test(value) || !/^(https?:\/\/|\/(?!\/))/.test(value))
        return undefined
    try {
        const url = new URL(value, 'https://assistant.invalid')
        return ['http:', 'https:'].includes(url.protocol) && !url.username && !url.password ? value : undefined
    } catch {
        return undefined
    }
}

export function assistantConversationArtifactGroups(artifacts: AssistantArtifact[]): AssistantArtifact[][] {
    const groups: AssistantArtifact[][] = [],
        media = new Map<string, AssistantArtifact[]>()
    for (const artifact of artifacts) {
        if (!assistantArtifactIsDeliverable(artifact)) continue
        if (!artifact.producerRunId || !['IMAGE', 'VIDEO'].includes(artifact.type)) {
            groups.push([artifact])
            continue
        }
        const key = artifact.producerRunId + ':' + artifact.type
        const group = media.get(key)
        if (group) group.push(artifact)
        else {
            const next = [artifact]
            media.set(key, next)
            groups.push(next)
        }
    }
    return groups
}

export function assistantQuestionSummary(input: AssistantInputRequest): {question: string; answer: string}[] {
    if (!['SUBMITTED', 'CONSUMED'].includes(input.status)) return []
    return input.questions.map((question) => {
        const draft = input.drafts.find((item) => item.questionId === question.id)
        const choices =
            question.options
                ?.filter((option) => draft?.selectedOptionIds.includes(option.id))
                .map((option) => option.label) || []
        const answer = [...choices, draft?.freeText.trim()]
            .filter(Boolean)
            .join(translateGlobal('components.shared.9b091a81'))
        return {
            question: question.title,
            answer:
                answer ||
                translateGlobal('components.supporting.utils.assistant.assistant.conversation.presentation.e9d882f5')
        }
    })
}

export function assistantQuestionSummaryAnchor(
    input: AssistantInputRequest,
    messages: AssistantMessage[]
): {
    beforeMessageId?: string
    afterMessageId?: string
} {
    const ownMessages = messages.filter((message) => message.runId === input.runId)
    const completedAt = Date.parse(input.completedAt || '')
    if (Number.isFinite(completedAt)) {
        const following = ownMessages.find((message) => {
            const createdAt = Date.parse(message.createdAt || '')
            return (
                Number.isFinite(createdAt) &&
                (createdAt > completedAt || (createdAt === completedAt && message.role === 'assistant'))
            )
        })
        if (following) return {beforeMessageId: following.id}
    }
    return {afterMessageId: ownMessages.at(-1)?.id}
}

export function assistantConversationArtifactAnchor(
    artifact: AssistantArtifact,
    messages: AssistantMessage[]
): {
    beforeMessageId?: string
    afterMessageId?: string
} {
    if (!artifact.producerRunId) return {}
    const ownMessages = messages.filter((message) => message.runId === artifact.producerRunId)
    const createdAt = Date.parse(artifact.createdAt || '')
    if (Number.isFinite(createdAt)) {
        const following = ownMessages.find((message) => {
            const messageTime = Date.parse(message.createdAt || '')
            return Number.isFinite(messageTime) && messageTime >= createdAt && message.role === 'assistant'
        })
        if (following) return {beforeMessageId: following.id}
    }
    return {afterMessageId: ownMessages.at(-1)?.id}
}

export function assistantConversationCharge(value: string): string | null {
    if (assistantBudgetUnits(value) === null) return null
    return value.replace(/(\.\d*?[1-9])0+$/, '$1').replace(/\.0+$/, '')
}

const mediaLabelKeys: Record<string, string> = {
    IMAGE: 'components.supporting.assistant.media.image',
    VIDEO: 'components.supporting.assistant.media.video',
    AUDIO: 'components.supporting.assistant.media.audio',
    MUSIC: 'components.supporting.assistant.media.music',
    TEXT: 'components.supporting.assistant.media.text'
}

function localizedMediaLabel(kind: string): string | undefined {
    const key = mediaLabelKeys[kind]
    return key ? translateGlobal(key) : undefined
}

export function assistantApprovalContentLabel(approval: AssistantOperationApproval): string {
    const type = approval.mediaTypes.find((item) => mediaLabelKeys[item])
    return type
        ? localizedMediaLabel(type)!
        : approval.operationKind === 'ASSISTANT_SKILL'
          ? translateGlobal('components.supporting.utils.assistant.assistant.conversation.presentation.d9251f8e')
          : translateGlobal('components.supporting.utils.assistant.assistant.conversation.presentation.a4a629c4')
}

export function assistantApprovalPromptEffect(
    snapshot: AssistantSessionSnapshot,
    approval: AssistantOperationApproval
): AssistantTargetEffect | undefined {
    const refs = approval.targetRefs.filter(
        (ref) => ref.kind === 'FREE_CANVAS' && typeof ref.objectId === 'string' && typeof ref.workspaceId === 'string'
    )
    return snapshot.steps
        .flatMap((step) => step.effects)
        .find((effect) => {
            const ref = effect.resultTargetRef
            return (
                effect.effectKind === 'CREATED' &&
                canLocateAssistantEffect(effect) &&
                ref?.kind === 'FREE_CANVAS' &&
                refs.some(
                    (target) =>
                        target.objectId === ref.objectId &&
                        target.workspaceId === ref.workspaceId &&
                        (typeof target.projectId !== 'string' || target.projectId === ref.projectId)
                )
            )
        })
}

export function assistantConversationNodeCreationKind(toolCode?: string): string | undefined {
    return (
        /^canvas\.node\.create_(text|image|video|audio|music)$/.exec(toolCode || '')?.[1] ||
        /^canvas\.node\.create_(image|video)_with_settings$/.exec(toolCode || '')?.[1]
    )
}

export function assistantConversationStepTitle(step: AssistantRunStep, tasks: AssistantTask[] = []): string {
    const nodeKind = assistantConversationNodeCreationKind(step.toolCode)
    if (nodeKind)
        return translateGlobal('components.supporting.utils.assistant.assistant.conversation.presentation.8317f283', {
            p0: localizedMediaLabel(nodeKind.toUpperCase()) ?? '',
            p1:
                (['SUCCEEDED', 'COMPLETED'].includes(step.status)
                    ? translateGlobal(
                          'components.supporting.utils.assistant.assistant.conversation.presentation.56e8794f'
                      )
                    : assistantConversationTerminal(step.status)
                      ? assistantExecutionStatus(step.status)
                      : translateGlobal(
                            'components.supporting.utils.assistant.assistant.conversation.presentation.827cac3f'
                        )) ?? ''
        })
    if (step.stepKind === 'MAIN_AGENT' || step.operationKind === 'ASSISTANT_DECISION') {
        if (['SUCCEEDED', 'COMPLETED', 'DECISION_READY'].includes(step.status))
            return translateGlobal('components.supporting.utils.assistant.assistant.conversation.presentation.17869046')
        if (assistantConversationTerminal(step.status))
            return (
                translateGlobal('components.supporting.utils.assistant.assistant.conversation.presentation.a6192c3a') +
                assistantExecutionStatus(step.status)
            )
        if (assistantConversationReconciling(step.status, step.providerAcceptanceState))
            return assistantConversationReconciliationLabel(step)
        const task = step.mediaTaskId
            ? tasks.find((item) => item.taskId === step.mediaTaskId && item.stepId === step.stepId)
            : undefined
        if (task?.status === 'QUEUED')
            return translateGlobal('components.supporting.utils.assistant.assistant.conversation.presentation.1579b3c1')
        if (task && assistantConversationTerminal(task.status))
            return ['SUCCEEDED', 'COMPLETED'].includes(task.status)
                ? translateGlobal('components.supporting.utils.assistant.assistant.conversation.presentation.a4991cd5')
                : translateGlobal(
                      'components.supporting.utils.assistant.assistant.conversation.presentation.a6192c3a'
                  ) + assistantExecutionStatus(task.status)
        return translateGlobal('components.supporting.utils.assistant.assistant.conversation.presentation.a4991cd5')
    }
    if (step.stepKind === 'SKILL' || step.operationKind === 'ASSISTANT_SKILL')
        return `${assistantConversationTerminal(step.status) ? translateGlobal('components.supporting.utils.assistant.assistant.conversation.presentation.dce5ccd8') : translateGlobal('components.supporting.utils.assistant.assistant.conversation.presentation.a6b51d57')}${assistantConversationTerminal(step.status) ? ' · ' + assistantExecutionStatus(step.status) : ''}`
    const read = (
        {
            'studio.skill.read-resource': translateGlobal(
                'components.supporting.utils.assistant.assistant.conversation.presentation.dce5ccd8'
            ),
            'studio.agent.read-resource': translateGlobal(
                'components.supporting.utils.assistant.assistant.conversation.presentation.a4e6675c'
            ),
            'canvas.node.read': translateGlobal(
                'components.supporting.utils.assistant.assistant.conversation.presentation.35dc1f37'
            ),
            'canvas.project.read': translateGlobal(
                'components.supporting.utils.assistant.assistant.conversation.presentation.414063fa'
            ),
            'studio.model.query': translateGlobal(
                'components.supporting.utils.assistant.assistant.conversation.presentation.045a1f9d'
            )
        } as Record<string, string>
    )[step.toolCode || '']
    if (read)
        return ['SUCCEEDED', 'COMPLETED'].includes(step.status)
            ? translateGlobal('components.supporting.utils.assistant.assistant.conversation.presentation.ba0baa44', {
                  p0: read ?? ''
              })
            : assistantConversationTerminal(step.status)
              ? translateGlobal('components.supporting.utils.assistant.assistant.conversation.presentation.67893a2b', {
                    p0: read ?? '',
                    p1: assistantExecutionStatus(step.status) ?? ''
                })
              : translateGlobal('components.supporting.utils.assistant.assistant.conversation.presentation.1991891f', {
                    p0: read ?? ''
                })
    const action = (
        {
            'canvas.node.read': translateGlobal(
                'components.supporting.utils.assistant.assistant.conversation.presentation.ed754ea1'
            ),
            'canvas.node.patch': translateGlobal(
                'components.supporting.utils.assistant.assistant.conversation.presentation.d72c6734'
            ),
            'canvas.artifact.candidates': translateGlobal(
                'components.supporting.utils.assistant.assistant.conversation.presentation.57d9a1cf'
            ),
            'canvas.artifact.adopt': translateGlobal(
                'components.supporting.utils.assistant.assistant.conversation.presentation.ab2453b5'
            ),
            'canvas.media.generate_image': translateGlobal(
                'components.supporting.utils.assistant.assistant.conversation.presentation.33c5f831'
            ),
            'canvas.media.generate_image_with_parameters': translateGlobal(
                'components.supporting.utils.assistant.assistant.conversation.presentation.33c5f831'
            ),
            'canvas.media.generate_video': translateGlobal(
                'components.supporting.utils.assistant.assistant.conversation.presentation.9d70f727'
            ),
            'canvas.media.generate_audio': translateGlobal(
                'components.supporting.utils.assistant.assistant.conversation.presentation.60205842'
            ),
            'canvas.media.generate_music': translateGlobal(
                'components.supporting.utils.assistant.assistant.conversation.presentation.4da848e4'
            ),
            'creative.text.submit': translateGlobal(
                'components.supporting.utils.assistant.assistant.conversation.presentation.352b7ac1'
            ),
            'studio.previz.source-inspect': translateGlobal(
                'components.supporting.utils.assistant.assistant.conversation.presentation.b5db56cf'
            ),
            'studio.previz.source-read': translateGlobal(
                'components.supporting.utils.assistant.assistant.conversation.presentation.b7a562b9'
            ),
            'studio.previz.source-write': translateGlobal(
                'components.supporting.utils.assistant.assistant.conversation.presentation.0ca595b7'
            ),
            'studio.previz.source-edit': translateGlobal(
                'components.supporting.utils.assistant.assistant.conversation.presentation.3c411ef1'
            ),
            'studio.previz.source-read-page': translateGlobal(
                'components.supporting.utils.assistant.assistant.conversation.presentation.370b6c35'
            ),
            'studio.previz.source-list': translateGlobal(
                'components.supporting.utils.assistant.assistant.conversation.presentation.f15dba68'
            ),
            'studio.previz.source-glob': translateGlobal(
                'components.supporting.utils.assistant.assistant.conversation.presentation.42249927'
            ),
            'studio.previz.source-grep': translateGlobal(
                'components.supporting.utils.assistant.assistant.conversation.presentation.ce719e34'
            ),
            'studio.previz.progress-list': translateGlobal(
                'components.supporting.utils.assistant.assistant.conversation.presentation.77725a20'
            ),
            'studio.previz.preview': translateGlobal(
                'components.supporting.utils.assistant.assistant.conversation.presentation.ef49144e'
            ),
            'studio.previz.render-preview': translateGlobal(
                'components.supporting.utils.assistant.assistant.conversation.presentation.f73f0034'
            ),
            'studio.previz.build': translateGlobal(
                'components.supporting.utils.assistant.assistant.conversation.presentation.929d8622'
            )
        } as Record<string, string>
    )[step.toolCode || '']
    if (action) return action + ' · ' + assistantExecutionStatus(step.status)
    return assistantOperationTitle(step.operationKind) + ' · ' + assistantExecutionStatus(step.status)
}

export function assistantConversationTaskTitle(task: AssistantTask, steps: AssistantRunStep[]): string {
    const step = steps.find((item) => item.stepId === task.stepId && item.mediaTaskId === task.taskId)
    if (step?.stepKind === 'MAIN_AGENT' || step?.operationKind === 'ASSISTANT_DECISION')
        return translateGlobal('components.supporting.utils.assistant.assistant.conversation.presentation.c255d3bd')
    return (
        (localizedMediaLabel(task.mediaType || '') ||
            translateGlobal('components.supporting.utils.assistant.assistant.conversation.presentation.a4a629c4')) +
        translateGlobal('components.supporting.utils.assistant.assistant.conversation.presentation.cf9c3c3d')
    )
}

export function assistantConversationTaskReconciling(task: AssistantTask, steps: AssistantRunStep[] = []): boolean {
    if (assistantConversationTerminal(task.status)) return false
    const step = steps.find((item) => item.stepId === task.stepId && item.mediaTaskId === task.taskId)
    return (
        assistantConversationReconciling(task.status) ||
        Boolean(step && assistantConversationReconciling(step.status, step.providerAcceptanceState))
    )
}

export function assistantConversationProgress(task: AssistantTask, steps: AssistantRunStep[] = []): number | null {
    if (assistantConversationTaskReconciling(task, steps)) return null
    return typeof task.progress === 'number' &&
        Number.isFinite(task.progress) &&
        task.progress >= 0 &&
        task.progress <= 100
        ? task.progress
        : null
}

export function assistantConversationStage(stage?: string, eventType?: string): string | null {
    const labels: Record<string, string> = {
        PLANNING: translateGlobal('components.supporting.utils.assistant.assistant.conversation.presentation.5840346f'),
        ANALYZING: translateGlobal(
            'components.supporting.utils.assistant.assistant.conversation.presentation.44558549'
        ),
        THINKING: translateGlobal('components.supporting.utils.assistant.assistant.conversation.presentation.3f460800'),
        PREPARING: translateGlobal(
            'components.supporting.utils.assistant.assistant.conversation.presentation.de0b21c5'
        ),
        PROMPT_PROCESSING: translateGlobal(
            'components.supporting.utils.assistant.assistant.conversation.presentation.ed195353'
        ),
        QUEUED: translateGlobal('components.supporting.utils.assistant.assistant.conversation.presentation.10620483'),
        GENERATING: translateGlobal(
            'components.supporting.utils.assistant.assistant.conversation.presentation.e7131d3e'
        ),
        PROCESSING: translateGlobal(
            'components.supporting.utils.assistant.assistant.conversation.presentation.e7131d3e'
        ),
        UPLOADING: translateGlobal(
            'components.supporting.utils.assistant.assistant.conversation.presentation.e673e7f3'
        ),
        SAVING: translateGlobal('components.supporting.utils.assistant.assistant.conversation.presentation.84766d5b'),
        COMPLETED: translateGlobal(
            'components.supporting.utils.assistant.assistant.conversation.presentation.f758148b'
        ),
        SUCCEEDED: translateGlobal(
            'components.supporting.utils.assistant.assistant.conversation.presentation.f758148b'
        ),
        MAIN_AGENT_STARTED: translateGlobal(
            'components.supporting.utils.assistant.assistant.conversation.presentation.44558549'
        ),
        MAIN_AGENT_COMPLETED: translateGlobal(
            'components.supporting.utils.assistant.assistant.conversation.presentation.5c44b8e1'
        ),
        SKILL_STARTED: translateGlobal(
            'components.supporting.utils.assistant.assistant.conversation.presentation.a6b51d57'
        ),
        SKILL_COMPLETED: translateGlobal(
            'components.supporting.utils.assistant.assistant.conversation.presentation.cd69df12'
        ),
        TOOL_STARTED: translateGlobal(
            'components.supporting.utils.assistant.assistant.conversation.presentation.5e26c101'
        ),
        TOOL_COMPLETED: translateGlobal(
            'components.supporting.utils.assistant.assistant.conversation.presentation.bb206252'
        ),
        INPUT_CREATED: translateGlobal(
            'components.supporting.utils.assistant.assistant.conversation.presentation.d16a041f'
        ),
        INPUT_SUBMITTED: translateGlobal(
            'components.supporting.utils.assistant.assistant.conversation.presentation.5d0cba17'
        ),
        TASK_QUEUED: translateGlobal(
            'components.supporting.utils.assistant.assistant.conversation.presentation.58540859'
        ),
        TASK_STARTED: translateGlobal(
            'components.supporting.utils.assistant.assistant.conversation.presentation.e7131d3e'
        ),
        TASK_COMPLETED: translateGlobal(
            'components.supporting.utils.assistant.assistant.conversation.presentation.926965dd'
        )
    }
    if (stage && labels[stage]) return labels[stage]
    if (eventType && labels[eventType]) return labels[eventType]
    return null
}

export function assistantConversationTaskStatus(task: AssistantTask, steps: AssistantRunStep[] = []): string {
    if (['SUCCEEDED', 'COMPLETED'].includes(task.status))
        return translateGlobal('components.supporting.utils.assistant.assistant.conversation.presentation.b3e8f1f6')
    if (['FAILED', 'FAILED_PRETASK'].includes(task.status))
        return translateGlobal('components.supporting.utils.assistant.assistant.conversation.presentation.f133f05a')
    if (['CANCELLED', 'CANCELLED_PRETASK'].includes(task.status))
        return translateGlobal('components.supporting.utils.assistant.assistant.conversation.presentation.212e800b')
    if (task.status === 'STOPPED')
        return translateGlobal('components.supporting.utils.assistant.assistant.conversation.presentation.25ede959')
    if (assistantConversationTaskReconciling(task, steps))
        return translateGlobal('components.supporting.utils.assistant.assistant.conversation.presentation.d912965a')
    return (
        assistantConversationStage(task.stage) ||
        assistantTaskPhase(task) ||
        (['PENDING', 'QUEUED'].includes(task.status)
            ? translateGlobal('components.supporting.utils.assistant.assistant.conversation.presentation.0eddabe7')
            : assistantExecutionStatus(task.status))
    )
}
