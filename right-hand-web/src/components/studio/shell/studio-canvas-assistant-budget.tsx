'use client'

import { AssistantRunBudgetEditor } from '@/components/assistant/assistant-run-budget-editor'
import { CanvasTooltip as StudioCanvasTooltip } from "@/components/canvas/chrome/canvas-tooltip"
import type { AssistantRunBudgetInput, AssistantRunBudgetPolicy, AssistantRunBudgetScope } from "@/types/assistant-budget"

export function StudioCanvasAssistantBudget(props: {
  renewal?: boolean; settings?: boolean
  scope: AssistantRunBudgetScope; policy?: AssistantRunBudgetPolicy; preferredMode?: 'MANUAL' | 'AUTO'; quoteUpperBound?: string
  disabled: boolean; onSubmit: (input: AssistantRunBudgetInput) => Promise<unknown>; onCancel?: () => void
}) {
  return <AssistantRunBudgetEditor {...props} submitLabel={props.renewal ? '更新费用确认' : props.settings ? '保存生成预算' : props.policy ? '确认修改授权' : '确认额度并继续'}
    renderDisabledHint={(control, reason) => reason ? <StudioCanvasTooltip title={reason}>{control}</StudioCanvasTooltip> : control} />
}
