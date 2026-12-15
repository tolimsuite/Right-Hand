import {translate as translateGlobal} from '@/locales'

interface InputFeedback {
    ruleError?: string | null
    referenceError?: string | null
    quoteError?: string | null
    disabledReason?: string | null
    idleReason?: string
    missingPrompt: boolean
    unmatched: boolean
    loading: boolean
}

const UNSUPPORTED_INPUT_KEYS: Record<string, string> = {
    '\u6a21\u578b\u4e0d\u652f\u6301\u89c6\u9891': 'components.utils.studio.canvas.composer.input.feedback.d1dd98d8',
    '\u6a21\u578b\u4e0d\u652f\u6301\u56fe\u7247': 'components.utils.studio.canvas.composer.input.feedback.60bc89ab',
    '\u6a21\u578b\u4e0d\u652f\u6301\u97f3\u9891': 'components.utils.studio.canvas.composer.input.feedback.d723a8fe'
}

export function canvasComposerInputFeedback(input: InputFeedback) {
    if (input.ruleError) return input.ruleError
    if (input.loading) return ''
    const reason = input.referenceError || input.quoteError || input.disabledReason
        || (input.unmatched ? translateGlobal('components.utils.studio.canvas.composer.input.feedback.33e56812') : '')
        || (input.missingPrompt ? translateGlobal('components.utils.studio.canvas.composer.input.feedback.cd63afa6') : '') || input.idleReason || ''
    const unsupportedKey = UNSUPPORTED_INPUT_KEYS[reason]
    return unsupportedKey ? translateGlobal(unsupportedKey) : reason
}
