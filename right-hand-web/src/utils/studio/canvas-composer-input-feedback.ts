import {translate as translateGlobal} from '@/locales'
import {equalsLocalizedText} from '@/utils/localized-text-match'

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

const UNSUPPORTED_INPUT_RULES = [
    [
        'components.utils.match.canvas_composer_input_feedback.unsupported_video',
        'components.utils.studio.canvas.composer.input.feedback.d1dd98d8'
    ],
    [
        'components.utils.match.canvas_composer_input_feedback.unsupported_image',
        'components.utils.studio.canvas.composer.input.feedback.60bc89ab'
    ],
    [
        'components.utils.match.canvas_composer_input_feedback.unsupported_audio',
        'components.utils.studio.canvas.composer.input.feedback.d723a8fe'
    ]
] as const

export function canvasComposerInputFeedback(input: InputFeedback) {
    if (input.ruleError) return input.ruleError
    if (input.loading) return ''
    const reason =
        input.referenceError ||
        input.quoteError ||
        input.disabledReason ||
        (input.unmatched ? translateGlobal('components.utils.studio.canvas.composer.input.feedback.33e56812') : '') ||
        (input.missingPrompt
            ? translateGlobal('components.utils.studio.canvas.composer.input.feedback.cd63afa6')
            : '') ||
        input.idleReason ||
        ''
    const rule = UNSUPPORTED_INPUT_RULES.find(([matchKey]) => equalsLocalizedText(reason, matchKey))
    return rule ? translateGlobal(rule[1]) : reason
}
