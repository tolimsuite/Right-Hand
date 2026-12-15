'use client'

import {useTranslation} from '@/locales'
import {getRouteLikeSnapshot} from '@/hooks/use-route-like'
import {useCreationStore} from '@/stores/canvas/creation'
import type {StoryboardPanel} from '@/types/creation'
import type {UserStoryboardUpdateRequest} from '@/types/business-api'
import {
    userStoryboardCreate,
    userStoryboardDelete,
    userStoryboardSort,
    userStoryboardUpdate
} from '@/utils/business-api'
import {htmlToPlainPreserveLineBreaks} from '@/utils/html-plain'
import {buildStoryboardCreateRequest} from '@/utils/storyboard-create-request'
import {resolveStoryScriptSaveContext} from '@/utils/story-script-save-context'

export const STORYBOARD_DELETE_MAX_BATCH = 200

export function parseServerStoryboardId(panelId: string): number | null {
    if (!panelId || typeof panelId !== 'string') return null
    if (!/^\d+$/.test(panelId)) return null
    const n = Number(panelId)
    return Number.isFinite(n) && n > 0 ? n : null
}

export function scriptHtmlToStoryScriptApi(html: string | undefined): string | undefined {
    if (html == null) return undefined
    const t = htmlToPlainPreserveLineBreaks(html).trim()
    return t.length > 0 ? t : undefined
}

export function useStoryboardWorkbenchMutations() {
    const translate = useTranslation()

    async function getProjectEpisodeContext() {
        return resolveStoryScriptSaveContext(useCreationStore.getState(), getRouteLikeSnapshot())
    }

    async function createRemote(title?: string, sourceStoryboardId?: number) {
        const ctx = await getProjectEpisodeContext()
        if (!ctx) return null
        return userStoryboardCreate(buildStoryboardCreateRequest(ctx, title, sourceStoryboardId))
    }

    async function deleteRemote(panelId: string) {
        const id = parseServerStoryboardId(panelId)
        if (id == null) return
        await userStoryboardDelete({ids: [id]})
    }

    async function deleteRemoteBatch(panelIds: string[]): Promise<number> {
        const parsedIds = panelIds.map(parseServerStoryboardId)
        if (parsedIds.some((id) => id == null)) {
            throw new Error(translate('components.supporting.hooks.use.storyboard.workbench.mutations.077a1db4'))
        }
        const ids = [...new Set(parsedIds.filter((id): id is number => id != null))]
        if (ids.length === 0) return 0
        let total = 0
        for (let i = 0; i < ids.length; i += STORYBOARD_DELETE_MAX_BATCH) {
            const chunk = ids.slice(i, i + STORYBOARD_DELETE_MAX_BATCH)
            total += await userStoryboardDelete({ids: chunk})
        }
        return total
    }

    async function saveRemote(payload: UserStoryboardUpdateRequest) {
        await userStoryboardUpdate(payload)
    }

    async function sortRemoteToMatchPanels(panels: StoryboardPanel[]) {
        const ids = panels.map((p) => parseServerStoryboardId(p.id)).filter((x): x is number => x != null)
        if (ids.length === 0 || ids.length !== panels.length) return
        await userStoryboardSort({sortedIds: ids})
    }

    function buildSavePayload(panel: StoryboardPanel, index: number): UserStoryboardUpdateRequest | null {
        const id = parseServerStoryboardId(panel.id)
        if (id == null) return null
        const body: UserStoryboardUpdateRequest = {
            id,
            sortOrder: index + 1,
            title: panel.title
        }
        const story = scriptHtmlToStoryScriptApi(panel.scriptContent)
        if (story !== undefined) body.storyScript = story
        const d = panel.dialogueText != null ? String(panel.dialogueText).trim() : ''
        if (d) body.dialogueText = d
        return body
    }

    return {
        getProjectEpisodeContext,
        createRemote,
        deleteRemote,
        deleteRemoteBatch,
        saveRemote,
        sortRemoteToMatchPanels,
        buildSavePayload,
        parseServerStoryboardId,
        scriptHtmlToStoryScriptApi
    }
}
