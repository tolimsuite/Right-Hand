
export const STEP3_EDIT_IMAGE_GENERATING_TOOLTIP =
  '图片正在生成中，请等待生成完成后再编辑'

export function isStep3ListEditImageDisabled(status: unknown): boolean {
  return String(status ?? '')
    .trim()
    .toLowerCase() === 'generating'
}

export function isStep3ListEditImageDisabledForSlot(input: {
  status: unknown
  formIdUnderActiveGen?: boolean
}): boolean {
  if (input.formIdUnderActiveGen) return true
  return isStep3ListEditImageDisabled(input.status)
}
