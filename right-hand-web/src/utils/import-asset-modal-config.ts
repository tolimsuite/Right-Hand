import {translate as translateGlobal} from '@/locales'
import type {CreationStep} from '@/types/creation'
import {CREATION_FLOW_STEP_TITLE_MAP} from '@/utils/create-flow-step-meta'

type LabeledCategoryRow = {
    key: string
    label: string
    labelKey: string
    apiType: string
}

function createMaterialCategoryRow(key: string, labelKey: string, apiType: string): LabeledCategoryRow {
    return {
        key,
        get label() {
            return translateGlobal(labelKey)
        },
        labelKey,
        apiType
    }
}

export const MATERIAL_CATEGORY_ROWS: LabeledCategoryRow[] = [
    createMaterialCategoryRow('scene', 'components.supporting.import_asset.label.scene_library', 'reference_scene'),
    createMaterialCategoryRow(
        'character',
        'components.supporting.import_asset.label.character_library',
        'reference_character'
    ),
    createMaterialCategoryRow('prop', 'components.supporting.import_asset.label.prop_library', 'reference_prop'),
    createMaterialCategoryRow('file', 'components.supporting.import_asset.label.file_library', 'file'),
    createMaterialCategoryRow('pose', 'components.supporting.import_asset.label.pose_library', 'pose'),
    createMaterialCategoryRow('effect', 'components.supporting.import_asset.label.effect_library', 'effect'),
    createMaterialCategoryRow(
        'expression',
        'components.supporting.import_asset.label.expression_library',
        'expression'
    ),
    createMaterialCategoryRow('draft', 'components.supporting.import_asset.label.draft_library', 'file'),
    createMaterialCategoryRow('misc', 'components.supporting.import_asset.label.misc_library', 'file'),
    createMaterialCategoryRow('style', 'components.supporting.import_asset.label.style_library', 'style')
]

type DocumentStructureRow = {
    key: string
    label: string
    labelKey?: string
    apiType: string
}

function createFlowDocumentRow(key: CreationStep, apiType = 'file'): DocumentStructureRow {
    return {
        key,
        get label() {
            return CREATION_FLOW_STEP_TITLE_MAP[key]
        },
        apiType
    }
}

export const DOCUMENT_STRUCTURE: DocumentStructureRow[] = [
    createFlowDocumentRow('global-setting'),
    createFlowDocumentRow('story-script'),
    createMaterialCategoryRow('scene-setting', 'components.supporting.import_asset.label.scene_setting', 'scene'),
    createMaterialCategoryRow(
        'character-setting',
        'components.supporting.import_asset.label.character_setting',
        'character'
    ),
    createMaterialCategoryRow('prop-setting', 'components.supporting.import_asset.label.prop_setting', 'prop'),
    createMaterialCategoryRow('scene-image', 'components.supporting.import_asset.label.scene_image', 'scene'),
    createMaterialCategoryRow(
        'character-image',
        'components.supporting.import_asset.label.character_image',
        'character'
    ),
    createMaterialCategoryRow('prop-image', 'components.supporting.import_asset.label.prop_image', 'prop'),
    createFlowDocumentRow('storyboard-script'),
    createMaterialCategoryRow('storyboard-image', 'components.supporting.import_asset.label.storyboard_image', 'file'),
    createFlowDocumentRow('storyboard-video'),
    createFlowDocumentRow('dubbing'),
    createFlowDocumentRow('preview')
]

export const CENTER_CATEGORY_TO_ASSET_TYPE: Record<string, string> = {
    script: 'file',
    role: 'character',
    scene: 'scene',
    prop: 'prop',
    role_setting: 'character',
    scene_setting: 'scene',
    prop_setting: 'prop',
    role_image: 'character',
    scene_image: 'scene',
    prop_image: 'prop',
    storyboard_script: 'file',
    storyboard_image: 'file',
    storyboard_video: 'file',
    dubbing: 'file',
    preview_video: 'file',
    global_setting: 'file'
}

function createCenterCategoryFallback(categoryCode: string, labelKey: string) {
    return {
        categoryCode,
        get categoryName() {
            return translateGlobal(labelKey)
        }
    }
}

export const CENTER_CATEGORY_FALLBACK: Array<{
    categoryCode: string
    categoryName: string
}> = [
    createCenterCategoryFallback('script', 'components.supporting.import_asset.label.script'),
    createCenterCategoryFallback('role', 'components.supporting.import_asset.label.character'),
    createCenterCategoryFallback('scene', 'components.supporting.import_asset.label.scene'),
    createCenterCategoryFallback('prop', 'components.supporting.import_asset.label.prop'),
    createCenterCategoryFallback('role_setting', 'components.supporting.import_asset.label.character_setting'),
    createCenterCategoryFallback('scene_setting', 'components.supporting.import_asset.label.scene_setting'),
    createCenterCategoryFallback('prop_setting', 'components.supporting.import_asset.label.prop_setting'),
    createCenterCategoryFallback('role_image', 'components.supporting.import_asset.label.character_image'),
    createCenterCategoryFallback('scene_image', 'components.supporting.import_asset.label.scene_image'),
    createCenterCategoryFallback('prop_image', 'components.supporting.import_asset.label.prop_image'),
    createCenterCategoryFallback('storyboard_script', 'components.supporting.import_asset.label.storyboard_script'),
    createCenterCategoryFallback('storyboard_image', 'components.supporting.import_asset.label.storyboard_image'),
    createCenterCategoryFallback('storyboard_video', 'components.supporting.import_asset.label.storyboard_video'),
    createCenterCategoryFallback('dubbing', 'components.supporting.import_asset.label.dubbing'),
    createCenterCategoryFallback('preview_video', 'components.supporting.import_asset.label.preview_video')
]

export const DOCUMENT_KEY_TO_API_TYPE: Record<string, string> = Object.fromEntries(
    DOCUMENT_STRUCTURE.map((d) => [d.key, d.apiType])
)
