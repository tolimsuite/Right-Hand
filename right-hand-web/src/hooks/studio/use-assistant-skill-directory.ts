'use client'

import {useTranslation} from '@/locales'
import {useCallback, useEffect, useRef, useState} from 'react'
import {useCanvasAssistantIdentity} from './use-canvas-assistant-identity'
import {canvasAssistantTransport} from '@/utils/canvas/canvas-assistant-transport'
import {canvasApiReadPost} from '@/utils/canvas/canvas-api-client'
import {unwrap} from '@/utils/business/shared'
import type {CanvasSkillItem} from '@/utils/studio/canvas-skill-catalog'
import type {CanvasRuntimeGroup} from '@/types/canvas-runtime-api'

type Entry = {
    code: string
    name: string
    description?: string
    iconUrl?: string
    ownerType: string
    visibility: 'PRIVATE' | 'PUBLIC'
    outputKind?: CanvasSkillItem['outputKind']
}
type Page = {items: Entry[]; pageNum: number; pageSize: number; hasMore: boolean}
type Query = {
    keyword?: string
    scope?: 'OFFICIAL' | 'OWNED'
    pageNum?: number
    code?: string
    favoriteCodes?: string[]
}
type Translate = ReturnType<typeof useTranslation>
const SKILL_GROUP_KEYS = {
    mine: 'components.supporting.hooks.studio.use.assistant.skill.directory.2808c7b1',
    official: 'components.supporting.hooks.studio.use.assistant.skill.directory.793f2545'
} as const

function read(query: Query): Promise<Page> {
    const {favoriteCodes, ...parameters} = query
    const page = query.pageNum || 1
    const codes = favoriteCodes?.slice((page - 1) * 20, page * 20)
    if (codes && !codes.length) return Promise.resolve({items: [], pageNum: page, pageSize: 20, hasMore: false})
    const body = {
        transport: 'CANVAS',
        moduleCode: 'UNIVERSAL',
        pageSize: 20,
        pageNum: 1,
        scope: 'OFFICIAL',
        ...parameters,
        ...(codes ? {codes, pageNum: 1} : {})
    }
    return canvasApiReadPost<Page>('/api/user/assistant/skills/page', body)
        .then(unwrap)
        .then((result) =>
            favoriteCodes ? {...result, pageNum: page, hasMore: favoriteCodes.length > page * 20} : result
        )
}

function item(entry: Entry, translate: Translate): CanvasSkillItem {
    return {
        code: entry.code,
        name: entry.name,
        description: entry.description || '',
        iconUrl: entry.iconUrl || '',
        own: entry.ownerType === 'USER',
        group: entry.ownerType === 'USER' ? translate(SKILL_GROUP_KEYS.mine) : translate(SKILL_GROUP_KEYS.official),
        groupCode: '',
        available: true,
        visibility: entry.visibility,
        outputKind: entry.outputKind || 'TEXT'
    }
}

function generalSkill(translate: Translate): CanvasSkillItem {
    return {
        code: '',
        name: translate('components.supporting.hooks.studio.use.assistant.skill.directory.general_name'),
        description: translate('components.supporting.hooks.studio.use.assistant.skill.directory.general_description'),
        group: '',
        groupCode: '',
        own: false,
        available: true,
        outputKind: 'TEXT',
        iconUrl: ''
    }
}

function localizeSkillItem(entry: CanvasSkillItem, translate: Translate): CanvasSkillItem {
    if (!entry.code) return generalSkill(translate)
    return {
        ...entry,
        group: entry.own ? translate(SKILL_GROUP_KEYS.mine) : translate(SKILL_GROUP_KEYS.official)
    }
}

