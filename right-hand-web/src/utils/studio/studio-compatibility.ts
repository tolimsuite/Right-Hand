import enUS from '@/locales/en-US/en-US'
import zhCN from '@/locales/zh-CN/zh-CN'

export const STUDIO_SCENE_PROMPT_PATTERN =
    /(?:\u573a\u666f|\u73af\u5883|\u7a7a\u95f4|\bscene\b|\benvironment\b|\bspace\b)/i
export const STUDIO_STORYBOARD_NARRATOR_SPEAKER_ID = '\u65c1\u767d'
export const STUDIO_LEGACY_VIDEO_TASK_TITLE = '\u89c6\u9891\u751f\u6210'
export const STUDIO_LEGACY_RUNNING_TASK_STAGE = '\u6b63\u5728\u6267\u884c'
export const STUDIO_LEGACY_DEFAULT_WORKSPACE_TITLES = [
    'Right-Hand \u00b7 \u672a\u547d\u540d\u4f5c\u54c1',
    'Right-Hand Studio \u00b7 \u672a\u547d\u540d\u4f5c\u54c1'
] as const

const UNTITLED_WORK_TITLES = ['\u672a\u547d\u540d\u4f5c\u54c1', 'Untitled work'] as const
const DEFAULT_WORKSPACE_TITLE_KEYS = [
    'components.utils.studio.mock.api.338aac11',
    'components.studio.flow.studio.flow.runtime.provider.2c5e61cf',
    'components.utils.studio.desktop.notification.5b6b3e3b'
] as const

const KNOWN_DEFAULT_WORKSPACE_TITLES = new Set<string>(STUDIO_LEGACY_DEFAULT_WORKSPACE_TITLES)
for (const dictionary of [enUS, zhCN]) {
    for (const key of DEFAULT_WORKSPACE_TITLE_KEYS) {
        const value = dictionary[key]
        if (!value) continue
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
