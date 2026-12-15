import {translate as translateGlobal} from '@/locales'
import type {NodeData} from '@/types'

export type StoryboardCompositionCategory =
    | 'narrative'
    | 'texture'
    | 'space'
    | 'setting'

export type StoryboardCompositionRoute =
    | 'setting_edit'
    | 'multi_view'
    | 'nine_grid'
    | 'edit'

export interface StoryboardCompositionItem {
    id: string
    label: string
    category: StoryboardCompositionCategory
    showInHeader: boolean
    description: string
    promptTemplate: string
    imagePurpose: NonNullable<NodeData['imagePurpose']>
    generateRoute: StoryboardCompositionRoute
    subtitle?: string
    settingSubject?: 'scene' | 'character' | 'prop'
    benchPreset?: 'three_view' | 'multi_camera' | 'quad_grid'
}

export const STORYBOARD_COMPOSITION_CATEGORY_LABEL: Record<
    StoryboardCompositionCategory,
    string
> = {
    get narrative() {
        return translateGlobal('components.utils.studio.storyboard.composition.481026b6')
    },
    get texture() {
        return translateGlobal('components.utils.studio.storyboard.composition.78e1d078')
    },
    get space() {
        return translateGlobal('components.utils.studio.storyboard.composition.f381bbc4')
    },
    get setting() {
        return translateGlobal('components.utils.studio.storyboard.composition.1f375faa')
    }
}

type LocalizedStoryboardCompositionDefinition = Omit<
    StoryboardCompositionItem,
    'label' | 'description' | 'promptTemplate' | 'subtitle'
> & {
    labelKey: string
    descriptionKey: string
    promptTemplateKey: string
    subtitleKey?: string
}

function localizedStoryboardComposition(
    definition: LocalizedStoryboardCompositionDefinition
): StoryboardCompositionItem {
    const {labelKey, descriptionKey, promptTemplateKey, subtitleKey, ...item} = definition
    return {
        ...item,
        get label() {
            return translateGlobal(labelKey)
        },
        get description() {
            return translateGlobal(descriptionKey)
        },
        get promptTemplate() {
            return translateGlobal(promptTemplateKey)
        },
        ...(subtitleKey ? {
            get subtitle() {
                return translateGlobal(subtitleKey)
            }
        } : {})
    }
}

