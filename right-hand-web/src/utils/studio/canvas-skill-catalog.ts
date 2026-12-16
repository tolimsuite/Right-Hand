import {translate as translateGlobal} from '@/locales'
import type {CanvasRuntimeGroup, CanvasRuntimeMember, CanvasRuntimeOutputKind} from '@/types/canvas-runtime-api'
import type {AssistantCapabilities} from '@/types/assistant-api'

export type CanvasSkillItem = {
    code: string
    name: string
    description: string
    group: string
    groupCode: string
    own: boolean
    available: boolean
    outputKind: CanvasRuntimeOutputKind
    iconUrl: string
    unavailableReason?: string
    visibility?: 'PRIVATE' | 'PUBLIC'
}

export type CanvasOwnSkill = {
    id: string
    skillCode: string
    name: string
    description?: string
    status: '0' | '1'
    currentVersionId?: string | null
    iconUrl?: string
    visibility?: 'PRIVATE' | 'PUBLIC'
}

function generalSkill(): CanvasSkillItem {
    return {
        code: '',
        name: translateGlobal('components.utils.studio.canvas.skill.catalog.d6e47e42'),
        description: translateGlobal('components.utils.studio.canvas.skill.catalog.d22f4e80'),
        group: translateGlobal('components.utils.studio.canvas.skill.catalog.707fc798'),
        groupCode: '',
        own: false,
        available: true,
        outputKind: 'TEXT',
        iconUrl: ''
    }
}

export function reconcileCanvasAssistantSkills(
    directory: CanvasSkillItem[],
    authorized: NonNullable<AssistantCapabilities['universalSkills']>
): CanvasSkillItem[] {
    const metadata = new Map(directory.map((item) => [item.code, item]))
    const callable = new Set(authorized.map((item) => item.code))
    return [
        metadata.get('') || generalSkill(),
        ...authorized.map((item) => {
            const existing = metadata.get(item.code)
            return {
                ...existing,
                code: item.code,
                name: item.name,
                description: item.description || existing?.description || '',
                group: existing?.group || translateGlobal('components.utils.studio.canvas.skill.catalog.b146c368'),
                groupCode: existing?.groupCode || 'assistant-universal',
                own: existing?.own || false,
                available: true,
                outputKind: existing?.outputKind || 'TEXT',
                iconUrl: existing?.iconUrl || '',
                unavailableReason: undefined
            } satisfies CanvasSkillItem
        }),
        ...directory
            .filter((item) => item.code && item.own && !callable.has(item.code))
            .map((item) => ({
                ...item,
                available: false,
                unavailableReason: item.available
                    ? translateGlobal('components.utils.studio.canvas.skill.catalog.c4d176bf')
                    : item.unavailableReason
            }))
    ]
}

export function buildCanvasSkillItems(input: {
    groups: CanvasRuntimeGroup[]
    members: CanvasRuntimeMember[]
    mine: CanvasOwnSkill[]
}): CanvasSkillItem[] {
    const groupNames = new Map(input.groups.map((group) => [group.groupCode, group.name]))
    const ownCodes = new Set(input.mine.map((skill) => skill.skillCode))
    const known = new Set<string>()
    const published = input.members
        .filter((member) => member.memberType === 'SKILL')
        .flatMap((member) => {
            if (known.has(member.memberCode)) return []
            known.add(member.memberCode)
            return [
                {
                    code: member.memberCode,
                    name: member.name,
                    description: member.description || '',
                    group:
                        groupNames.get(member.groupCode) ||
                        translateGlobal('components.utils.studio.canvas.skill.catalog.156201ad'),
                    groupCode: member.groupCode,
                    own: ownCodes.has(member.memberCode),
                    available: true,
                    outputKind: member.outputKind,
                    iconUrl: member.iconUrl || ''
                } satisfies CanvasSkillItem
            ]
        })
    const drafts = input.mine
        .filter((skill) => !known.has(skill.skillCode))
        .map((skill) => ({
            code: skill.skillCode,
            name: skill.name,
            description: skill.description || '',
            group: translateGlobal('components.utils.studio.canvas.skill.catalog.30eb2844'),
            groupCode: 'mine',
            own: true,
            available: false,
            outputKind: 'TEXT' as const,
            iconUrl: skill.iconUrl || '',
            visibility: skill.visibility,
            unavailableReason:
                skill.status === '1'
                    ? translateGlobal('components.utils.studio.canvas.skill.catalog.dbe8c4fd')
                    : skill.currentVersionId
                      ? translateGlobal('components.utils.studio.canvas.skill.catalog.a155dd70')
                      : translateGlobal('components.utils.studio.canvas.skill.catalog.7607073d')
        }))
    return [generalSkill(), ...published, ...drafts]
}

export function filterCanvasSkillItems(
    items: CanvasSkillItem[],
    input: {tab: 'general' | 'favorites' | 'mine'; query: string; favorites: string[]}
): CanvasSkillItem[] {
    const needle = input.query.trim().toLocaleLowerCase()
    return items.filter((item) => {
        if (input.tab === 'general' && !item.available) return false
        if (input.tab === 'favorites' && !input.favorites.includes(item.code)) return false
        if (input.tab === 'mine' && !item.own) return false
        if (!needle) return true
        return `${item.name} ${item.code} ${item.description} ${item.group}`.toLocaleLowerCase().includes(needle)
    })
}

export function canvasSkillOutputLabel(kind: CanvasRuntimeOutputKind): string {
    if (kind === 'VIDEO') return translateGlobal('components.utils.studio.canvas.skill.catalog.f0387568')
    if (kind === 'IMAGE') return translateGlobal('components.utils.studio.canvas.skill.catalog.1f7ddfb7')
    return translateGlobal('components.utils.studio.canvas.skill.catalog.2a405997')
}

export type StudioSkillSlashToken = {start: number; query: string}

export function studioSkillSlashQuery(value: string, cursor: number): StudioSkillSlashToken | null {
    const head = value.slice(0, Math.max(0, cursor))
    const match = /(?:^|\s)\/([^\s/]*)$/.exec(head)
    if (!match) return null
    const query = match[1]
    return {start: head.length - query.length - 1, query}
}

export function listStudioSkillSlashChoices(
    items: CanvasSkillItem[],
    favorites: string[],
    query: string
): CanvasSkillItem[] {
    const needle = query.trim().toLocaleLowerCase()
    const usable = items.filter((item) => item.available)
    if (needle) {
        return usable
            .filter((item) => `${item.name} ${item.code} ${item.description}`.toLocaleLowerCase().includes(needle))
            .slice(0, 12)
    }
    const favoriteSet = new Set(favorites)
    const general = usable.filter((item) => !item.code)
    const favorite = usable.filter((item) => item.code && favoriteSet.has(item.code))
    const rest = usable.filter((item) => item.code && !favoriteSet.has(item.code))
    return [...general, ...favorite, ...rest].slice(0, 8)
}

export function applyStudioSkillSlashChoice(value: string, token: StudioSkillSlashToken): string {
    const end = token.start + 1 + token.query.length
    return `${value.slice(0, token.start)}${value.slice(end)}`.replace(/[ \t]{2,}/g, ' ')
}
