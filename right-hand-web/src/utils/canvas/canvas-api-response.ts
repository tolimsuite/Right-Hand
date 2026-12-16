import {translate as translateGlobal} from '@/locales'
import {parseCanvasApiJson} from '@/utils/canvas/parse-canvas-api-json'

export class CanvasResponseFormatError extends Error {
    readonly apiResponseFormatInvalid = true

    constructor(readonly status: number) {
        super(
            status === 413
                ? translateGlobal('components.supporting.utils.canvas.canvas.api.response.3749defa')
                : status >= 500
                  ? translateGlobal('components.supporting.utils.canvas.canvas.api.response.e708cbed')
                  : translateGlobal('components.supporting.utils.canvas.canvas.api.response.ce395cc2')
        )
        this.name = 'CanvasResponseFormatError'
    }
}

export function parseCanvasApiResponseBody(source: string, status: number): unknown {
    try {
        const value = parseCanvasApiJson<unknown>(source)
        if (value === null || typeof value !== 'object' || Array.isArray(value)) {
            throw new CanvasResponseFormatError(status)
        }
        return value
    } catch {
        throw new CanvasResponseFormatError(status)
    }
}

export function assertCanvasApiEnvelope(value: unknown, status: number): void {
    if (
        !value ||
        typeof value !== 'object' ||
        Array.isArray(value) ||
        typeof (value as {code?: unknown}).code !== 'number'
    ) {
        throw new CanvasResponseFormatError(status)
    }
}
