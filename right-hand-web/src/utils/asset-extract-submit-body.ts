import type {AssetExtractType, UserAssetExtractParallelRequest} from '@/types/business-api'
import type {RouteLikeLocation} from '@/types/route-like'
import type {ExtractModelCodes} from '@/utils/extract-agent-biz'
import {buildParallelExtractSubmitPayload} from '@/utils/project-gen-config'
import {resolveStoryScriptSaveContext} from '@/utils/story-script-save-context'

type AssetExtractCreationStore = Parameters<typeof resolveStoryScriptSaveContext>[0]

interface BuildAssetExtractSubmitBodyOptions {
    store: AssetExtractCreationStore
    route: RouteLikeLocation
    extractTypes: AssetExtractType[]
    modelCodes: ExtractModelCodes
    manualModelPickByKind?: Partial<Record<AssetExtractType, boolean>>
    overwrite?: boolean
}

export async function buildAssetExtractSubmitBody(
    options: BuildAssetExtractSubmitBodyOptions
): Promise<UserAssetExtractParallelRequest | null> {
    const context = await resolveStoryScriptSaveContext(options.store, options.route)
    if (!context) return null

    const extractTypes = [...options.extractTypes]
    const manualModelOverrides: Partial<Record<AssetExtractType, string>> = {}
    for (const type of extractTypes) {
        if (!options.manualModelPickByKind?.[type]) continue
        const modelCode = String(options.modelCodes[type] || '').trim()
        if (modelCode) manualModelOverrides[type] = modelCode
    }

    const configured = await buildParallelExtractSubmitPayload(
        context.projectId,
        extractTypes,
        manualModelOverrides
    )
    return {
        projectId: context.projectId,
        episodeId: context.episodeId,
        extractTypes,
        agentCodes: configured.agentCodes,
        ...(configured.modelCodes ? {modelCodes: configured.modelCodes} : {}),
        overwrite: options.overwrite === true
    }
}
