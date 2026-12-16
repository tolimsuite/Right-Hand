'use client'

import {useTranslation} from '@/locales'
import {useMemo, useState} from 'react'
import type {
    UserSkillInputAnswer,
    UserSkillInputQuestion,
    UserSkillInputRequest,
    UserSkillInputResponseRequest,
    UserSkillInputValue
} from '@/types/user-skill'

export const USER_SKILL_AI_DECIDE_VALUE = '__AI_DECIDE__'

interface Props {
    inputRequest: UserSkillInputRequest
    savedResponse?: UserSkillInputResponseRequest | null
    disabled?: boolean
    onSubmit: (inputRequest: UserSkillInputRequest, answers: UserSkillInputAnswer[]) => boolean | Promise<boolean>
}

type AnswerValue = UserSkillInputValue | UserSkillInputValue[]

function isAnswered(value: AnswerValue | undefined): boolean {
    return Array.isArray(value) ? value.length > 0 : value !== undefined && String(value).trim() !== ''
}

function initialValue(question: UserSkillInputQuestion): AnswerValue | undefined {
    if (question.defaultValue != null) return question.defaultValue
    return undefined
}

export default function StoryScriptAgentInputRequestCard({
    inputRequest,
    savedResponse,
    disabled = false,
    onSubmit
}: Props) {
    const translate = useTranslation()
    const lockedAnswers = savedResponse?.answers ?? []
    const [values, setValues] = useState<Record<string, AnswerValue | undefined>>(() => {
        const savedByQuestion = new Map(lockedAnswers.map((answer) => [answer.questionId, answer.value]))
        return Object.fromEntries(
            inputRequest.questions.map((question) => [
                question.id,
                savedByQuestion.has(question.id) ? savedByQuestion.get(question.id) : initialValue(question)
            ])
        )
    })
    const [validationMessage, setValidationMessage] = useState('')
    const [submitted, setSubmitted] = useState(false)
    const [submitting, setSubmitting] = useState(false)
    const answersLocked = Boolean(savedResponse)

    const missingRequired = useMemo(
        () => inputRequest.questions.filter((question) => question.required && !isAnswered(values[question.id])),
        [inputRequest.questions, values]
    )

    function setValue(question: UserSkillInputQuestion, next: AnswerValue) {
        if (disabled || answersLocked || submitted || submitting) return
        setValidationMessage('')
        setValues((current) => ({...current, [question.id]: next}))
    }

    function toggleMulti(question: UserSkillInputQuestion, optionValue: UserSkillInputValue) {
        const current = Array.isArray(values[question.id]) ? (values[question.id] as UserSkillInputValue[]) : []
        const exists = current.some((item) => String(item) === String(optionValue))
        setValue(
            question,
            exists ? current.filter((item) => String(item) !== String(optionValue)) : [...current, optionValue]
        )
    }

    function useAiDefaults() {
        if (disabled || answersLocked || submitted || submitting) return
        const next = {...values}
        for (const question of inputRequest.questions) {
            if (isAnswered(next[question.id])) continue
            if (question.recommendedValue != null) {
                next[question.id] = question.recommendedValue
            } else if (question.allowAiDecide) {
                next[question.id] = USER_SKILL_AI_DECIDE_VALUE
            }
        }
        setValues(next)
        setValidationMessage('')
    }

    async function submit() {
        if (disabled || submitted || submitting) return
        if (missingRequired.length) {
            setValidationMessage(
                translate('components.steps.story.script.agent.story.script.agent.input.request.card.3e19bf88', {
                    p0: missingRequired
                        .map((question) => question.question)
                        .join(translate('components.shared.bac0ba03'))
                })
            )
            return
        }
        const answers = inputRequest.questions.flatMap<UserSkillInputAnswer>((question) => {
            const answerValue = values[question.id]
            if (!isAnswered(answerValue)) return []
            return [{questionId: question.id, field: question.field, value: answerValue as AnswerValue}]
        })
        setSubmitting(true)
        try {
            if (!(await onSubmit(inputRequest, answers))) {
                setValidationMessage(
                    translate('components.steps.story.script.agent.story.script.agent.input.request.card.60d05b68')
                )
                return
            }
            setSubmitted(true)
        } catch {
            setValidationMessage(
                translate('components.steps.story.script.agent.story.script.agent.input.request.card.52886995')
            )
        } finally {
            setSubmitting(false)
        }
    }

    return (
        <article className={`story-agent-clarification story-agent-input-request${submitted ? ' is-answered' : ''}`}>
            <header>
                <span>
                    {submitted
                        ? translate(
                              'components.steps.story.script.agent.story.script.agent.input.request.card.ed74abd8'
                          )
                        : inputRequest.title ||
                          translate(
                              'components.steps.story.script.agent.story.script.agent.input.request.card.635e65a2'
                          )}
                </span>
                <small>
                    {translate('components.steps.story.script.agent.story.script.agent.input.request.card.7bc3009c', {
                        p0: inputRequest.round ?? ''
                    })}
                </small>
            </header>
            {inputRequest.assumptions.length ? (
                <p className="story-agent-input-request__assumption">
                    {translate('components.steps.story.script.agent.story.script.agent.input.request.card.85ee5e72', {
                        p0: inputRequest.assumptions.join(translate('components.shared.9b091a81'))
                    })}
                </p>
            ) : null}
            <div className="story-agent-input-request__questions">
                {inputRequest.questions.map((question, index) => {
                    const answerValue = values[question.id]
                    const aiSelected = answerValue === USER_SKILL_AI_DECIDE_VALUE
                    return (
                        <section key={question.id} className="story-agent-input-request__question">
                            <div className="story-agent-input-request__question-title">
                                <strong>
                                    {index + 1}. {question.question}
                                </strong>
                                <span>
                                    {question.required
                                        ? translate(
                                              'components.steps.story.script.agent.story.script.agent.input.request.card.ee468a13'
                                          )
                                        : translate(
                                              'components.steps.story.script.agent.story.script.agent.input.request.card.ddc9e79d'
                                          )}
                                </span>
                            </div>
                            {question.reason ? <p>{question.reason}</p> : null}
                            {question.options.length ? (
                                <div className="story-agent-clarification__options">
                                    {question.options.map((option) => {
                                        const selected = Array.isArray(answerValue)
                                            ? answerValue.some((item) => String(item) === String(option.value))
                                            : String(answerValue) === String(option.value)
                                        return (
                                            <button
                                                key={`${question.id}:${option.value}`}
                                                type="button"
                                                className={selected ? 'is-active' : ''}
                                                disabled={disabled || answersLocked || submitted || submitting}
                                                onClick={() =>
                                                    question.inputType === 'multi_select'
                                                        ? toggleMulti(question, option.value)
                                                        : setValue(question, option.value)
                                                }
                                            >
                                                {option.label}
                                                {question.recommendedValue != null &&
                                                String(question.recommendedValue) === String(option.value)
                                                    ? translate(
                                                          'components.steps.story.script.agent.story.script.agent.input.request.card.f7e59b62'
                                                      )
                                                    : ''}
                                            </button>
                                        )
                                    })}
                                </div>
                            ) : null}
                            {question.allowCustom ||
                            question.inputType === 'number' ||
                            question.inputType === 'text' ? (
                                <div className="story-agent-clarification__custom">
                                    <label htmlFor={`skill-input-${inputRequest.requestId}-${question.id}`}>
                                        {translate(
                                            'components.steps.story.script.agent.story.script.agent.input.request.card.4547aaf5'
                                        )}
                                    </label>
                                    <div className="story-agent-clarification__custom-input-wrap">
                                        {question.inputType === 'textarea' ? (
                                            <textarea
                                                id={`skill-input-${inputRequest.requestId}-${question.id}`}
                                                maxLength={20_000}
                                                value={
                                                    Array.isArray(answerValue) || aiSelected ? '' : (answerValue ?? '')
                                                }
                                                disabled={disabled || answersLocked || submitted || submitting}
                                                onChange={(event) => setValue(question, event.target.value)}
                                            />
                                        ) : (
                                            <input
                                                id={`skill-input-${inputRequest.requestId}-${question.id}`}
                                                type={question.inputType === 'number' ? 'number' : 'text'}
                                                min={question.min ?? undefined}
                                                max={question.max ?? undefined}
                                                maxLength={question.inputType === 'number' ? undefined : 1000}
                                                value={
                                                    Array.isArray(answerValue) || aiSelected ? '' : (answerValue ?? '')
                                                }
                                                disabled={disabled || answersLocked || submitted || submitting}
                                                onChange={(event) =>
                                                    setValue(
                                                        question,
                                                        question.inputType === 'number' && event.target.value !== ''
                                                            ? Number(event.target.value)
                                                            : event.target.value
                                                    )
                                                }
                                            />
                                        )}
                                        {question.unit ? (
                                            <span className="story-agent-clarification__custom-input-unit">
                                                {question.unit}
                                            </span>
                                        ) : null}
                                    </div>
                                </div>
                            ) : null}
                            {question.allowAiDecide ? (
                                <button
                                    type="button"
                                    className={`story-agent-input-request__ai${aiSelected ? ' is-active' : ''}`}
                                    disabled={disabled || answersLocked || submitted || submitting}
                                    onClick={() => setValue(question, USER_SKILL_AI_DECIDE_VALUE)}
                                >
                                    {translate(
                                        'components.steps.story.script.agent.story.script.agent.input.request.card.79dcb355'
                                    )}
                                </button>
                            ) : null}
                        </section>
                    )
                })}
            </div>
            {!submitted ? (
                <footer className="story-agent-input-request__actions">
                    {inputRequest.questions.some((question) => question.allowAiDecide) ? (
                        <button
                            type="button"
                            disabled={disabled || answersLocked || submitting}
                            onClick={useAiDefaults}
                        >
                            {translate(
                                'components.steps.story.script.agent.story.script.agent.input.request.card.a09b4c0b'
                            )}
                        </button>
                    ) : null}
                    <button
                        type="button"
                        className="story-agent-clarification__confirm home-grad-btn"
                        disabled={disabled || submitting}
                        onClick={() => void submit()}
                    >
                        {submitting
                            ? translate(
                                  'components.steps.story.script.agent.story.script.agent.input.request.card.80b0c975'
                              )
                            : answersLocked
                              ? translate(
                                    'components.steps.story.script.agent.story.script.agent.input.request.card.19d17e2a'
                                )
                              : translate(
                                    'components.steps.story.script.agent.story.script.agent.input.request.card.c5b03ecf'
                                )}
                    </button>
                </footer>
            ) : null}
            {validationMessage ? <p className="story-agent-clarification__validation">{validationMessage}</p> : null}
        </article>
    )
}
