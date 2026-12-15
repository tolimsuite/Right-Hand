import {translate as translateGlobal} from '@/locales'
import enUS from '@/locales/en-US/en-US'
import zhCN from '@/locales/zh-CN/zh-CN'
import {ASSISTANT_DEFAULT_SESSION_TITLE} from './assistant-compatibility'

const DEFAULT_TITLE_KEY = 'components.assistant.assistant.session.panel.defaultSessionTitle'

const DEFAULT_TITLE_KEYS = [
    DEFAULT_TITLE_KEY,
    'components.supporting.utils.assistant.assistant.session.store.15410133',
    'components.supporting.utils.assistant.assistant.wire.15410133',
    'components.supporting.utils.assistant.local.canvas.assistant.15410133',
    'components.supporting.utils.home.sidebar.history.15410133'
] as const

const KNOWN_DEFAULT_TITLES = new Set<string>([ASSISTANT_DEFAULT_SESSION_TITLE])
for (const dictionary of [enUS, zhCN]) {
    for (const key of DEFAULT_TITLE_KEYS) {
        const title = dictionary[key]
        if (title) KNOWN_DEFAULT_TITLES.add(title)
    }
}

export function currentAssistantDefaultSessionTitle(): string {
    return translateGlobal(DEFAULT_TITLE_KEY)
}

export function isAssistantDefaultSessionTitle(title: string | null | undefined): boolean {
    const raw = String(title ?? '').trim()
    return KNOWN_DEFAULT_TITLES.has(raw) || raw === currentAssistantDefaultSessionTitle()
}
