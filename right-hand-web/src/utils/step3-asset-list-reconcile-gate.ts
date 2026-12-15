export function shouldPreserveStep3GeneratingOnAssetListReconcile(input: {
    underActiveFormImageGen: boolean
    previousStatus: string | undefined
    assetBootstrapReady: boolean
    flowStepGenerating: boolean
}): boolean {
    if (input.underActiveFormImageGen) return true
    if (input.previousStatus !== 'generating') return false
    return !input.assetBootstrapReady || input.flowStepGenerating
}
