import {translate as translateGlobal} from '@/locales'

export interface HomeSidebarConversation {
    id: string
    title: string
    updatedAt: string
    moduleCode: 'UNIVERSAL' | 'SCREENWRITER'
}

export interface HomeSidebarCanvas {
    id: string
    title: string
    updatedAt: string
    nodeCount: number
}

export interface HomeSidebarHistory {
    conversations: HomeSidebarConversation[]
    canvases: HomeSidebarCanvas[]
}

const ASSISTANT_STORAGE_KEY = 'right_hand:local_assistant:v1'
const LOCAL_CANVAS_STORAGE_KEY = 'right_hand:studio_mock:v1:local_free'
const MAX_ITEMS = 50

export function readHomeSidebarConversations(storage: Storage): HomeSidebarConversation[] {
    try {
        const raw = storage.getItem(ASSISTANT_STORAGE_KEY)
        if (!raw) return []
        const parsed = JSON.parse(raw) as {sessions?: unknown} | null
        if (!parsed || !Array.isArray(parsed.sessions)) return []
        const items = parsed.sessions.flatMap((entry): HomeSidebarConversation[] => {
            if (!entry || typeof entry !== 'object') return []
            const session = entry as Record<string, unknown>
            if (typeof session.sessionId !== 'string' || !session.sessionId) return []
            const title =
                typeof session.title === 'string' && session.title.trim()
                    ? session.title.trim()
                    : translateGlobal('components.supporting.utils.home.sidebar.history.15410133')
            const updatedAt = typeof session.updatedAt === 'string' ? session.updatedAt : ''
            const moduleCode = session.moduleCode === 'SCREENWRITER' ? 'SCREENWRITER' : 'UNIVERSAL'
            return [{id: session.sessionId, title, updatedAt, moduleCode}]
        })
        return items.sort((left, right) => right.updatedAt.localeCompare(left.updatedAt)).slice(0, MAX_ITEMS)
    } catch {
        return []
    }
}

export function readHomeSidebarCanvases(storage: Storage): HomeSidebarCanvas[] {
    try {
        const raw = storage.getItem(LOCAL_CANVAS_STORAGE_KEY)
        if (!raw) return []
        const parsed = JSON.parse(raw) as Record<string, unknown> | null
        if (!parsed) return []
        const title =
            typeof parsed.title === 'string' && parsed.title.trim()
                ? parsed.title.trim()
                : translateGlobal('components.supporting.utils.home.sidebar.history.73c886a9')
        const updatedAt = typeof parsed.savedAt === 'string' ? parsed.savedAt : ''
        const nodeCount = Array.isArray(parsed.nodes) ? parsed.nodes.length : 0
        return [{id: 'local_free', title, updatedAt, nodeCount}]
    } catch {
        return []
    }
}

export function readHomeSidebarHistory(storage: Storage): HomeSidebarHistory {
    return {
        conversations: readHomeSidebarConversations(storage),
        canvases: readHomeSidebarCanvases(storage)
    }
}
