import {translate as translateGlobal} from '@/locales'
import type {
    AssistantAnswerDraft,
    AssistantDraftPatch,
    AssistantInputRequest,
    AssistantQuestion
} from '@/types/assistant-api'

export function emptyAssistantAnswer(questionId: string): AssistantAnswerDraft {
    return {questionId, revision: 0, selectedOptionIds: [], freeText: '', state: 'UNANSWERED'}
}

export function assistantAnswerValue(
    question: AssistantQuestion,
    previous: AssistantAnswerDraft,
    patch: Partial<AssistantAnswerDraft>
): AssistantAnswerDraft {
    const next = {...previous, ...patch, questionId: question.id}
    next.selectedOptionIds = [...new Set(next.selectedOptionIds)]
    next.state =
        next.selectedOptionIds.length || next.freeText.trim()
            ? assistantAnswerComplete(question, next)
                ? 'ANSWERED'
                : 'PARTIAL'
            : 'UNANSWERED'
    return next
}

export function toggleAssistantOption(
    question: AssistantQuestion,
    answer: AssistantAnswerDraft,
    optionId: string
): AssistantAnswerDraft {
    if (question.kind !== 'multi') return assistantAnswerValue(question, answer, {selectedOptionIds: [optionId]})
    const selected = answer.selectedOptionIds.includes(optionId)
    const option = question.options?.find((item) => item.id === optionId)
    const ids = selected
        ? answer.selectedOptionIds.filter((id) => id !== optionId)
        : option?.exclusive
          ? [optionId]
          : [
                ...answer.selectedOptionIds.filter(
                    (id) => !question.options?.find((item) => item.id === id)?.exclusive
                ),
                optionId
            ]
    return assistantAnswerValue(question, answer, {selectedOptionIds: ids})
}

export function assistantAnswerError(question: AssistantQuestion, answer: AssistantAnswerDraft): string | null {
    const count = answer.selectedOptionIds.length
    const text = answer.freeText.trim()
    const choiceQuestion = question.kind === 'single' || question.kind === 'multi'
    if (question.required && !count && !text)
        return translateGlobal('components.supporting.utils.assistant.assistant.questions.a8806910')
    if (choiceQuestion) {
        if (text && !question.allowFreeText)
            return translateGlobal('components.supporting.utils.assistant.assistant.questions.099674f2')
        const minimum = question.minSelected ?? (question.required ? 1 : 0)
        if ((question.required || count > 0 || !!text) && count < minimum)
            return translateGlobal('components.supporting.utils.assistant.assistant.questions.58427e60', {
                p0: minimum ?? ''
            })
        if (question.maxSelected != null && count > question.maxSelected)
            return translateGlobal('components.supporting.utils.assistant.assistant.questions.2ecc046b', {
                p0: question.maxSelected ?? ''
            })
    }
    if (answer.selectedOptionIds.some((id) => !question.options?.some((option) => option.id === id)))
        return translateGlobal('components.supporting.utils.assistant.assistant.questions.b09b3277')
    if (question.kind === 'single' && count > 1)
        return translateGlobal('components.supporting.utils.assistant.assistant.questions.6d43f294')
    if (question.kind === 'multi') {
        if (
            count > 1 &&
            answer.selectedOptionIds.some((id) => question.options?.find((option) => option.id === id)?.exclusive)
        )
            return translateGlobal('components.supporting.utils.assistant.assistant.questions.c8553b58')
    }
    if (question.maxLength != null && answer.freeText.length > question.maxLength)
        return translateGlobal('components.supporting.utils.assistant.assistant.questions.5ac271c5', {
            p0: question.maxLength ?? ''
        })
    if (text && question.kind === 'number') {
        const value = Number(text)
        if (!Number.isFinite(value))
            return translateGlobal('components.supporting.utils.assistant.assistant.questions.372fb46a')
        if (question.min != null && value < question.min)
            return translateGlobal('components.supporting.utils.assistant.assistant.questions.b112f31c', {
                p0: question.min ?? ''
            })
        if (question.max != null && value > question.max)
            return translateGlobal('components.supporting.utils.assistant.assistant.questions.22bc0622', {
                p0: question.max ?? ''
            })
    }
    return null
}

export function assistantAnswerRequestsPause(question: AssistantQuestion, answer: AssistantAnswerDraft): boolean {
    const selected = new Set(answer.selectedOptionIds)
    return Boolean(question.options?.some((option) => selected.has(option.id) && option.controlAction === 'PAUSE_RUN'))
}

export function assistantDraftPatch(answer: AssistantAnswerDraft): AssistantDraftPatch {
    return {
        questionId: answer.questionId,
        expectedDraftRevision: answer.revision,
        selectedOptionIds: answer.selectedOptionIds,
        freeText: answer.freeText,
        state: answer.state
    }
}

export function assistantQuestionEditable(request: AssistantInputRequest): boolean {
    return request.status === 'OPEN' || request.status === 'DRAFTING'
}

export function assistantAnswerComplete(question: AssistantQuestion, answer: AssistantAnswerDraft): boolean {
    return (
        Boolean(answer.selectedOptionIds.length || answer.freeText.trim()) &&
        assistantAnswerError(question, answer) === null
    )
}
