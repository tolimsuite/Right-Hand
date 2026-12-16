import {translate as translateGlobal} from '@/locales'
import type {UserTextGenerationRequest} from '@/types/generation-api'
import {canvasApiStreamPost} from '@/utils/canvas/canvas-api-client'
import {parseSseEventBlock} from '@/utils/sse-event-block'

export function promptOptimizationRequest(
    modelName: string,
    prompt: string,
    mediaKind: 'image' | 'video' | 'text'
): UserTextGenerationRequest {
    return {
        modelName,
        clientRequestId: 'prompt-optimization-quote',
        prompt: translateGlobal('components.utils.studio.prompt.optimization.e786a604', {
            p0:
                (mediaKind === 'text'
                    ? translateGlobal('components.utils.studio.prompt.optimization.2a405997')
                    : mediaKind === 'video'
                      ? translateGlobal('components.utils.studio.prompt.optimization.f0387568')
                      : translateGlobal('components.utils.studio.prompt.optimization.1f7ddfb7')) ?? '',
            p1:
                (mediaKind === 'text'
                    ? translateGlobal('components.utils.studio.prompt.optimization.416e70cd')
                    : translateGlobal('components.utils.studio.prompt.optimization.96fdbaeb')) ?? '',
            p2:
                (mediaKind === 'video'
                    ? translateGlobal('components.utils.studio.prompt.optimization.ca9c0dfa')
                    : '') ?? '',
            p3: prompt.trim() ?? ''
        }),
        reasoningEnabled: false,
        includeReasoning: false,
        parameters: {max_tokens: 2000},
        resultFormat: 'TEXT'
    }
}

export async function streamPromptOptimization(
    request: UserTextGenerationRequest,
    signal: AbortSignal,
    onPreview: (text: string) => void
): Promise<string> {
    const controller = new AbortController()
    const abort = () => controller.abort(signal.reason)
    signal.throwIfAborted()
    signal.addEventListener('abort', abort, {once: true})
    let timer: ReturnType<typeof setTimeout> | undefined
    let reader: ReadableStreamDefaultReader<Uint8Array> | undefined
    const armTimeout = () => {
        clearTimeout(timer)
        timer = setTimeout(
            () => controller.abort(new Error(translateGlobal('components.utils.studio.prompt.optimization.b62094ca'))),
            60000
        )
    }
    try {
        armTimeout()
        const response = await canvasApiStreamPost('/api/user/generation/text?stream=true', request, controller.signal)
        if (!response.headers.get('content-type')?.includes('text/event-stream'))
            throw new Error(translateGlobal('components.utils.studio.prompt.optimization.fb8cabfe'))
        reader = response.body?.getReader()
        if (!reader) throw new Error(translateGlobal('components.utils.studio.prompt.optimization.2386e695'))
        const decoder = new TextDecoder()
        let buffer = '',
            preview = ''
        while (true) {
            const chunk = await reader.read()
            signal.throwIfAborted()
            if (chunk.done) throw new Error(translateGlobal('components.utils.studio.prompt.optimization.a6e07d0d'))
            armTimeout()
            buffer += decoder.decode(chunk.value, {stream: true})
            if (buffer.length > 1024 * 1024)
                throw new Error(translateGlobal('components.utils.studio.prompt.optimization.e111b7fa'))
            let boundary: RegExpExecArray | null
            while ((boundary = /\r?\n\r?\n/.exec(buffer))) {
                const event = parseSseEventBlock(buffer.slice(0, boundary.index))
                buffer = buffer.slice(boundary.index + boundary[0].length)
                if (!event || !['delta', 'done', 'failed', 'detached'].includes(event.event)) continue
                const data = JSON.parse(event.data) as {content?: string; message?: string}
                if (event.event === 'failed')
                    throw new Error(
                        data.message || translateGlobal('components.utils.studio.prompt.optimization.d89f90af')
                    )
                if (event.event === 'detached')
                    throw new Error(translateGlobal('components.utils.studio.prompt.optimization.47aad98e'))
                if (typeof data.content !== 'string')
                    throw new Error(translateGlobal('components.utils.studio.prompt.optimization.878b0cae'))
                if (event.event === 'done') {
                    if (!data.content.trim())
                        throw new Error(translateGlobal('components.utils.studio.prompt.optimization.cbe26477'))
                    return data.content
                }
                preview += data.content
                if (preview.length > 1024 * 1024)
                    throw new Error(translateGlobal('components.utils.studio.prompt.optimization.65bb040f'))
                onPreview(preview)
            }
        }
    } finally {
        clearTimeout(timer)
        signal.removeEventListener('abort', abort)
        controller.abort()
        await reader?.cancel().catch(() => undefined)
    }
}
