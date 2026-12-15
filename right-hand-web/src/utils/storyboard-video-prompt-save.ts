import {translate as translateGlobal} from '@/locales'
import {EDIT_ASSET_PROMPT_MAX_CHARS} from './html-plain'

function validateRequiredVideoPrompt(
    value: string,
    maxLength = EDIT_ASSET_PROMPT_MAX_CHARS
): { ok: true } | { ok: false; message: string } {
    const text = String(value ?? '')
    if (!text.trim()) {
        return {
            ok: false,
            message: translateGlobal('components.supporting.utils.storyboard.video.prompt.save.e0bcd72b')
        }
    }
    if (text.length > maxLength) {
        return {
            ok: false,
            message: translateGlobal('components.supporting.utils.storyboard.video.prompt.save.e65b254c', {
                p0: (text.length) ?? '',
                p1: (maxLength) ?? ''
            })
        }
    }
    return {ok: true}
}

export function validateMultiParamVideoPromptPlain(
    plain: string,
    maxLength = EDIT_ASSET_PROMPT_MAX_CHARS
): { ok: true } | { ok: false; message: string } {
    return validateRequiredVideoPrompt(plain, maxLength)
}

export function validateImageToVideoPromptPlain(
    plain: string,
    maxLength = EDIT_ASSET_PROMPT_MAX_CHARS
): { ok: true } | { ok: false; message: string } {
    return validateRequiredVideoPrompt(plain, maxLength)
}

export function validateGridVideoPromptPlain(
    plain: string,
    maxLength = EDIT_ASSET_PROMPT_MAX_CHARS
): { ok: true } | { ok: false; message: string } {
    return validateRequiredVideoPrompt(plain, maxLength)
}

export function validateEdgeVideoPromptPlain(
    plain: string,
    maxLength = EDIT_ASSET_PROMPT_MAX_CHARS
): { ok: true } | { ok: false; message: string } {
    const text = String(plain ?? '')
    if (!text.trim()) return {ok: true}
    if (text.length > maxLength) {
        return {
            ok: false,
            message: translateGlobal('components.supporting.utils.storyboard.video.prompt.save.e65b254c', {
                p0: (text.length) ?? '',
                p1: (maxLength) ?? ''
            })
        }
    }
    return {ok: true}
}

export function validateStoryboardVideoPromptPlain(
    plain: string,
    maxLength = EDIT_ASSET_PROMPT_MAX_CHARS
): { ok: true } | { ok: false; message: string } {
    return validateImageToVideoPromptPlain(plain, maxLength)
}
