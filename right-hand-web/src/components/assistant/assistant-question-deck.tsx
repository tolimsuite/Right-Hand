'use client'

import {useLocale, useTranslation} from '@/locales'
import {type FocusEvent, useEffect, useRef} from 'react'
import {Button} from 'antd'
import {CheckOutlined, LeftOutlined, RightOutlined} from '@ant-design/icons'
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

export function AssistantQuestionDeck({
    input,
    store,
    busy,
    conversational = false,
    presentation,
    waitForAutosaveOnSubmit = false
}: {
    input: AssistantInputRequest
    store: AssistantSessionStore
    busy: boolean
    conversational?: boolean
    presentation?: 'canvas'
    waitForAutosaveOnSubmit?: boolean
}) {
    const translate = useTranslation()
    const locale = useLocale()
    const canvas = presentation === 'canvas'
    const ui = (part: string) => (canvas ? `canvas-question-${part}` : `assistant-question-${part}`)
    const revealAnswer = canvas
        ? (event: FocusEvent<HTMLInputElement | HTMLTextAreaElement>) =>
              event.currentTarget.scrollIntoView({
                  block: 'nearest',
                  inline: 'nearest'
              })
        : undefined
    const draft = useAssistantQuestionDrafts(input, store)
    const titleRef = useRef<HTMLHeadingElement>(null)
    const bodyRef = useRef<HTMLDivElement>(null)
    const index = Math.max(
        0,
        input.questions.findIndex((question) => question.id === draft.cursor)
    )
    const question = input.questions[index]
    const answer = question ? draft.answers[question.id] || emptyAssistantAnswer(question.id) : null
    const requestsPause = Boolean(canvas && question && answer && assistantAnswerRequestsPause(question, answer))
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
    const requiredUnanswered = input.questions.filter(
        (item) =>
            item.required && !assistantAnswerComplete(item, draft.answers[item.id] || emptyAssistantAnswer(item.id))
    ).length
    const unanswered = input.questions.filter(
        (item) => !assistantAnswerComplete(item, draft.answers[item.id] || emptyAssistantAnswer(item.id))
    ).length

    useEffect(() => {
        titleRef.current?.focus({preventScroll: true})
        if (bodyRef.current) bodyRef.current.scrollTop = 0
    }, [draft.cursor])
    if (!question || !answer)
        return <p role="status">{translate('components.assistant.assistant.question.deck.680d4493')}</p>
    const savedAnswerText = (fallback: string) => {
        const saved = draft.serverAnswers[question.id]
        const selectedLabels =
            question.options
                ?.filter((option) => saved?.selectedOptionIds.includes(option.id))
                .map((option) => option.label) ?? []
        return (
            saved?.freeText ||
            (selectedLabels.length
                ? new Intl.ListFormat(locale, {
                      style: 'long',
                      type: 'conjunction'
                  }).format(selectedLabels)
                : fallback)
        )
    }

    const nextQuestionPending =
        input.questions
            .slice(index + 1)
            .find((item) => !assistantAnswerComplete(item, draft.answers[item.id] || emptyAssistantAnswer(item.id))) ||
        input.questions.find(
            (item) =>
                item.id !== question.id &&
                item.required &&
                !assistantAnswerComplete(item, draft.answers[item.id] || emptyAssistantAnswer(item.id))
        )
    const continueAnswer = () => {
        if (nextQuestionPending) void draft.move(nextQuestionPending.id)
        else void draft.submit()
    }
    if (conversational)
        return (
            <section
                data-canvas-question-id={canvas ? question.id : undefined}
                className={ui('deck')}
                aria-label={translate('components.assistant.assistant.question.deck.4933f624')}
                aria-busy={draft.acting || draft.saving}
            >
                <div className={ui('heading')}>
                    {canvas ? (
                        <span className="canvas-question-eyebrow">
                            {question.kind === 'multi'
                                ? translate('components.assistant.assistant.question.deck.2809cca3')
                                : question.required
                                  ? translate('components.assistant.assistant.question.deck.e07cd80b')
                                  : translate('components.assistant.assistant.question.deck.8564e27f')}
                        </span>
                    ) : (
                        <h3 ref={titleRef} tabIndex={-1}>
                            {question.title}
                        </h3>
                    )}
                    {input.questions.length > 1 ? (
                        <nav
                            className={ui('navigation')}
                            aria-label={translate('components.assistant.assistant.question.deck.b6fc1b72')}
                        >
                            <Button
                                type="text"
                                aria-label={translate('components.assistant.assistant.question.deck.75a29a8e')}
                                icon={<LeftOutlined />}
                                disabled={busy || index === 0 || draft.acting || draft.saving || draft.suspendPending}
                                onClick={() => void draft.move(input.questions[index - 1].id)}
                            />
                            <span>
                                {index + 1}/{input.questions.length}
                            </span>
                            <Button
                                type="text"
                                aria-label={translate('components.assistant.assistant.question.deck.819ef164')}
                                icon={<RightOutlined />}
                                disabled={
                                    busy ||
                                    index === input.questions.length - 1 ||
                                    draft.acting ||
                                    draft.saving ||
                                    draft.suspendPending
                                }
                                onClick={() => void draft.move(input.questions[index + 1].id)}
                            />
                        </nav>
                    ) : null}
                </div>
                {canvas ? (
                    <h3 ref={titleRef} tabIndex={-1}>
                        {question.title}
                    </h3>
                ) : null}
                <div
                    ref={bodyRef}
                    className={ui('body')}
                    tabIndex={0}
                    aria-label={translate('components.assistant.assistant.question.deck.c1a800fe')}
                >
                    {question.description ? <p className={ui('description')}>{question.description}</p> : null}
                    <fieldset disabled={!editable} className={ui('choices')}>
                        <legend className="sr-only">
                            {question.title}
                            {question.required
                                ? translate('components.assistant.assistant.question.deck.71e6d42e')
                                : ''}
                        </legend>
                        {question.options?.map((option, optionIndex) => (
                            <label
                                key={option.id}
                                className={`${ui('option')}${answer.selectedOptionIds.includes(option.id) ? ' is-selected' : ''}`}
                            >
                                <input
                                    type={question.kind === 'multi' ? 'checkbox' : 'radio'}
                                    className={canvas ? 'canvas-question-input' : 'assistant-option-input'}
                                    name={`assistant-${input.requestId}-${question.id}`}
                                    checked={answer.selectedOptionIds.includes(option.id)}
                                    onChange={() => draft.edit(toggleAssistantOption(question, answer, option.id))}
                                />
                                <span
                                    className={canvas ? 'canvas-question-number' : 'assistant-option-number'}
                                    aria-hidden
                                >
                                    {canvas && answer.selectedOptionIds.includes(option.id) ? (
                                        <CheckOutlined />
                                    ) : (
                                        optionIndex + 1
                                    )}
                                </span>
                                <span className={canvas ? 'canvas-question-copy' : 'assistant-option-copy'}>
                                    {option.label}
                                    {option.description ? <small>{option.description}</small> : null}
                                </span>
                            </label>
                        ))}
                        {question.allowFreeText || ['text', 'textarea', 'number'].includes(question.kind) ? (
                            <label className={ui('free-text')}>
                                <span>
                                    {question.options?.length
                                        ? translate('components.assistant.assistant.question.deck.7a7f64b1')
                                        : translate('components.assistant.assistant.question.deck.6327e076')}
                                </span>
                                {question.kind === 'number' ? (
                                    <input
                                        onFocus={revealAnswer}
                                        type="number"
                                        min={question.min}
                                        max={question.max}
                                        value={answer.freeText}
                                        className={
                                            canvas
                                                ? `canvas-question-answer${question.options?.length ? ' is-supplement' : ''}`
                                                : 'assistant-field'
                                        }
                                        onChange={(event) =>
                                            draft.edit(
                                                assistantAnswerValue(question, answer, {freeText: event.target.value})
                                            )
                                        }
                                    />
                                ) : (
                                    <textarea
                                        onFocus={revealAnswer}
                                        placeholder={
                                            canvas
                                                ? translate('components.assistant.assistant.question.deck.dfc767cc')
                                                : undefined
                                        }
                                        rows={canvas ? (question.options?.length ? 1 : 3) : 2}
                                        maxLength={question.maxLength}
                                        value={answer.freeText}
                                        className={
                                            canvas
                                                ? `canvas-question-answer${question.options?.length ? ' is-supplement' : ''}`
                                                : 'assistant-field'
                                        }
                                        onChange={(event) =>
                                            draft.edit(
                                                assistantAnswerValue(question, answer, {freeText: event.target.value})
                                            )
                                        }
                                    />
                                )}
                            </label>
                        ) : null}
                    </fieldset>
                    {draft.conflicts.includes(question.id) ? (
                        <div className={ui('conflict')} role="alert">
                            <p>{translate('components.assistant.assistant.question.deck.85590a2b')}</p>
                            <p>
                                {translate('components.assistant.assistant.question.deck.cc58ea6d', {
                                    p0: savedAnswerText(
                                        translate('components.assistant.assistant.question.deck.38bab2fc')
                                    )
                                })}
                            </p>
                            <div>
                                <Button size="small" onClick={() => draft.resolveConflict(question.id, false)}>
                                    {translate('components.assistant.assistant.question.deck.d9a32ab5')}
                                </Button>
                                <Button size="small" onClick={() => draft.resolveConflict(question.id, true)}>
                                    {translate('components.assistant.assistant.question.deck.712975ce')}
                                </Button>
                            </div>
                        </div>
                    ) : null}
                    {draft.error ? (
                        <p className="assistant-inline-error" role="alert">
                            {draft.error}
                        </p>
                    ) : null}
                </div>
                <div className={ui('footer')}>
                    <span className={ui('sync')} role="status">
                        {draft.saving ? (
                            <span className={canvas ? 'canvas-assistant-status-shimmer' : undefined}>
                                {translate('components.assistant.assistant.question.deck.4f7a746f')}
                            </span>
                        ) : draft.suspendPending ? (
                            translate('components.assistant.assistant.question.deck.a8315931')
                        ) : canvas ? (
                            question.kind === 'multi' ? (
                                translate('components.assistant.assistant.question.deck.cf4ff3cb')
                            ) : (
                                translate('components.assistant.assistant.question.deck.678c10df')
                            )
                        ) : (
                            ''
                        )}
                    </span>
                    {input.status === 'SUSPENDED' ? (
                        <Button
                            disabled={
                                busy || !store.getSnapshot().snapshot?.activeRun?.allowedActions.includes('RESUME')
                            }
                            onClick={() => void store.control('resume')}
                        >
                            {translate('components.assistant.assistant.question.deck.1c0c3c78')}
                        </Button>
                    ) : assistantQuestionEditable(input) ? (
                        <>
                            {!requestsPause ? (
                                <Button
                                    type="text"
                                    disabled={
                                        busy ||
                                        draft.saving ||
                                        draft.acting ||
                                        !draft.writable ||
                                        (!draft.suspendPending && !!draft.conflicts.length)
                                    }
                                    onClick={() => {
                                        if (draft.suspendPending || question.required) void draft.suspend()
                                        else {
                                            draft.edit(
                                                assistantAnswerValue(question, answer, {
                                                    selectedOptionIds: [],
                                                    freeText: ''
                                                })
                                            )
                                            continueAnswer()
                                        }
                                    }}
                                >
                                    {draft.suspendPending
                                        ? translate('components.assistant.assistant.question.deck.a2a01ea2')
                                        : question.required
                                          ? translate('components.assistant.assistant.question.deck.98b02d63')
                                          : translate('components.assistant.assistant.question.deck.9aaff1c5')}
                                </Button>
                            ) : null}
                            <Button
                                type="primary"
                                loading={waitForAutosaveOnSubmit && draft.acting}
                                aria-busy={waitForAutosaveOnSubmit ? draft.acting : undefined}
                                disabled={
                                    requestsPause
                                        ? pauseBlocked
                                        : !editable ||
                                          (!waitForAutosaveOnSubmit && draft.saving) ||
                                          !!draft.conflicts.length ||
                                          (question.required && !assistantAnswerComplete(question, answer))
                                }
                                onClick={
                                    requestsPause
                                        ? () => void (retryingPause ? draft.retrySuspend() : draft.suspend())
                                        : continueAnswer
                                }
                            >
                                {retryingPause
                                    ? translate('components.assistant.assistant.question.deck.1d41b20f')
                                    : requestsPause
                                      ? translate('components.assistant.assistant.question.deck.219ab53f')
                                      : nextQuestionPending
                                        ? translate('components.assistant.assistant.question.deck.819ef164')
                                        : translate('components.assistant.assistant.question.deck.7ca0cfea')}
                            </Button>
                        </>
                    ) : (
                        <span>
                            {['SUBMITTED', 'CONSUMED'].includes(input.status)
                                ? translate('components.assistant.assistant.question.deck.b430a2e4')
                                : translate('components.assistant.assistant.question.deck.a2ce1feb')}
                        </span>
                    )}
                </div>
            </section>
        )

    return (
        <section
            className="assistant-card flex min-w-0 flex-col gap-3 rounded-xl border border-[var(--ant-color-border-secondary)] bg-[var(--ant-color-bg-container)] p-4"
            aria-label={translate('components.assistant.assistant.question.deck.f96f9c32')}
        >
            <div className="flex flex-wrap items-center justify-between gap-2 text-xs text-[var(--ant-color-text-secondary)]">
                <span>
                    {translate('components.assistant.assistant.question.deck.392f5b09', {
                        p0: input.questions.length - unanswered,
                        p1: unanswered
                    })}
                </span>
                <span role="status">
                    {draft.suspendPending
                        ? translate('components.assistant.assistant.question.deck.a8315931')
                        : draft.saving
                          ? translate('components.assistant.assistant.question.deck.cd027a93')
                          : draft.conflicts.length
                            ? translate('components.assistant.assistant.question.deck.0349bed6')
                            : draft.dirtyCount
                              ? translate('components.assistant.assistant.question.deck.a6ea6d5e')
                              : translate('components.assistant.assistant.question.deck.3301b8f9')}
                </span>
            </div>
            <div className="assistant-question-heading">
                <h3 ref={titleRef} tabIndex={-1} className="m-0 text-sm font-medium leading-6 outline-none">
                    {question.title}
                    {question.required ? ' *' : ''}
                </h3>
                <nav
                    className="assistant-question-navigation"
                    aria-label={translate('components.assistant.assistant.question.deck.b6fc1b72')}
                >
                    <Button
                        type="text"
                        aria-label={translate('components.assistant.assistant.question.deck.75a29a8e')}
                        icon={<LeftOutlined />}
                        disabled={busy || index === 0 || draft.acting || draft.saving || draft.suspendPending}
                        onClick={() => void draft.move(input.questions[index - 1].id)}
                    />
                    <span>
                        {index + 1}/{input.questions.length}
                    </span>
                    <Button
                        type="text"
                        aria-label={translate('components.assistant.assistant.question.deck.819ef164')}
                        icon={<RightOutlined />}
                        disabled={
                            busy ||
                            index === input.questions.length - 1 ||
                            draft.acting ||
                            draft.saving ||
                            draft.suspendPending
                        }
                        onClick={() => void draft.move(input.questions[index + 1].id)}
                    />
                </nav>
            </div>
            {input.questions.length > 1 ? (
                <nav
                    className="assistant-question-progress"
                    aria-label={translate('components.assistant.assistant.question.deck.bf7f2a74')}
                >
                    {input.questions.map((item, itemIndex) => {
                        const complete = assistantAnswerComplete(
                            item,
                            draft.answers[item.id] || emptyAssistantAnswer(item.id)
                        )
                        return (
                            <Button
                                key={item.id}
                                size="small"
                                type={item.id === question.id ? 'primary' : 'text'}
                                aria-current={item.id === question.id ? 'step' : undefined}
                                aria-label={translate('components.assistant.assistant.question.deck.a2849d07', {
                                    p0: itemIndex + 1,
                                    p1: complete
                                        ? translate('components.assistant.assistant.question.deck.5e7b376a')
                                        : translate('components.assistant.assistant.question.deck.a1dd2846')
                                })}
                                disabled={busy || draft.acting || draft.saving || draft.suspendPending}
                                onClick={() => void draft.move(item.id)}
                            >
                                {itemIndex + 1} ·{' '}
                                {complete
                                    ? translate('components.assistant.assistant.question.deck.5e7b376a')
                                    : translate('components.assistant.assistant.question.deck.a1dd2846')}
                            </Button>
                        )
                    })}
                </nav>
            ) : null}
            {requiredUnanswered > 0 ? (
                <p className="m-0 text-xs">
                    {translate('components.assistant.assistant.question.deck.4a6fd333', {p0: requiredUnanswered})}
                </p>
            ) : null}
            {(answer.selectedOptionIds.length > 0 || !!answer.freeText.trim()) &&
            !assistantAnswerComplete(question, answer) ? (
                <p role="status" className="m-0 text-xs">
                    {translate('components.assistant.assistant.question.deck.5456c36b')}
                </p>
            ) : null}
            {question.description ? (
                <p className="m-0 text-xs leading-5 text-[var(--ant-color-text-secondary)]">{question.description}</p>
            ) : null}
            <fieldset disabled={!editable} className="m-0 flex min-w-0 flex-col gap-2 border-0 p-0">
                <legend className="sr-only">{question.title}</legend>
                {question.options?.map((option, optionIndex) => (
                    <label
                        key={option.id}
                        className="assistant-question-option flex min-h-10 cursor-pointer items-start gap-2 rounded-lg border border-[var(--ant-color-border-secondary)] px-3 py-2 focus-within:ring-2 focus-within:ring-[var(--ant-color-primary)]"
                    >
                        <span className="assistant-option-number" aria-hidden>
                            {optionIndex + 1}
                        </span>
                        <input
                            type={question.kind === 'multi' ? 'checkbox' : 'radio'}
                            className="assistant-option-input mt-1 shrink-0"
                            name={`assistant-${input.requestId}-${question.id}`}
                            checked={answer.selectedOptionIds.includes(option.id)}
                            onChange={() => draft.edit(toggleAssistantOption(question, answer, option.id))}
                        />
                        <span className="min-w-0 break-words text-sm leading-5">
                            {option.label}
                            {option.description ? (
                                <small className="assistant-option-description mt-1 block text-xs text-[var(--ant-color-text-secondary)]">
                                    {option.description}
                                </small>
                            ) : null}
                        </span>
                    </label>
                ))}
                {question.allowFreeText ||
                question.kind === 'text' ||
                question.kind === 'textarea' ||
                question.kind === 'number' ? (
                    <label className="flex min-w-0 flex-col gap-1 text-xs text-[var(--ant-color-text-secondary)]">
                        {question.options?.length
                            ? translate('components.assistant.assistant.question.deck.13a4d607')
                            : translate('components.assistant.assistant.question.deck.6327e076')}
                        {question.kind === 'number' ? (
                            <input
                                type="number"
                                value={answer.freeText}
                                min={question.min}
                                max={question.max}
                                onChange={(event) =>
                                    draft.edit(assistantAnswerValue(question, answer, {freeText: event.target.value}))
                                }
                                className="assistant-field min-h-10 w-full min-w-0 rounded-lg border border-[var(--ant-color-border-secondary)] bg-transparent px-3 text-sm text-[var(--ant-color-text)] focus:outline-none focus:ring-2 focus:ring-[var(--ant-color-primary)]"
                            />
                        ) : (
                            <textarea
                                rows={3}
                                value={answer.freeText}
                                maxLength={question.maxLength}
                                onChange={(event) =>
                                    draft.edit(assistantAnswerValue(question, answer, {freeText: event.target.value}))
                                }
                                className="assistant-field w-full min-w-0 resize-y rounded-lg border border-[var(--ant-color-border-secondary)] bg-transparent px-3 py-2 text-sm leading-6 text-[var(--ant-color-text)] focus:outline-none focus:ring-2 focus:ring-[var(--ant-color-primary)]"
                            />
                        )}
                    </label>
                ) : null}
            </fieldset>
            {editable && (answer.freeText || answer.selectedOptionIds.length) ? (
                <Button
                    size="small"
                    className="self-start"
                    onClick={() =>
                        draft.edit(
                            assistantAnswerValue(question, answer, {
                                selectedOptionIds: [],
                                freeText: ''
                            })
                        )
                    }
                >
                    {translate('components.assistant.assistant.question.deck.a8daecef')}
                </Button>
            ) : null}
            {draft.conflicts.includes(question.id) ? (
                <div
                    className="assistant-card assistant-card-compact flex flex-col gap-2 rounded-lg border border-[var(--ant-color-warning-border)] p-3 text-xs"
                    role="alert"
                >
                    <span>{translate('components.assistant.assistant.question.deck.f7e69c28')}</span>
                    <p className="m-0 whitespace-pre-wrap break-words">
                        {translate('components.assistant.assistant.question.deck.53d9cba5', {
                            p0: savedAnswerText(translate('components.assistant.assistant.question.deck.8003f420'))
                        })}
                    </p>
                    <div className="flex flex-wrap gap-2">
                        <Button size="small" onClick={() => draft.resolveConflict(question.id, false)}>
                            {translate('components.assistant.assistant.question.deck.e6bf8e48')}
                        </Button>
                        <Button size="small" onClick={() => draft.resolveConflict(question.id, true)}>
                            {translate('components.assistant.assistant.question.deck.eab2d4ba')}
                        </Button>
                    </div>
                </div>
            ) : null}
            {draft.error ? (
                <p className="m-0 text-xs leading-5 text-[var(--ant-color-error)]" role="alert">
                    {draft.error}
                </p>
            ) : null}
            {input.status === 'SUSPENDED' ? (
                <Button
                    disabled={busy || !store.getSnapshot().snapshot?.activeRun?.allowedActions.includes('RESUME')}
                    onClick={() => void store.control('resume')}
                >
                    {translate('components.assistant.assistant.question.deck.1c0c3c78')}
                </Button>
            ) : assistantQuestionEditable(input) ? (
                <div className="assistant-card-actions flex flex-wrap gap-2 border-t border-[var(--ant-color-border-secondary)] pt-3">
                    {!requestsPause ? (
                        <Button disabled={busy || draft.saving || draft.acting} onClick={() => void draft.suspend()}>
                            {draft.suspendPending
                                ? translate('components.assistant.assistant.question.deck.a2a01ea2')
                                : translate('components.assistant.assistant.question.deck.c7e26aa8')}
                        </Button>
                    ) : null}
                    <Button
                        disabled={!editable || draft.saving || !draft.dirtyCount}
                        onClick={() => void draft.flush()}
                    >
                        {translate('components.assistant.assistant.question.deck.f911bc57')}
                    </Button>
                    <Button
                        type="primary"
                        loading={waitForAutosaveOnSubmit && draft.acting}
                        aria-busy={waitForAutosaveOnSubmit ? draft.acting : undefined}
                        disabled={
                            requestsPause
                                ? pauseBlocked
                                : !editable ||
                                  (!waitForAutosaveOnSubmit && draft.saving) ||
                                  !!draft.conflicts.length ||
                                  (question.required && !assistantAnswerComplete(question, answer))
                        }
                        onClick={() => {
                            if (requestsPause) {
                                void (retryingPause ? draft.retrySuspend() : draft.suspend())
                                return
                            }
                            const nextQuestion = input.questions
                                .slice(index + 1)
                                .find(
                                    (item) =>
                                        !assistantAnswerComplete(
                                            item,
                                            draft.answers[item.id] || emptyAssistantAnswer(item.id)
                                        )
                                )
                            if (nextQuestion) void draft.move(nextQuestion.id)
                            else if (requiredUnanswered > 0) {
                                const remainingQuestion = input.questions.find(
                                    (item) =>
                                        item.required &&
                                        !assistantAnswerComplete(
                                            item,
                                            draft.answers[item.id] || emptyAssistantAnswer(item.id)
                                        )
                                )
                                if (remainingQuestion) void draft.move(remainingQuestion.id)
                            } else void draft.submit()
                        }}
                    >
                        {retryingPause
                            ? translate('components.assistant.assistant.question.deck.1d41b20f')
                            : requestsPause
                              ? translate('components.assistant.assistant.question.deck.219ab53f')
                              : requiredUnanswered > (question.required ? 1 : 0) || index < input.questions.length - 1
                                ? translate('components.assistant.assistant.question.deck.372de698')
                                : translate('components.assistant.assistant.question.deck.f0e1d223')}
                    </Button>
                </div>
            ) : (
                <p className="m-0 text-xs text-[var(--ant-color-text-secondary)]">
                    {input.status === 'SUBMITTED' || input.status === 'CONSUMED'
                        ? translate('components.assistant.assistant.question.deck.73a79e7d')
                        : translate('components.assistant.assistant.question.deck.d8a33fbc')}
                </p>
            )}
        </section>
    )
}
