'use client'

import {useTranslation} from '@/locales'
import {AssistantRunBudgetEditor} from '@/components/assistant/assistant-run-budget-editor'
import {CanvasTooltip as StudioCanvasTooltip} from '@/components/canvas/chrome/canvas-tooltip'
import type {AssistantRunBudgetInput, AssistantRunBudgetPolicy, AssistantRunBudgetScope} from '@/types/assistant-budget'

export function StudioCanvasAssistantBudget(props: {
    renewal?: boolean
    settings?: boolean
    scope: AssistantRunBudgetScope
    policy?: AssistantRunBudgetPolicy
    preferredMode?: 'MANUAL' | 'AUTO'
    quoteUpperBound?: string
    disabled: boolean
    onSubmit: (input: AssistantRunBudgetInput) => Promise<unknown>
    onCancel?: () => void
}) {
    const translate = useTranslation()
    return (
        <AssistantRunBudgetEditor
            {...props}
            submitLabel={
                props.renewal
                    ? translate('components.studio.shell.studio.canvas.assistant.budget.9b78b81f')
                    : props.settings
                      ? translate('components.studio.shell.studio.canvas.assistant.budget.803b9edb')
                      : props.policy
                        ? translate('components.studio.shell.studio.canvas.assistant.budget.afe60ba0')
                        : translate('components.studio.shell.studio.canvas.assistant.budget.23a6e694')
            }
            renderDisabledHint={(control, reason) =>
                reason ? <StudioCanvasTooltip title={reason}>{control}</StudioCanvasTooltip> : control
            }
        />
    )
}
