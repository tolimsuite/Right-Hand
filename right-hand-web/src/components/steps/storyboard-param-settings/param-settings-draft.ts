import type {MessageParams} from '@/locales'
import {
    collectStoryboardPromptAssets,
    mergePromptAssets,
    type PromptAssetItem
} from '@/utils/storyboard-prompt-asset-ref'

export type AssetCategoryKey = 'scene' | 'character' | 'prop' | 'pose' | 'expression' | 'effect' | 'draft'

export type ParamSettingsConfirmPayload = {
    sceneImages: any[]
    characterImages: any[]
    propImages: any[]
    otherImages: any[]
    nineGridEnabled: boolean
    referenceImage: {id?: string; url?: string; thumbnail?: string; title?: string} | null
    referenceImages: any[]
    selectedComposition: {key: string; value: string} | null
    selectedShotSize: {key: string; value: string} | null
    selectedCameraAngle: {key: string; value: string} | null
    selectedFocalLength: {key: string; value: string} | null
    selectedColorTone: {key: string; value: string} | null
    selectedLighting: {key: string; value: string} | null
    selectedTechnique: {key: string; value: string} | null
    compositionDesc: string
    activeSettingKey: string | null
    selectedCameraMovement: {key: string; value: string} | null
    cameraMovementDesc: string
    selectedShootingTechnique: {key: string; value: string} | null
    activeVideoSettingKey: string | null
    imageToVideoNineGridEnabled?: boolean
    imageToVideoSelectedCameraMovement?: {key: string; value: string} | null
    imageToVideoCameraMovementDesc?: string
    imageToVideoSelectedShootingTechnique?: {key: string; value: string} | null
    imageToVideoActiveVideoSettingKey?: string | null
}

export type GridImageSource = 'scene' | 'character' | 'prop' | 'other' | 'reference'

export type GridImageItem = {
    key: string
    img: any
    source: GridImageSource
    index: number
    displayName: string
    removable: boolean
}

export type ParamSettingsMode = 'storyboard' | 'imageToVideo' | 'storyboardVideo'

export interface ParamSettingsDraftState {
    sceneImages: any[]
    characterImages: any[]
    propImages: any[]
    otherImages: any[]
    nineGridEnabled: boolean
    referenceImages: any[]
    referenceImage: {id?: string; url?: string; thumbnail?: string; title?: string} | null
    i2vNineGridEnabled: boolean
    i2vSelectedCameraMovement: {key: string; value: string} | null
    i2vCameraMovementDesc: string
    i2vSelectedShootingTechnique: {key: string; value: string} | null
    i2vActiveVideoSettingKey: string | null
    selectedComposition: {key: string; value: string} | null
    selectedShotSize: {key: string; value: string} | null
    selectedCameraAngle: {key: string; value: string} | null
    selectedFocalLength: {key: string; value: string} | null
    selectedColorTone: {key: string; value: string} | null
    selectedLighting: {key: string; value: string} | null
    selectedTechnique: {key: string; value: string} | null
    compositionDesc: string
    activeSettingKey: string | null
    selectedCameraMovement: {key: string; value: string} | null
    cameraMovementDesc: string
    selectedShootingTechnique: {key: string; value: string} | null
    activeVideoSettingKey: string | null
    selectedGridKeys: Set<string>
    i2vReferenceImages: any[]
}

export const categoryDefaultNameKeys: Record<AssetCategoryKey, string> = {
    scene: 'components.steps.storyboard.param.settings.param.settings.draft.9b3f6f21',
    character: 'components.steps.storyboard.param.settings.param.settings.draft.f07d3c17',
    prop: 'components.steps.storyboard.param.settings.param.settings.draft.fc405cb4',
    pose: 'components.steps.storyboard.param.settings.param.settings.draft.01e7b4cc',
    expression: 'components.steps.storyboard.param.settings.param.settings.draft.e02bd0d9',
    effect: 'components.steps.storyboard.param.settings.param.settings.draft.4b674b2c',
    draft: 'components.steps.storyboard.param.settings.param.settings.draft.1cc68094'
}

type Translate = (key: string, params?: MessageParams) => string

export function cloneList(list: any[]) {
    return list.map((item) => ({...item}))
}

