const CHINESE_CONFIRMATION_PATTERN = /^(?:继续|确认|下一步|开始|可以)(?:执行|生成|继续)?[。！!\s]*$/
const ENGLISH_CONFIRMATION_PATTERN =
    /^(?:continue|confirm|next|start|ok|okay|go|yes|proceed)(?:\s+(?:execute|generate|continue|start))?[\s.!?,，。！？]*$/i

export function isStudioPipelineConfirmationReply(text: string | null | undefined): boolean {
    const value = String(text ?? '').trim()
    if (!value) return false
    return CHINESE_CONFIRMATION_PATTERN.test(value) || ENGLISH_CONFIRMATION_PATTERN.test(value)
}
