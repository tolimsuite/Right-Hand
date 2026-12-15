import {translate as translateGlobal} from '@/locales'
import type {CreationStep} from '@/types/creation'
import type {UserProjectType} from '@/types/business-api'

export interface CreationFlowStepMeta {
    key: CreationStep
    title: string
    description: string
    guide: string
}

function createStepMeta(
    key: CreationStep,
    titleKey: string,
    descriptionKey: string,
    guideKey: string
): CreationFlowStepMeta {
    return {
        key,
        get title() {
            return translateGlobal(titleKey)
        },
        get description() {
            return translateGlobal(descriptionKey)
        },
        get guide() {
            return translateGlobal(guideKey)
        }
    }
}

export const CREATION_FLOW_STEPS: CreationFlowStepMeta[] = [
    createStepMeta(
        'global-setting',
        'components.supporting.create_flow_step.global_setting.title',
        'components.supporting.create_flow_step.global_setting.description',
        'components.supporting.create_flow_step.global_setting.guide'
    ),
    createStepMeta(
        'story-script',
        'components.supporting.create_flow_step.story_script.title',
        'components.supporting.create_flow_step.story_script.description',
        'components.supporting.create_flow_step.story_script.guide'
    ),
    createStepMeta(
        'scene-character',
        'components.supporting.create_flow_step.scene_character.title',
        'components.supporting.create_flow_step.scene_character.description',
        'components.supporting.create_flow_step.scene_character.guide'
    ),
    createStepMeta(
        'storyboard-script',
        'components.supporting.create_flow_step.storyboard_script.title',
        'components.supporting.create_flow_step.storyboard_script.description',
        'components.supporting.create_flow_step.storyboard_script.guide'
    ),
    createStepMeta(
        'storyboard-video',
        'components.supporting.create_flow_step.storyboard_video.title',
        'components.supporting.create_flow_step.storyboard_video.description',
        'components.supporting.create_flow_step.storyboard_video.guide'
    ),
    createStepMeta(
        'dubbing',
        'components.supporting.create_flow_step.dubbing.title',
        'components.supporting.create_flow_step.dubbing.description',
        'components.supporting.create_flow_step.dubbing.guide'
    ),
    createStepMeta(
        'preview',
        'components.supporting.create_flow_step.preview.title',
        'components.supporting.create_flow_step.preview.description',
        'components.supporting.create_flow_step.preview.guide'
    )
]

const stepTitleMap = {} as Record<CreationStep, string>
for (const step of CREATION_FLOW_STEPS) {
    Object.defineProperty(stepTitleMap, step.key, {
        enumerable: true,
        get: () => step.title
    })
}
export const CREATION_FLOW_STEP_TITLE_MAP = stepTitleMap

export function getCreateFlowDisplaySteps(
    projectType: UserProjectType | null | undefined
): CreationFlowStepMeta[] {
    if (projectType === 'series') {
        return CREATION_FLOW_STEPS.filter((s) => s.key !== 'global-setting')
    }
    return CREATION_FLOW_STEPS
}