export function createEmptyParamSettingsDraft(): ParamSettingsDraftState {
    return {
        sceneImages: [],
        characterImages: [],
        propImages: [],
        otherImages: [],
        nineGridEnabled: false,
        referenceImages: [],
        referenceImage: null,
        i2vNineGridEnabled: false,
        i2vSelectedCameraMovement: null,
        i2vCameraMovementDesc: '',
        i2vSelectedShootingTechnique: null,
        i2vActiveVideoSettingKey: null,
        selectedComposition: null,
        selectedShotSize: null,
        selectedCameraAngle: null,
        selectedFocalLength: null,
        selectedColorTone: null,
        selectedLighting: null,
        selectedTechnique: null,
        compositionDesc: '',
        activeSettingKey: null,
        selectedCameraMovement: null,
        cameraMovementDesc: '',
        selectedShootingTechnique: null,
        activeVideoSettingKey: null,
        selectedGridKeys: new Set<string>(),
        i2vReferenceImages: []
    }
}

export function buildGridItems(
    mode: ParamSettingsMode,
    draft: ParamSettingsDraftState,
    translate: Translate
): GridImageItem[] {
    if (mode === 'storyboardVideo') {
        return draft.referenceImages
            .filter((img) => img?.url || img?.thumbnail)
            .map((img, index) => ({
                key: `reference-${img.id || index}`,
                img,
                source: 'reference' as GridImageSource,
                index,
                displayName:
                    img.title ||
                    img.name ||
                    translate('components.steps.storyboard.param.settings.param.settings.draft.d2e28ec1', {
                        p0: index + 1
                    }),
                removable: true
            }))
    }

    const items: GridImageItem[] = []
    draft.sceneImages.forEach((img, index) => {
        items.push({
            key: `scene-${img.id || index}`,
            img,
            source: 'scene',
            index,
            displayName:
                img.title ||
                img.name ||
                translate('components.steps.storyboard.param.settings.param.settings.draft.af63fe21', {p0: index + 1}),
            removable: false
        })
    })
    draft.characterImages.forEach((img, index) => {
        items.push({
            key: `character-${img.id || index}`,
            img,
            source: 'character',
            index,
            displayName:
                img.title ||
                img.name ||
                translate('components.steps.storyboard.param.settings.param.settings.draft.457d1a09', {p0: index + 1}),
            removable: false
        })
    })
    draft.propImages.forEach((img, index) => {
        items.push({
            key: `prop-${img.id || index}`,
            img,
            source: 'prop',
            index,
            displayName:
                img.title ||
                img.name ||
                translate('components.steps.storyboard.param.settings.param.settings.draft.48ee80d6', {p0: index + 1}),
            removable: false
        })
    })
    draft.otherImages.forEach((img, index) => {
        items.push({
            key: `other-${img.id || index}`,
            img,
            source: 'other',
            index,
            displayName:
                img.title ||
                img.name ||
                translate('components.steps.storyboard.param.settings.param.settings.draft.fadafb4f', {p0: index + 1}),
            removable: true
        })
    })
    return items
}

export function computeDraftPromptAssets(
    mode: ParamSettingsMode,
    draft: ParamSettingsDraftState,
    extraPromptAssets: PromptAssetItem[],
    translate: Translate
): PromptAssetItem[] {
    const enable = mode === 'storyboard' || mode === 'imageToVideo' || mode === 'storyboardVideo'
    if (!enable) return []
    const startIndex =
        (extraPromptAssets?.length ?? 0) > 0 ? Math.max(...extraPromptAssets.map((a) => a.imageIndex)) + 1 : 1
    if (mode === 'storyboardVideo') {
        const refs = draft.referenceImages.filter((img) => img?.url || img?.thumbnail)
        if (!refs.length) {
            return extraPromptAssets?.length ? [...extraPromptAssets] : []
        }
        const local = collectStoryboardPromptAssets(
            refs.map((ref, idx) => ({
                ...ref,
                id: ref.id || `ref-${idx}-${ref.url || ref.thumbnail}`,
                title:
                    ref.title ||
                    ref.name ||
                    translate('components.steps.storyboard.param.settings.param.settings.draft.d2e28ec1', {p0: idx + 1})
            })),
            [],
            [],
            [],
            startIndex
        )
        return extraPromptAssets?.length ? mergePromptAssets(extraPromptAssets, local) : local
    }
    const local = collectStoryboardPromptAssets(
        draft.sceneImages,
        draft.characterImages,
        draft.propImages,
        draft.otherImages,
        startIndex
    )
    return extraPromptAssets?.length ? mergePromptAssets(extraPromptAssets, local) : local
}
