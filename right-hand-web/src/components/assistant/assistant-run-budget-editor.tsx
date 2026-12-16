'use client'

import {useI18n, useTranslation} from '@/locales'
import {type ReactNode, useId, useState} from 'react'
import {Button} from 'antd'
import type {AssistantRunBudgetInput, AssistantRunBudgetPolicy, AssistantRunBudgetScope} from '@/types/assistant-budget'
import {type AssistantBudgetFormValues, assistantRunBudgetInput} from '@/utils/assistant/assistant-budget'
import {assistantErrorMessage} from '@/utils/assistant/assistant-request-coordinator'
import './assistant-confirmation-styles'

function localDateTime(value: string) {
    const date = new Date(value)
    return Number.isFinite(date.getTime())
        ? new Date(date.getTime() - date.getTimezoneOffset() * 60000).toISOString().slice(0, 16)
        : ''
}

export function AssistantRunBudgetEditor({
    scope,
    policy,
    preferredMode = 'MANUAL',
    quoteUpperBound,
    disabled,
    submitLabel,
    onSubmit,
    onCancel,
    renewal = false,
    settings = false,
    renderDisabledHint = (control) => control
}: {
    renderDisabledHint?: (control: ReactNode, reason?: string) => ReactNode
    renewal?: boolean
    settings?: boolean
    scope: AssistantRunBudgetScope
    policy?: AssistantRunBudgetPolicy
    quoteUpperBound?: string
    disabled: boolean
    preferredMode?: 'MANUAL' | 'AUTO'
    submitLabel: string
    onSubmit: (value: AssistantRunBudgetInput) => Promise<unknown>
    onCancel?: () => void
}) {
    const translate = useTranslation()
    const i18n = useI18n()
    const modeName = useId()
    const initialMode =
        policy?.mode ||
        (scope.availableModes.includes(preferredMode) ? preferredMode : scope.availableModes[0] || 'MANUAL')
    const [values, setValues] = useState<AssistantBudgetFormValues>(() => ({
        mode: initialMode,
        absoluteMaxCharge: policy?.absoluteMaxCharge || quoteUpperBound || '',
        perCallMaxCharge: policy?.perCallMaxCharge || quoteUpperBound || '',
        maxIterations: policy?.maxIterations || 1,
        maxOperations: policy?.maxOperations || 1,
        automaticConsent: false,
        expiresAt: localDateTime(
            (!renewal && policy?.expiresAt) ||
                new Date(Date.now() + Math.min(scope.maxTtlSeconds, 3600) * 1000 - 1000).toISOString()
        )
    }))
    const [previousMode, setPreviousMode] = useState(initialMode)
    const [error, setError] = useState<string | null>(null)
    if (!policy && previousMode !== initialMode) {
        setPreviousMode(initialMode)
        setValues((previous) => ({...previous, mode: initialMode, automaticConsent: false}))
    }
    const update = <K extends keyof AssistantBudgetFormValues>(key: K, value: AssistantBudgetFormValues[K]) => {
        setError(null)
        setValues((previous) => ({...previous, [key]: value}))
    }
    const submit = async () => {
        if (disabled) return
        try {
            const input = assistantRunBudgetInput(scope, values, {policy, quoteUpperBound})
            setError(null)
            await onSubmit(input)
        } catch (cause) {
            setError(assistantErrorMessage(cause))
        }
    }
    return (
        <div
            className="assistant-budget-editor"
            aria-label={translate('components.assistant.assistant.run.budget.editor.850e5040')}
        >
            <dl className="assistant-budget-summary">
                <div>
                    <dt>{translate('components.assistant.assistant.run.budget.editor.e04ff95e')}</dt>
                    <dd>
                        {values.absoluteMaxCharge ||
                            translate('components.assistant.assistant.run.budget.editor.81ba5aae')}
                        <small>{translate('components.assistant.assistant.run.budget.editor.26750350')}</small>
                    </dd>
                </div>
                <div>
                    <dt>{translate('components.assistant.assistant.run.budget.editor.0902a5ce')}</dt>
                    <dd>
                        {values.perCallMaxCharge ||
                            translate('components.assistant.assistant.run.budget.editor.81ba5aae')}
                        <small>{translate('components.assistant.assistant.run.budget.editor.26750350')}</small>
                    </dd>
                </div>
            </dl>
            <p className="assistant-budget-caption">
                {translate('components.assistant.assistant.run.budget.editor.b6764d8a', {
                    p0:
                        values.mode === 'AUTO'
                            ? translate('components.assistant.assistant.run.budget.editor.80348ca9')
                            : translate('components.assistant.assistant.run.budget.editor.f0d951b5'),
                    p1: values.maxIterations,
                    p2: values.maxOperations
                })}
                <br />
                {translate('components.assistant.assistant.run.budget.editor.8fe084bf', {
                    p0: i18n.formatDate(values.expiresAt)
                })}
            </p>
            <details className="assistant-budget-details" open={settings || undefined}>
                <summary>{translate('components.assistant.assistant.run.budget.editor.03d79ff4')}</summary>
                <div className="assistant-budget-settings">
                    <label>
                        {translate('components.assistant.assistant.run.budget.editor.e04ff95e')}
                        <input
                            className="assistant-field"
                            inputMode="decimal"
                            value={values.absoluteMaxCharge}
                            disabled={disabled}
                            onChange={(event) => update('absoluteMaxCharge', event.target.value)}
                        />
                    </label>
                    <label>
                        {translate('components.assistant.assistant.run.budget.editor.6c88d8bc')}
                        <input
                            className="assistant-field"
                            inputMode="decimal"
                            value={values.perCallMaxCharge}
                            disabled={disabled}
                            onChange={(event) => update('perCallMaxCharge', event.target.value)}
                        />
                    </label>
                    <label>
                        {translate('components.assistant.assistant.run.budget.editor.cb112e20')}
                        <input
                            className="assistant-field"
                            type="number"
                            min={Math.max(1, policy?.usedIterations || 0)}
                            max={scope.maxIterations}
                            step={1}
                            value={values.maxIterations}
                            disabled={disabled}
                            onChange={(event) => update('maxIterations', Number(event.target.value))}
                        />
                    </label>
                    <label>
                        {translate('components.assistant.assistant.run.budget.editor.6f7cd6ef')}
                        <input
                            className="assistant-field"
                            type="number"
                            min={Math.max(1, policy?.usedOperations || 0)}
                            max={scope.maxOperations}
                            step={1}
                            value={values.maxOperations}
                            disabled={disabled}
                            onChange={(event) => update('maxOperations', Number(event.target.value))}
                        />
                    </label>
                    <label className="assistant-budget-settings__wide">
                        {translate('components.assistant.assistant.run.budget.editor.aadf868e')}
                        <input
                            className="assistant-field"
                            type="datetime-local"
                            value={values.expiresAt}
                            disabled={disabled}
                            onChange={(event) => update('expiresAt', event.target.value)}
                        />
                    </label>
                </div>
                <fieldset className="assistant-budget-modes" disabled={disabled}>
                    <legend>{translate('components.assistant.assistant.run.budget.editor.17a3777a')}</legend>
                    {scope.availableModes.map((mode) => (
                        <label key={mode}>
                            <input
                                type="radio"
                                name={modeName}
                                checked={values.mode === mode}
                                onChange={() => {
                                    update('mode', mode)
                                    update('automaticConsent', false)
                                }}
                            />
                            {mode === 'AUTO'
                                ? translate('components.assistant.assistant.run.budget.editor.80348ca9')
                                : translate('components.assistant.assistant.run.budget.editor.94c66303')}
                        </label>
                    ))}
                </fieldset>
            </details>
            <details className="assistant-budget-details">
                <summary>
                    {policy
                        ? translate('components.assistant.assistant.run.budget.editor.settledSummary', {
                              p0: policy.settled
                          })
                        : translate('components.assistant.assistant.run.budget.editor.5245e649')}
                </summary>
                <div className="assistant-budget-scope">
                    {policy ? (
                        <p>
                            {translate('components.assistant.assistant.run.budget.editor.b55e9c72', {
                                p0: policy.settled ?? '',
                                p1: policy.reserved ?? '',
                                p2: policy.usedIterations ?? '',
                                p3: policy.usedOperations ?? ''
                            })}
                        </p>
                    ) : null}
                    <p>
                        {translate('components.assistant.assistant.run.budget.editor.89e657a7', {
                            p0:
                                scope.allowedModelCodes.join(translate('components.shared.bac0ba03')) ||
                                translate('components.assistant.assistant.run.budget.editor.084ac42a')
                        })}
                    </p>
                    <p>
                        {translate('components.assistant.assistant.run.budget.editor.ea0c2824', {
                            p0:
                                scope.allowedToolCodes.join(translate('components.shared.bac0ba03')) ||
                                translate('components.assistant.assistant.run.budget.editor.084ac42a')
                        })}
                    </p>
                    <p>
                        {translate('components.assistant.assistant.run.budget.editor.11677220', {
                            p0:
                                scope.allowedCapabilityCodes.join(translate('components.shared.bac0ba03')) ||
                                translate('components.assistant.assistant.run.budget.editor.084ac42a'),
                            p1:
                                scope.allowedMediaTypes.join(translate('components.shared.bac0ba03')) ||
                                translate('components.assistant.assistant.run.budget.editor.084ac42a')
                        })}
                    </p>
                    {scope.targetRefs.length ? (
                        scope.targetRefs.map((ref, index) => {
                            const baseParams = {
                                p0: ref.kind,
                                p1:
                                    ref.objectId ||
                                    ref.entityId ||
                                    ref.scriptId ||
                                    ref.resourceId ||
                                    ref.workspaceId ||
                                    ref.projectId
                            }
                            const key = ref.version
                                ? ref.reason
                                    ? 'components.assistant.assistant.run.budget.editor.targetRefWithVersionAndReason'
                                    : 'components.assistant.assistant.run.budget.editor.targetRefWithVersion'
                                : ref.reason
                                  ? 'components.assistant.assistant.run.budget.editor.targetRefWithReason'
                                  : 'components.assistant.assistant.run.budget.editor.targetRef'
                            const params = ref.version
                                ? {...baseParams, p2: ref.version, ...(ref.reason ? {p3: ref.reason} : {})}
                                : ref.reason
                                  ? {...baseParams, p2: ref.reason}
                                  : baseParams
                            return <p key={index}>{translate(key, params)}</p>
                        })
                    ) : (
                        <p>{translate('components.assistant.assistant.run.budget.editor.3f766d82')}</p>
                    )}
                    <p>
                        {translate('components.assistant.assistant.run.budget.editor.605b5ee1', {
                            p0:
                                scope.automaticForbiddenOperationKinds.join(translate('components.shared.bac0ba03')) ||
                                translate('components.assistant.assistant.run.budget.editor.10c196db')
                        })}
                    </p>
                </div>
            </details>
            {values.mode === 'AUTO' ? (
                <label className="assistant-budget-consent">
                    <input
                        type="checkbox"
                        checked={values.automaticConsent}
                        disabled={disabled}
                        onChange={(event) => update('automaticConsent', event.target.checked)}
                    />
                    <span>{translate('components.assistant.assistant.run.budget.editor.9d752b00')}</span>
                </label>
            ) : null}
            {renewal ? (
                <p className="assistant-budget-caption">
                    {translate('components.assistant.assistant.run.budget.editor.5733fd2e')}
                </p>
            ) : null}
            {error ? <p role="alert">{error}</p> : null}
            <div className="assistant-decision__actions">
                {renderDisabledHint(
                    <Button
                        type="primary"
                        disabled={disabled || (values.mode === 'AUTO' && !values.automaticConsent)}
                        onClick={() => void submit()}
                    >
                        {submitLabel}
                    </Button>,
                    disabled
                        ? translate('components.assistant.assistant.run.budget.editor.6944598e')
                        : values.mode === 'AUTO' && !values.automaticConsent
                          ? translate('components.assistant.assistant.run.budget.editor.dee78c91')
                          : undefined
                )}
                {onCancel
                    ? renderDisabledHint(
                          <Button type="text" disabled={disabled} onClick={onCancel}>
                              {translate('components.assistant.assistant.run.budget.editor.a10537c5')}
                          </Button>,
                          disabled ? translate('components.assistant.assistant.run.budget.editor.64ab3251') : undefined
                      )
                    : null}
            </div>
        </div>
    )
}
