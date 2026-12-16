export const STEP3_EDIT_IMAGE_GENERATING_TOOLTIP_KEY =
    'components.supporting.utils.step3.edit.image.gate.generating_tooltip'

export function isStep3ListEditImageDisabled(status: unknown): boolean {
    return (
        String(status ?? '')
            .trim()
            .toLowerCase() === 'generating'
    )
}

export function isStep3ListEditImageDisabledForSlot(input: {status: unknown; formIdUnderActiveGen?: boolean}): boolean {
    if (input.formIdUnderActiveGen) return true
    return isStep3ListEditImageDisabled(input.status)
}
