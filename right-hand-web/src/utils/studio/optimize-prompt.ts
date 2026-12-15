import {translate as translateGlobal} from '@/locales'

export async function mockOptimizePrompt(input: string): Promise<{ thinking: string; result: string }> {
    const text = input.trim()
    if (!text) return {thinking: '', result: ''}
    return {
        thinking: translateGlobal('components.utils.studio.optimize.prompt.b8324400'),
        result: translateGlobal('components.utils.studio.optimize.prompt.dc635b0f', {p0: (text) ?? ''})
    }
}
