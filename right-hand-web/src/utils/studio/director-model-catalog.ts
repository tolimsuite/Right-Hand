import {DIRECTOR_BUILTIN_MODEL_ASSETS} from '@/assets/director/model-catalog'
import {translate as translateGlobal} from '@/locales'
import type {DirectorModelAsset} from '@/types'

export const DIRECTOR_BUILTIN_MODELS = DIRECTOR_BUILTIN_MODEL_ASSETS
export type DirectorBuiltinModel = (typeof DIRECTOR_BUILTIN_MODELS)[number]

export function directorBuiltinModelUrl(model: DirectorBuiltinModel): string {
    return model.url
}

export function findDirectorBuiltinModel(assetId: string): DirectorBuiltinModel | undefined {
    return DIRECTOR_BUILTIN_MODELS.find((model) => `director-builtin-${model.id}` === assetId)
}

export function isDirectorBuiltinModelUrl(url: string): boolean {
    return DIRECTOR_BUILTIN_MODELS.some((model) => directorBuiltinModelUrl(model) === url)
}

export function createDirectorBuiltinModelAsset(model: DirectorBuiltinModel): DirectorModelAsset {
    return {
        id: `director-builtin-${model.id}`,
        name: model.name,
        fileName: model.file.split('/').at(-1)!,
        url: directorBuiltinModelUrl(model),
        format: 'glb',
        kind: 'prop',
        source: 'builtin',
        createdAt: new Date().toISOString()
    }
}

export function restoreDirectorModelAsset(asset: DirectorModelAsset): DirectorModelAsset {
    if (asset.resourceId && asset.bundle) return asset
    if (asset.source !== 'builtin') return asset
    const model = findDirectorBuiltinModel(asset.id)
    if (!model || asset.format !== 'glb' || asset.kind !== 'prop')
        throw new Error(translateGlobal('components.utils.studio.director-model-catalog.af674332'))
    return {...createDirectorBuiltinModelAsset(model), createdAt: asset.createdAt}
}
