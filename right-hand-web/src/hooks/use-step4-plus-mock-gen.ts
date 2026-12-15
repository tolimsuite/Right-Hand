export function getStep4PlusMockGen(): { enabled: boolean } {
    if (typeof window === 'undefined') {
        return {enabled: false}
    }
    const env = process.env.NEXT_PUBLIC_MOCK_STEP4_PLUS_GEN
    if (env === '0' || env === 'false') return {enabled: false}
    if (env === '1' || env === 'true') return {enabled: true}
    return {enabled: false}
}
