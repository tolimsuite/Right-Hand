import type {
  UserAssetRpsFormRow,
  UserAssetRpsRow,
  UserAssetRpsUpdateFormRequest
} from '~/types/business-api'
import { userAssetRpsUpdateForm } from '~/utils/business-api'
import { htmlToPlainPreserveLineBreaks } from '~/utils/html-plain'
import { plainPromptTextToEditorHtml } from '~/utils/storyboard-prompt-asset-ref'

type RpsSettingPromptVariant = 'scene' | 'character' | 'prop'

export type RpsSettingEditorState = {
  content: string
  isNew?: boolean
  formId?: number
  createSource?: string | null
}

function validFormId(value: unknown): number | null {
  const id = Number(value)
  return Number.isFinite(id) && id > 0 ? id : null
}

export function primarySettingForm(raw: UserAssetRpsRow): UserAssetRpsFormRow | null {
  const forms = Array.isArray(raw.forms) ? raw.forms : []
  return forms.find((form) => validFormId(form?.id) != null) ?? forms[0] ?? null
}

export function rpsFormPrompt(
  form: UserAssetRpsFormRow | null,
  variant: RpsSettingPromptVariant
): string {
  if (!form) return ''
  const value = variant === 'character' ? form.descriptions : form.prompt
  return typeof value === 'string' ? value.trim() : ''
}

export function settingEditorStateFromRpsRow(
  raw: UserAssetRpsRow,
  variant: RpsSettingPromptVariant
): RpsSettingEditorState {
  return settingEditorStateFromRpsForm(primarySettingForm(raw), variant)
}

export function settingEditorStateFromRpsForm(
  form: UserAssetRpsFormRow | null,
  variant: RpsSettingPromptVariant
): RpsSettingEditorState {
  const prompt = rpsFormPrompt(form, variant)
  const formId = validFormId(form?.id)
  return {
    content: plainPromptTextToEditorHtml(prompt),
    isNew: !prompt,
    ...(formId != null ? { formId } : {}),
    createSource: form?.createSource ?? null
  }
}

export function isRpsSettingPromptEditable(
  setting: RpsSettingEditorState | null | undefined
): boolean {
  return validFormId(setting?.formId) != null
}

export function buildRpsSettingPromptUpdateRequest(
  variant: RpsSettingPromptVariant,
  formId: number,
  editorContent: string
): UserAssetRpsUpdateFormRequest {
  const prompt = htmlToPlainPreserveLineBreaks(editorContent)
  return variant === 'character'
    ? { id: formId, descriptions: prompt }
    : { id: formId, prompt }
}

export async function saveRpsSettingPrompt(
  variant: RpsSettingPromptVariant,
  setting: RpsSettingEditorState | null | undefined,
  editorContent: string
): Promise<RpsSettingEditorState> {
  if (!isRpsSettingPromptEditable(setting)) {
    throw new Error('形态信息不存在，请刷新后重试')
  }
  const formId = validFormId(setting?.formId)
  if (formId == null) {
    throw new Error('形态信息不存在，请刷新后重试')
  }

  const updated = await userAssetRpsUpdateForm(
    buildRpsSettingPromptUpdateRequest(variant, formId, editorContent)
  )
  const updatedPrompt = rpsFormPrompt(updated, variant)
  const nextFormId = validFormId(updated?.id) ?? formId
  const content = updatedPrompt ? plainPromptTextToEditorHtml(updatedPrompt) : editorContent

  return {
    ...setting,
    content,
    isNew: false,
    formId: nextFormId,
    createSource: updated?.createSource ?? setting?.createSource ?? null
  }
}
