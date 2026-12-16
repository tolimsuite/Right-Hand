'use client'

import {useTranslation} from '@/locales'
import {useEffect, useRef, useState} from 'react'
import {ArrowLeftOutlined, ArrowRightOutlined, CheckOutlined} from '@ant-design/icons'
import type {AssistantInputRequest} from '@/types/assistant-api'
import type {AssistantSessionStore} from '@/utils/assistant/assistant-session-store'
import {useAssistantQuestionDrafts} from '@/hooks/assistant/use-assistant-question-drafts'
import {
    assistantAnswerComplete,
    assistantAnswerRequestsPause,
    assistantAnswerValue,
    assistantQuestionEditable,
    emptyAssistantAnswer,
    toggleAssistantOption
} from '@/utils/assistant/assistant-questions'
import {CanvasTooltip as StudioCanvasTooltip} from '@/components/canvas/chrome/canvas-tooltip'
import {StudioCanvasAssistantAction, StudioCanvasAssistantTurn} from './studio-canvas-assistant-turn'

export function StudioCanvasAssistantQuestion({
    input,
    store,
    busy
}: {
    input: AssistantInputRequest
    store: AssistantSessionStore
    busy: boolean
}) {
    const translate = useTranslation()
    const draft = useAssistantQuestionDrafts(input, store)
    const heading = useRef<HTMLHeadingElement>(null)
    const [expandedQuestion, setExpandedQuestion] = useState('')
    const index = Math.max(
        0,
        input.questions.findIndex((item) => item.id === draft.cursor)
    )
    const question = input.questions[index]
    const answer = question ? draft.answers[question.id] || emptyAssistantAnswer(question.id) : null
    const requestsPause = Boolean(question && answer && assistantAnswerRequestsPause(question, answer))
    const editable =
        draft.writable && assistantQuestionEditable(input) && !busy && !draft.acting && !draft.suspendPending
    const retryingPause = requestsPause && draft.suspendPending
    const pauseBlocked = retryingPause
        ? busy ||
          draft.acting ||
          draft.saving ||
          !!draft.conflicts.length ||
          !draft.writable ||
          !draft.suspendRetryReady
        : !editable || draft.saving || !!draft.conflicts.length || !!store.getSnapshot().pendingCommand
    const suspended = input.status === 'SUSPENDED'
    const complete = (id: string) => {
        const item = input.questions.find((row) => row.id === id)!
        return assistantAnswerComplete(item, draft.answers[id] || emptyAssistantAnswer(id))
    }
    const remaining = input.questions.find((item) => item.required && !complete(item.id))
    const next = input.questions.slice(index + 1).find((item) => !complete(item.id))
    const blocked = requestsPause
        ? pauseBlocked
        : !editable ||
          draft.saving ||
          !!draft.conflicts.length ||
          !!(question?.required && answer && !assistantAnswerComplete(question, answer))
    const reason = draft.conflicts.length
        ? translate('components.studio.shell.studio.canvas.assistant.question.d49e3715')
        : draft.saving
          ? translate('components.studio.shell.studio.canvas.assistant.question.c0faed44')
          : !editable
            ? translate('components.studio.shell.studio.canvas.assistant.question.3a871c79')
            : blocked
              ? translate('components.studio.shell.studio.canvas.assistant.question.a49d63bb')
              : undefined
    const advance = () => {
        if (blocked) return
        if (requestsPause) {
            void (retryingPause ? draft.retrySuspend() : draft.suspend())
            return
        }
        if (next) void draft.move(next.id)
        else if (remaining) void draft.move(remaining.id)
        else void draft.submit()
    }
    useEffect(() => {
        heading.current?.focus({preventScroll: true})
    }, [draft.cursor])
    if (!question || !answer)
        return <p role="status">{translate('components.studio.shell.studio.canvas.assistant.question.680d4493')}</p>
    const choice = Boolean(question.options?.length)
    const freeTextVisible = !choice || Boolean(answer.freeText) || expandedQuestion === question.id
    return (
        <StudioCanvasAssistantTurn
            label={translate('components.studio.shell.studio.canvas.assistant.question.f96f9c32')}
            className="canvas-assistant-question"
        >
            <div className="canvas-assistant-question__meta">
                <span>{translate('components.studio.shell.studio.canvas.assistant.question.bd22c317')}</span>
                <span>
                    {index + 1} / {input.questions.length}
                </span>
            </div>
            <div
                className="canvas-assistant-question__progress"
                aria-label={translate('components.studio.shell.studio.canvas.assistant.question.e6c2d788', {
                    p0: index + 1,
                    p1: input.questions.length
                })}
            >
                {input.questions.map((item) => (
                    <span
                        key={item.id}
                        className={item.id === question.id ? 'is-current' : complete(item.id) ? 'is-done' : ''}
                    />
                ))}
            </div>
            <h3 ref={heading} tabIndex={-1}>
                {question.title}
            </h3>
            {question.description ? <p className="canvas-assistant-muted">{question.description}</p> : null}
            <fieldset disabled={!editable} className="canvas-assistant-question__answers">
                <legend className="sr-only">{question.title}</legend>
                {question.options?.map((option, optionIndex) => (
                    <label
                        key={option.id}
                        className={`canvas-assistant-choice${answer.selectedOptionIds.includes(option.id) ? ' is-selected' : ''}`}
                    >
                        <input
                            type={question.kind === 'multi' ? 'checkbox' : 'radio'}
                            name={`canvas-${input.requestId}-${question.id}`}
                            checked={answer.selectedOptionIds.includes(option.id)}
                            onChange={() => draft.edit(toggleAssistantOption(question, answer, option.id))}
                        />
                        <span className="canvas-assistant-choice__key" aria-hidden>
                            {answer.selectedOptionIds.includes(option.id) ? (
                                <CheckOutlined />
                            ) : (
                                String.fromCharCode(65 + optionIndex)
                            )}
                        </span>
                        <span className="canvas-assistant-choice__text">
                            {option.label}
                            {option.description ? <small>{option.description}</small> : null}
                        </span>
                    </label>
                ))}
                {question.allowFreeText || ['text', 'textarea', 'number'].includes(question.kind) ? (
                    freeTextVisible ? (
                        <label className="canvas-assistant-answer-text">
                            <span>
                                {question.required && !choice
                                    ? translate('components.studio.shell.studio.canvas.assistant.question.b3ecde41')
                                    : choice
                                      ? translate('components.studio.shell.studio.canvas.assistant.question.03f3f4c5')
                                      : translate('components.studio.shell.studio.canvas.assistant.question.6327e076')}
                            </span>
                            {question.kind === 'number' ? (
                                <input
                                    type="number"
                                    value={answer.freeText}
                                    min={question.min}
                                    max={question.max}
                                    onChange={(event) =>
                                        draft.edit(
                                            assistantAnswerValue(question, answer, {freeText: event.target.value})
                                        )
                                    }
                                />
                            ) : (
                                <textarea
                                    rows={3}
                                    value={answer.freeText}
                                    maxLength={question.maxLength}
                                    placeholder={
                                        choice
                                            ? translate(
                                                  'components.studio.shell.studio.canvas.assistant.question.725d1816'
                                              )
                                            : translate(
                                                  'components.studio.shell.studio.canvas.assistant.question.dfc767cc'
                                              )
                                    }
                                    onChange={(event) =>
                                        draft.edit(
                                            assistantAnswerValue(question, answer, {freeText: event.target.value})
                                        )
                                    }
                                />
                            )}
                        </label>
                    ) : (
                        <button
                            type="button"
                            className="canvas-assistant-text-link"
                            onClick={() => setExpandedQuestion(question.id)}
                        >
                            {translate('components.studio.shell.studio.canvas.assistant.question.1f14a6f0')}
                        </button>
                    )
                ) : null}
            </fieldset>
            {draft.conflicts.includes(question.id) ? (
                <div className="canvas-assistant-feedback" role="alert">
                    <p>{translate('components.studio.shell.studio.canvas.assistant.question.199a7aea')}</p>
                    <p>
                        {translate('components.studio.shell.studio.canvas.assistant.question.0e8658b0', {
                            p0:
                                draft.serverAnswers[question.id]?.freeText ||
                                question.options
                                    ?.filter((option) =>
                                        draft.serverAnswers[question.id]?.selectedOptionIds.includes(option.id)
                                    )
                                    .map((option) => option.label)
                                    .join(translate('components.shared.bac0ba03')) ||
                                translate('components.studio.shell.studio.canvas.assistant.question.8003f420')
                        })}
                    </p>
                    <div className="canvas-assistant-actions">
                        <StudioCanvasAssistantAction onClick={() => draft.resolveConflict(question.id, false)}>
                            {translate('components.studio.shell.studio.canvas.assistant.question.fe7d93d8')}
                        </StudioCanvasAssistantAction>
                        <StudioCanvasAssistantAction onClick={() => draft.resolveConflict(question.id, true)}>
                            {translate('components.studio.shell.studio.canvas.assistant.question.f7d5acdf')}
                        </StudioCanvasAssistantAction>
                    </div>
                </div>
            ) : null}
            {draft.error ? (
                <div className="canvas-assistant-feedback" role="alert">
                    <p>{draft.error}</p>
                    <StudioCanvasAssistantAction
                        disabled={!editable || draft.saving || !draft.dirtyCount}
                        onClick={() => void draft.flush()}
                    >
                        {translate('components.studio.shell.studio.canvas.assistant.question.9c65a408')}
                    </StudioCanvasAssistantAction>
                </div>
            ) : null}
            <div className="canvas-assistant-question__footer">
                <div className="canvas-assistant-question__secondary">
                    {index > 0 ? (
                        <StudioCanvasTooltip
                            title={translate('components.studio.shell.studio.canvas.assistant.question.75a29a8e')}
                        >
                            <button
                                type="button"
                                aria-label={translate(
                                    'components.studio.shell.studio.canvas.assistant.question.75a29a8e'
                                )}
                                className="canvas-assistant-back"
                                disabled={busy || draft.acting || draft.saving || draft.suspendPending}
                                onClick={() => void draft.move(input.questions[index - 1].id)}
                            >
                                <ArrowLeftOutlined aria-hidden />
                            </button>
                        </StudioCanvasTooltip>
                    ) : null}
                    <span role="status">
                        {[
                            draft.suspendPending
                                ? translate('components.studio.shell.studio.canvas.assistant.question.a8315931')
                                : draft.saving
                                  ? translate('components.studio.shell.studio.canvas.assistant.question.cd027a93')
                                  : draft.dirtyCount
                                    ? translate('components.studio.shell.studio.canvas.assistant.question.af56eb54')
                                    : !draft.writable
                                      ? translate('components.studio.shell.studio.canvas.assistant.question.ff2ba284')
                                      : answer.revision > 0
                                        ? translate('components.studio.shell.studio.canvas.assistant.question.3301b8f9')
                                        : translate(
                                              'components.studio.shell.studio.canvas.assistant.question.89f3cb42'
                                          ),
                            question.kind === 'multi'
                                ? translate('components.studio.shell.studio.canvas.assistant.question.44a4023b')
                                : !question.required
                                  ? translate('components.studio.shell.studio.canvas.assistant.question.a75db351')
                                  : ''
                        ]
                            .filter(Boolean)
                            .join(' · ')}
                    </span>
                </div>
                {suspended ? (
                    <StudioCanvasAssistantAction
                        primary
                        disabled={busy || !store.getSnapshot().snapshot?.activeRun?.allowedActions.includes('RESUME')}
                        reason={
                            busy
                                ? translate('components.studio.shell.studio.canvas.assistant.question.0e32be4a')
                                : undefined
                        }
                        onClick={() => void store.control('resume')}
                    >
                        {translate('components.studio.shell.studio.canvas.assistant.question.1c0c3c78')}
                        <ArrowRightOutlined aria-hidden />
                    </StudioCanvasAssistantAction>
                ) : (
                    <StudioCanvasAssistantAction primary disabled={blocked} reason={reason} onClick={advance}>
                        {retryingPause
                            ? translate('components.studio.shell.studio.canvas.assistant.question.1d41b20f')
                            : requestsPause
                              ? translate('components.studio.shell.studio.canvas.assistant.question.219ab53f')
                              : next || (remaining && remaining.id !== question.id)
                                ? translate('components.studio.shell.studio.canvas.assistant.question.47f4f00a')
                                : translate('components.studio.shell.studio.canvas.assistant.question.f0e1d223')}{' '}
                        {!requestsPause ? <ArrowRightOutlined aria-hidden /> : null}
                    </StudioCanvasAssistantAction>
                )}
            </div>
            {!suspended ? (
                <details className="canvas-assistant-question__more">
                    <summary>{translate('components.studio.shell.studio.canvas.assistant.question.eaf07a50')}</summary>
                    <div className="canvas-assistant-actions">
                        <StudioCanvasAssistantAction
                            disabled={!editable}
                            onClick={() =>
                                draft.edit(
                                    assistantAnswerValue(question, answer, {
                                        selectedOptionIds: [],
                                        freeText: ''
                                    })
                                )
                            }
                        >
                            {translate('components.studio.shell.studio.canvas.assistant.question.a8daecef')}
                        </StudioCanvasAssistantAction>
                        {!requestsPause ? (
                            <StudioCanvasAssistantAction
                                disabled={busy || draft.saving || draft.acting}
                                onClick={() => void draft.suspend()}
                            >
                                {draft.suspendPending
                                    ? translate('components.studio.shell.studio.canvas.assistant.question.a2a01ea2')
                                    : translate('components.studio.shell.studio.canvas.assistant.question.afd372c3')}
                            </StudioCanvasAssistantAction>
                        ) : null}
                    </div>
                    <nav aria-label={translate('components.studio.shell.studio.canvas.assistant.question.b6fc1b72')}>
                        {input.questions.map((item, itemIndex) => (
                            <button
                                type="button"
                                key={item.id}
                                aria-current={item.id === question.id ? 'step' : undefined}
                                disabled={busy || draft.acting || draft.saving || draft.suspendPending}
                                onClick={() => void draft.move(item.id)}
                            >
                                {[
                                    `${itemIndex + 1}. ${item.title}`,
                                    complete(item.id)
                                        ? translate('components.studio.shell.studio.canvas.assistant.question.5e7b376a')
                                        : ''
                                ]
                                    .filter(Boolean)
                                    .join(' · ')}
                            </button>
                        ))}
                    </nav>
                </details>
            ) : null}
        </StudioCanvasAssistantTurn>
    )
}