export const STORYBOARD_COMPOSITIONS: readonly StoryboardCompositionItem[] = [
    localizedStoryboardComposition({
        id: 'blocking_storyboard',
        labelKey: 'components.utils.studio.storyboard.composition.7b5f0281',
        category: 'narrative',
        showInHeader: false,
        descriptionKey: 'components.utils.studio.storyboard.composition.db2c9c51',
        promptTemplateKey: 'components.utils.studio.storyboard.composition.8029258a',
        imagePurpose: 'storyboard',
        generateRoute: 'edit',
        subtitleKey: 'components.utils.studio.storyboard.composition.328cdb0b',
        benchPreset: 'multi_camera'
    }),
    localizedStoryboardComposition({
        id: 'storyboard',
        labelKey: 'components.utils.studio.storyboard.composition.e1a1d4c5',
        category: 'narrative',
        showInHeader: false,
        descriptionKey: 'components.utils.studio.storyboard.composition.c60ddf0a',
        promptTemplateKey: 'components.utils.studio.storyboard.composition.d589719e',
        imagePurpose: 'storyboard',
        generateRoute: 'edit',
        subtitleKey: 'components.utils.studio.storyboard.composition.aa91b233',
        benchPreset: 'quad_grid'
    }),
    localizedStoryboardComposition({
        id: 'storyboard_25',
        labelKey: 'components.utils.studio.storyboard.composition.4a2eba9d',
        category: 'narrative',
        showInHeader: true,
        descriptionKey: 'components.utils.studio.storyboard.composition.54f6112c',
        promptTemplateKey: 'components.utils.studio.storyboard.composition.1b5bdcdf',
        imagePurpose: 'storyboard',
        generateRoute: 'nine_grid',
        subtitleKey: 'components.utils.studio.storyboard.composition.3196ff5f',
        benchPreset: 'multi_camera'
    }),
    localizedStoryboardComposition({
        id: 'plot_quad_grid',
        labelKey: 'components.utils.studio.storyboard.composition.ef00d5dc',
        category: 'narrative',
        showInHeader: true,
        descriptionKey: 'components.utils.studio.storyboard.composition.8949147c',
        promptTemplateKey: 'components.utils.studio.storyboard.composition.ebf0c020',
        imagePurpose: 'storyboard',
        generateRoute: 'nine_grid',
        subtitleKey: 'components.utils.studio.storyboard.composition.380c5144',
        benchPreset: 'quad_grid'
    }),
    localizedStoryboardComposition({
        id: 'frame_plus_3s',
        labelKey: 'components.utils.studio.storyboard.composition.fe54dbd9',
        category: 'narrative',
        showInHeader: true,
        descriptionKey: 'components.utils.studio.storyboard.composition.b2d4be20',
        promptTemplateKey: 'components.utils.studio.storyboard.composition.dee59e75',
        imagePurpose: 'storyboard',
        generateRoute: 'edit',
        subtitleKey: 'components.utils.studio.storyboard.composition.48299482'
    }),
    localizedStoryboardComposition({
        id: 'frame_minus_5s',
        labelKey: 'components.utils.studio.storyboard.composition.c8eacab2',
        category: 'narrative',
        showInHeader: true,
        descriptionKey: 'components.utils.studio.storyboard.composition.59bd0861',
        promptTemplateKey: 'components.utils.studio.storyboard.composition.18232c54',
        imagePurpose: 'storyboard',
        generateRoute: 'edit',
        subtitleKey: 'components.utils.studio.storyboard.composition.5e4ed9b7'
    }),
    localizedStoryboardComposition({
        id: 'portrait_texture',
        labelKey: 'components.utils.studio.storyboard.composition.614d8262',
        category: 'texture',
        showInHeader: false,
        descriptionKey: 'components.utils.studio.storyboard.composition.6de998d6',
        promptTemplateKey: 'components.utils.studio.storyboard.composition.0c2703a4',
        imagePurpose: 'character',
        generateRoute: 'edit',
        subtitleKey: 'components.utils.studio.storyboard.composition.a760db52'
    }),
    localizedStoryboardComposition({
        id: 'cinematic_lighting',
        labelKey: 'components.utils.studio.storyboard.composition.e17c83b8',
        category: 'texture',
        showInHeader: true,
        descriptionKey: 'components.utils.studio.storyboard.composition.f7540589',
        promptTemplateKey: 'components.utils.studio.storyboard.composition.4526cf88',
        imagePurpose: 'generic',
        generateRoute: 'edit',
        subtitleKey: 'components.utils.studio.storyboard.composition.da088cd8'
    }),
    localizedStoryboardComposition({
        id: 'panorama_720',
        labelKey: 'components.utils.studio.storyboard.composition.fc0cb623',
        category: 'space',
        showInHeader: false,
        descriptionKey: 'components.utils.studio.storyboard.composition.a7cd4706',
        promptTemplateKey: 'components.utils.studio.storyboard.composition.0a345a44',
        imagePurpose: 'scene',
        generateRoute: 'edit',
        subtitleKey: 'components.utils.studio.storyboard.composition.2ed53b4f'
    }),
    localizedStoryboardComposition({
        id: 'multi_camera_9',
        labelKey: 'components.utils.studio.storyboard.composition.b12c9b29',
        category: 'space',
        showInHeader: true,
        descriptionKey: 'components.utils.studio.storyboard.composition.f841e62c',
        promptTemplateKey: 'components.utils.studio.storyboard.composition.8e61dad1',
        imagePurpose: 'storyboard',
        generateRoute: 'multi_view',
        subtitleKey: 'components.utils.studio.storyboard.composition.7fbba1c4',
        benchPreset: 'multi_camera'
    }),
    localizedStoryboardComposition({
        id: 'character_face_three_view',
        labelKey: 'components.utils.studio.storyboard.composition.6215f4a9',
        category: 'setting',
        showInHeader: true,
        descriptionKey: 'components.utils.studio.storyboard.composition.656df29c',
        promptTemplateKey: 'components.utils.studio.storyboard.composition.1413e0b1',
        imagePurpose: 'character',
        generateRoute: 'setting_edit',
        subtitleKey: 'components.utils.studio.storyboard.composition.902feabc',
        settingSubject: 'character',
        benchPreset: 'three_view'
    }),
    localizedStoryboardComposition({
        id: 'character_setting',
        labelKey: 'components.utils.studio.storyboard.composition.59bde9b6',
        category: 'setting',
        showInHeader: true,
        descriptionKey: 'components.utils.studio.storyboard.composition.aea8ce94',
        promptTemplateKey: 'components.utils.studio.storyboard.composition.be9dc9ba',
        imagePurpose: 'character',
        generateRoute: 'setting_edit',
        subtitleKey: 'components.utils.studio.storyboard.composition.1bc45083',
        settingSubject: 'character'
    }),
    localizedStoryboardComposition({
        id: 'character_three_view',
        labelKey: 'components.utils.studio.storyboard.composition.8747c5e1',
        category: 'setting',
        showInHeader: true,
        descriptionKey: 'components.utils.studio.storyboard.composition.46926b7f',
        promptTemplateKey: 'components.utils.studio.storyboard.composition.99085706',
        imagePurpose: 'character',
        generateRoute: 'setting_edit',
        subtitleKey: 'components.utils.studio.storyboard.composition.34c9561c',
        settingSubject: 'character',
        benchPreset: 'three_view'
    }),
    localizedStoryboardComposition({
        id: 'scene_setting',
        labelKey: 'components.utils.studio.storyboard.composition.0a53809c',
        category: 'setting',
        showInHeader: true,
        descriptionKey: 'components.utils.studio.storyboard.composition.5361aca2',
        promptTemplateKey: 'components.utils.studio.storyboard.composition.4777cede',
        imagePurpose: 'scene',
        generateRoute: 'setting_edit',
        subtitleKey: 'components.utils.studio.storyboard.composition.00f2f281',
        settingSubject: 'scene',
        benchPreset: 'quad_grid'
    }),
    localizedStoryboardComposition({
        id: 'prop_setting',
        labelKey: 'components.utils.studio.storyboard.composition.10409569',
        category: 'setting',
        showInHeader: true,
        descriptionKey: 'components.utils.studio.storyboard.composition.5087c7a2',
        promptTemplateKey: 'components.utils.studio.storyboard.composition.dea020a0',
        imagePurpose: 'prop',
        generateRoute: 'setting_edit',
        subtitleKey: 'components.utils.studio.storyboard.composition.5c47f581',
        settingSubject: 'prop'
    })
]

