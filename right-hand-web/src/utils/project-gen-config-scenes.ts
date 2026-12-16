import {translate as translateGlobal} from '@/locales'
import type {ProjectGenConfigSceneCode} from '@/types/business-api'

export type ProjectGenConfigSceneKind = 'text' | 'image'

export interface ProjectGenConfigSceneMeta {
    sceneCode: ProjectGenConfigSceneCode | string
    label: string
    kind: ProjectGenConfigSceneKind
}

export interface ProjectGenConfigSceneGroup {
    title: string
    scenes: ProjectGenConfigSceneMeta[]
}

function createScene(
    sceneCode: ProjectGenConfigSceneCode | string,
    labelKey: string,
    kind: ProjectGenConfigSceneKind
): ProjectGenConfigSceneMeta {
    return {
        sceneCode,
        get label() {
            return translateGlobal(labelKey)
        },
        kind
    }
}

function createGroup(titleKey: string, scenes: ProjectGenConfigSceneMeta[]): ProjectGenConfigSceneGroup {
    return {
        get title() {
            return translateGlobal(titleKey)
        },
        scenes
    }
}

export const PROJECT_GEN_CONFIG_SCENE_GROUPS: ProjectGenConfigSceneGroup[] = [
    createGroup('components.supporting.project_gen_config.group.extract', [
        createScene(
            'main_character_extract',
            'components.supporting.project_gen_config.scene.character_extract',
            'text'
        ),
        createScene('main_scene_extract', 'components.supporting.project_gen_config.scene.scene_extract', 'text'),
        createScene('main_prop_extract', 'components.supporting.project_gen_config.scene.prop_extract', 'text')
    ]),
    createGroup('components.supporting.project_gen_config.group.form_text', [
        createScene('main_character_form', 'components.supporting.project_gen_config.scene.character_form', 'text'),
        createScene('main_scene_form', 'components.supporting.project_gen_config.scene.scene_form', 'text'),
        createScene('main_prop_form', 'components.supporting.project_gen_config.scene.prop_form', 'text')
    ]),
    createGroup('components.supporting.project_gen_config.group.form_image', [
        createScene('main_character_image', 'components.supporting.project_gen_config.scene.character_image', 'image'),
        createScene('main_scene_image', 'components.supporting.project_gen_config.scene.scene_image', 'image'),
        createScene('main_prop_image', 'components.supporting.project_gen_config.scene.prop_image', 'image'),
        createScene(
            'main_character_card_image',
            'components.supporting.project_gen_config.scene.character_card_image',
            'image'
        )
    ]),
    createGroup('components.supporting.project_gen_config.group.storyboard_text', [
        createScene(
            'main_storyboard_script',
            'components.supporting.project_gen_config.scene.storyboard_script',
            'text'
        ),
        createScene(
            'main_storyboard_stylist',
            'components.supporting.project_gen_config.scene.storyboard_stylist',
            'text'
        ),
        createScene(
            'main_storyboard_video_prompt',
            'components.supporting.project_gen_config.scene.storyboard_video_prompt',
            'text'
        ),
        createScene(
            'main_storyboard_video_prompt_image',
            'components.supporting.project_gen_config.scene.storyboard_video_prompt_image',
            'text'
        ),
        createScene(
            'main_storyboard_video_prompt_grid',
            'components.supporting.project_gen_config.scene.storyboard_video_prompt_grid',
            'text'
        )
    ]),
    createGroup('components.supporting.project_gen_config.group.storyboard_image', [
        createScene('main_storyboard_image', 'components.supporting.project_gen_config.scene.storyboard_image', 'image')
    ])
]

export const ALL_PROJECT_GEN_CONFIG_SCENES: ProjectGenConfigSceneMeta[] = PROJECT_GEN_CONFIG_SCENE_GROUPS.flatMap(
    (g) => g.scenes
)

export function isImageProjectGenScene(sceneCode: string): boolean {
    const hit = ALL_PROJECT_GEN_CONFIG_SCENES.find((s) => s.sceneCode === sceneCode)
    return hit?.kind === 'image'
}
