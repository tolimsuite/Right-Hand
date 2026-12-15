import {i18n, translate as translateGlobal} from '@/locales'
import type {StoryScriptSaveStatus} from '@/utils/story-script-persistence'

export function formatStoryScriptAutosaveHint(
    status: StoryScriptSaveStatus,
    lastSavedAt: number | null
): string {
    if (status === 'dirty' || status === 'saving') return translateGlobal('components.supporting.utils.story.script.autosave.hint.7a29b878')
    if (status === 'error') return translateGlobal('components.supporting.utils.story.script.autosave.hint.bf2ff699')
    if (status === 'conflict') return translateGlobal('components.supporting.utils.story.script.autosave.hint.2358907b')
    if (!lastSavedAt) return translateGlobal('components.supporting.utils.story.script.autosave.hint.3301b8f9')
    const time = i18n.formatDate(lastSavedAt, {
        hour: '2-digit',
        minute: '2-digit',
        hour12: false
    })
    return translateGlobal('components.supporting.utils.story.script.autosave.hint.e35f9f34', {p0: time})
}