const BY_ID = new Map(STORYBOARD_COMPOSITIONS.map((item) => [item.id, item]))

const HEADER_ORDER = [
    'scene_setting',
    'character_setting',
    'character_three_view',
    'character_face_three_view',
    'prop_setting',
    'multi_camera_9',
    'plot_quad_grid',
    'storyboard_25',
    'cinematic_lighting',
    'frame_plus_3s',
    'frame_minus_5s'
] as const

export function getStoryboardComposition(
    id: string | undefined | null
): StoryboardCompositionItem | undefined {
    if (!id) return undefined
    return BY_ID.get(id)
}

export function listStoryboardCompositionHeaderItems(): StoryboardCompositionItem[] {
    return HEADER_ORDER.map((id) => BY_ID.get(id)).filter(
        (item): item is StoryboardCompositionItem => Boolean(item?.showInHeader)
    )
}

export function groupStoryboardCompositionsByCategory(): Record<
    StoryboardCompositionCategory,
    StoryboardCompositionItem[]
> {
    const groups: Record<StoryboardCompositionCategory, StoryboardCompositionItem[]> = {
        narrative: [],
        texture: [],
        space: [],
        setting: []
    }
    for (const item of STORYBOARD_COMPOSITIONS) {
        groups[item.category].push(item)
    }
    return groups
}

export function buildStoryboardCompositionPrompt(
    item: StoryboardCompositionItem,
    userText: string
): string {
    const extra = userText.trim()
    if (!extra) return item.promptTemplate
    return translateGlobal('components.utils.studio.storyboard.composition.ce2fc2c8', {
        p0: (item.promptTemplate) ?? '',
        p1: (extra) ?? ''
    })
}

export function buildStoryboardCompositionNodePatch(
    item: StoryboardCompositionItem
): Partial<NodeData> {
    const generationOptions = item.benchPreset
        ? {benchPreset: item.benchPreset}
        : undefined
    return {
        storyboardCompositionId: item.id,
        imagePurpose: item.imagePurpose,
        ...(generationOptions ? {generationOptions} : {})
    }
}

export function buildStoryboardCompositionDerivedUpdate(
    item: StoryboardCompositionItem
): Partial<NodeData> {
    return {
        ...buildStoryboardCompositionNodePatch(item),
        prompt: '',
        status: 'empty',
        resultSummary: undefined,
        errorMessage: undefined
    }
}

export function resolveStoryboardCompositionReferenceUrl(
    node: Pick<NodeData, 'mediaUrl' | 'composerRefs'>
): string {
    const fromMedia = String(node.mediaUrl || '').trim()
    if (fromMedia) return fromMedia
    for (const ref of node.composerRefs ?? []) {
        const url = String(ref.previewUrl || '').trim()
        if (url) return url
    }
    return ''
}
