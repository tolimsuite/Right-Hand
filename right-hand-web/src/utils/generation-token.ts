export interface GenerationToken {
    current: number
}

export function advanceGenerationToken(token: GenerationToken): number {
    token.current += 1
    return token.current
}

export function invalidateGenerationToken(token: GenerationToken): void {
    token.current += 1
}

export function replaceRefValue<T>(ref: { current: T }, value: T): void {
    ref.current = value
}