export function useAssistantSkillDirectory() {
    const translate = useTranslation()
    const {identity, actorId} = useCanvasAssistantIdentity()
    const [state, setState] = useState({
        identity: '',
        items: [] as CanvasSkillItem[],
        loading: false,
        error: '',
        hasMore: false,
        page: 0
    })
    const [favoriteState, setFavoriteState] = useState({key: '', values: [] as string[]})
    const query = useRef<Query>({})
    const failedRead = useRef<{query: Query; append: boolean} | null>(null)
    const generation = useRef(0)
    const key = actorId
        ? `right_hand:canvas:skill_favorites:v2:${encodeURIComponent(canvasAssistantTransport.storageNamespace?.() || '')}:${actorId}`
        : ''
    const favoritesRef = useRef(favoriteState)
    favoritesRef.current = favoriteState
    useEffect(() => {
        generation.current++
        query.current = {}
        failedRead.current = null
        if (!key) return
        try {
            const values: unknown = JSON.parse(localStorage.getItem(key) || '[]')
            setFavoriteState({
                key,
                values: Array.isArray(values) ? values.filter((v): v is string => typeof v === 'string') : []
            })
        } catch {
            setFavoriteState({key, values: []})
        }
        return () => {
            generation.current++
        }
    }, [identity, key])
    const load = useCallback(
        async (next: Query, append = false) => {
            if (!actorId) return
            const serial = ++generation.current
            query.current = next
            failedRead.current = null
            setState((old) => ({
                ...old,
                identity,
                items: append && old.identity === identity ? old.items : [],
                loading: true,
                error: ''
            }))
            try {
                const page = await read(next)
                if (serial !== generation.current || identity !== canvasAssistantTransport.identityKey()) return
                setState((old) => ({
                    identity,
                    items: [
                        ...new Map(
                            [
                                ...(append && old.identity === identity ? old.items : []),
                                ...page.items.map((entry) => item(entry, translate))
                            ].map((v) => [v.code, v])
                        ).values()
                    ],
                    loading: false,
                    error: '',
                    hasMore: page.hasMore,
                    page: page.pageNum
                }))
            } catch (error) {
                if (serial === generation.current && identity === canvasAssistantTransport.identityKey()) {
                    failedRead.current = {query: next, append}
                    setState((old) => ({
                        ...old,
                        loading: false,
                        error:
                            error instanceof Error
                                ? error.message
                                : translate('components.supporting.hooks.studio.use.assistant.skill.directory.c2f00ee5')
                    }))
                }
            }
        },
        [actorId, identity, translate]
    )
    const reload = useCallback(() => {
        const failed = failedRead.current
        return failed ? load(failed.query, failed.append) : load({...query.current, pageNum: 1})
    }, [load])
    const search = useCallback(
        (keyword: string, scope: 'OFFICIAL' | 'OWNED' | 'FAVORITES' = 'OFFICIAL') =>
            load({
                keyword: keyword.trim(),
                scope: scope === 'FAVORITES' ? 'OFFICIAL' : scope,
                pageNum: 1,
                ...(scope === 'FAVORITES'
                    ? {favoriteCodes: favoritesRef.current.key === key ? [...favoritesRef.current.values] : []}
                    : {})
            }),
        [load, key]
    )
    const loadMore = useCallback(
        () =>
            state.loading || !state.hasMore
                ? Promise.resolve()
                : load(
                      {
                          ...query.current,
                          pageNum: state.page + 1
                      },
                      true
                  ),
        [load, state.loading, state.hasMore, state.page]
    )
    const resolveCode = useCallback(
        async (code: string) => {
            if (!actorId || !code) return null
            const page = await read({code})
            if (identity !== canvasAssistantTransport.identityKey()) return null
            return page.items[0] ? item(page.items[0], translate) : null
        },
        [actorId, identity, translate]
    )
    const toggleFavorite = useCallback(
        (code: string) => {
            if (!key || !code) return
            setFavoriteState((old) => {
                const values = old.key === key ? old.values : []
                const next = values.includes(code) ? values.filter((v) => v !== code) : [...values, code]
                try {
                    localStorage.setItem(key, JSON.stringify(next))
                } catch {}
                return {key, values: next}
            })
        },
        [key]
    )
    const current = state.identity === identity ? state : null
    return {
        items: [generalSkill(translate), ...(current?.items || []).map((entry) => localizeSkillItem(entry, translate))],
        groups: [] as CanvasRuntimeGroup[],
        favorites: favoriteState.key === key ? favoriteState.values : [],
        loading: current?.loading || false,
        error: current?.error || '',
        hasMore: current?.hasMore || false,
        reload,
        search,
        loadMore,
        resolveCode,
        toggleFavorite
    }
}
