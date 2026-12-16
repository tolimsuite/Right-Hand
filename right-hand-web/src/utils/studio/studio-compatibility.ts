import {localeMessageValues} from '@/locales/locale-values'

const SCENE_PROMPT_KEYS = [
    'components.utils.studio.compatibility.scene_prompt_scene',
    'components.utils.studio.compatibility.scene_prompt_environment',
    'components.utils.studio.compatibility.scene_prompt_space'
] as const

function escapeRegExp(value: string): string {
    return value.replace(/[.*+?^${}()|[\]\\]/g, '\\$&')
}

const scenePromptTerms = SCENE_PROMPT_KEYS.flatMap(localeMessageValues).map(escapeRegExp)
export const STUDIO_SCENE_PROMPT_PATTERN = new RegExp(`(?:${scenePromptTerms.join('|')})`, 'i')
export const STUDIO_STORYBOARD_NARRATOR_SPEAKER_ID = localeMessageValues(
    'components.supporting.hooks.use.create.flow.storyboard.sync.3bb1c2c0'
)[0]!
export const STUDIO_LEGACY_VIDEO_TASK_TITLE = localeMessageValues(
    'components.assistant.assistant.result.cards.e8651a35'
)[0]!
export const STUDIO_LEGACY_RUNNING_TASK_STAGE = localeMessageValues(
    'components.utils.studio.compatibility.running_task_stage'
)[0]!
export const STUDIO_LEGACY_DEFAULT_WORKSPACE_TITLES = [
    ...localeMessageValues('components.utils.studio.compatibility.default_workspace_title'),
    ...localeMessageValues('components.utils.studio.compatibility.default_workspace_title_studio')
] as const

const UNTITLED_WORK_TITLES = localeMessageValues(
    'components.canvas.node.script.script.node.workspace.modal.9a5f9082'
) as readonly string[]
const DEFAULT_WORKSPACE_TITLE_KEYS = [
    'components.utils.studio.mock.api.338aac11',
    'components.studio.flow.studio.flow.runtime.provider.2c5e61cf',
    'components.utils.studio.desktop.notification.5b6b3e3b'
] as const

const KNOWN_DEFAULT_WORKSPACE_TITLES = new Set<string>(STUDIO_LEGACY_DEFAULT_WORKSPACE_TITLES)
for (const key of DEFAULT_WORKSPACE_TITLE_KEYS) {
    for (const value of localeMessageValues(key)) {
        KNOWN_DEFAULT_WORKSPACE_TITLES.add(value)
        if (value.includes('{p0}')) {
            for (const title of UNTITLED_WORK_TITLES) {
                KNOWN_DEFAULT_WORKSPACE_TITLES.add(value.replace('{p0}', title))
            }
        }
    }
}

export function isStudioDefaultWorkspaceTitle(title: string | null | undefined): boolean {
    const value = String(title ?? '').trim()
    return Boolean(value) && KNOWN_DEFAULT_WORKSPACE_TITLES.has(value)
}
