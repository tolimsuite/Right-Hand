'use client'

import {translate as translateGlobal} from '@/locales'
import {type CreationLiveGenScopeCtx, matchesCreationLiveGenScope} from '@/hooks/use-creation-live-gen-scope-guard'
import {findStoryboardVideoGenTaskInScopes} from '@/hooks/use-creation-store-hydration'
import {
    activeStoryboardVideoModalOwnedFollowIds,
    isStoryboardVideoModalRestoreFollowing
} from '@/hooks/use-storyboard-video-batch-generate'
import {suspendTaskSseFollow} from '@/hooks/use-task-sse-follow'
import {modalGenSessionScopeFromStore} from '@/utils/modal-gen-session-scope'
import {
    isStoryboardVideoModalUserDismissed,
    readStoryboardVideoModalGenSession
} from '@/utils/storyboard-video-modal-gen-session'
import type {VideoModalCtx, VideoTaskKind} from './types'

export function createVideoModalSessionScopeOps(ctx: VideoModalCtx) {
    function resolveStoryboardIdForSceneIndex(sceneIdx: number): string {
        const raw = ctx.props().scenes[sceneIdx]?.storyboardId
        const id = Number(raw)
        if (Number.isFinite(id) && id > 0) return String(id)
        return `idx-${sceneIdx}`
    }

    function storyboardVideoModalSessionScope() {
        return modalGenSessionScopeFromStore(ctx.store())
    }

    function suspendLateModalVideoFollowIfScopeChanged(
        taskId: number,
        taskScope: CreationLiveGenScopeCtx
    ) {
        if (typeof window === 'undefined') return
        queueMicrotask(() => {
            if (!matchesCreationLiveGenScope(taskScope)) suspendTaskSseFollow(taskId)
        })
    }

    function overlayKeyParts(sceneIdx: number, taskKind: string) {
        return {
            editorScopeKey: ctx.props().editorScopeKey,
            sceneIdx,
            entityId: resolveStoryboardIdForSceneIndex(sceneIdx),
            itemIdx: -1,
            taskKind
        }
    }

    function sceneStoryboardIdNum(sceneIdx: number): number | null {
        const raw = ctx.props().scenes[sceneIdx]?.storyboardId
        const id = Number(raw)
        return Number.isFinite(id) && id > 0 ? id : null
    }

    function defaultVideoProgressTextForTaskKind(taskKind?: string): string {
        if (taskKind === 'multi') return translateGlobal('components.steps.edit.storyboard.video.video.modal.session.scope.ops.cf16cea5')
        if (taskKind === 'edge') return translateGlobal('components.steps.edit.storyboard.video.video.modal.session.scope.ops.cba5174a')
        if (taskKind === 'grid') return translateGlobal('components.steps.edit.storyboard.video.video.modal.session.scope.ops.4bbc66a9')
        return translateGlobal('components.steps.edit.storyboard.video.video.modal.session.scope.ops.a05f89f0')
    }

    function normalizeModalVideoGenTaskKind(raw: unknown): VideoTaskKind {
        const k = String(raw ?? '')
            .trim()
            .toLowerCase()
        if (k === 'multi') return 'multi'
        if (k === 'edge') return 'edge'
        if (k === 'grid') return 'grid'
        return 'i2v'
    }

    function readSessionForScene(sceneIdx: number) {
        const session = readStoryboardVideoModalGenSession(storyboardVideoModalSessionScope())
        if (!session) return null
        const sid = sceneStoryboardIdNum(sceneIdx)
        if (sid != null && session.storyboardId === sid) return session
        if (session.sceneIdx === sceneIdx) return session
        return null
    }

    function resolveModalVideoGenOwnerSceneIdx(storyboardId: number): number | null {
        const sid = Number(storyboardId)
        if (!Number.isFinite(sid) || sid <= 0) return null

        const task = findStoryboardVideoGenTaskInScopes(ctx.store(), sid, ctx.route())
        const session = readStoryboardVideoModalGenSession(storyboardVideoModalSessionScope())
        const sessionActive =
            session?.storyboardId === sid &&
            !isStoryboardVideoModalUserDismissed(sid, storyboardVideoModalSessionScope()) &&
            (session.taskId != null || session.taskKind != null)
        const hasActiveGen =
            activeStoryboardVideoModalOwnedFollowIds.has(sid) ||
            isStoryboardVideoModalRestoreFollowing(sid) ||
            !!task ||
            sessionActive
        if (!hasActiveGen) return null

        if (task?.sceneIdx != null && Number.isFinite(task.sceneIdx)) {
            return task.sceneIdx
        }
        if (session?.storyboardId === sid && Number.isFinite(session.sceneIdx)) {
            return session.sceneIdx
        }
        const idx = ctx.props().scenes.findIndex((s) => Number(s?.storyboardId) === sid)
        return idx >= 0 ? idx : null
    }

    function isModalVideoGenOwnerScene(sceneIdx: number): boolean {
        const session = readSessionForScene(sceneIdx)
        if (session?.storyboardId != null) {
            return resolveModalVideoGenOwnerSceneIdx(session.storyboardId) === sceneIdx
        }
        const sid = sceneStoryboardIdNum(sceneIdx)
        if (sid == null) return false
        return resolveModalVideoGenOwnerSceneIdx(sid) === sceneIdx
    }

    function shouldRestoreStoryboardVideoGenerate(sceneIdx: number): boolean {
        const sid = sceneStoryboardIdNum(sceneIdx)
        if (sid == null) return false
        if (ctx.isStoryboardVideoPromptGeneratingForScene(sceneIdx)) return false
        return isModalVideoGenOwnerScene(sceneIdx)
    }

    function resolveVideoGenTaskSnapshotForStoryboard(storyboardId: number, sceneIdx: number) {
        const persisted = findStoryboardVideoGenTaskInScopes(ctx.store(), storyboardId, ctx.route())
        const session = readSessionForScene(sceneIdx)
        const sessionMatches =
            session?.storyboardId === storyboardId &&
            !isStoryboardVideoModalUserDismissed(storyboardId, storyboardVideoModalSessionScope())
        const sessionTaskId =
            sessionMatches && session?.taskId != null && Number(session.taskId) > 0
                ? Number(session.taskId)
                : null
        const sessionTaskKind =
            sessionMatches &&
            session?.taskKind &&
            session.taskKind !== 'video-prompt-gen' &&
            session.taskKind !== 'multi-video-prompt-gen'
                ? normalizeModalVideoGenTaskKind(session.taskKind)
                : null
        return {
            persisted,
            taskId: persisted?.taskId ?? sessionTaskId ?? null,
            taskKind: (persisted?.taskKind ?? sessionTaskKind ?? 'i2v') as VideoTaskKind
        }
    }

    function hasStoryboardVideoPendingState(storyboardId: number): boolean {
        const sid = Number(storyboardId)
        if (!Number.isFinite(sid) || sid <= 0) return false
        if (activeStoryboardVideoModalOwnedFollowIds.has(sid)) return true
        if (isStoryboardVideoModalRestoreFollowing(sid)) return true
        return !!findStoryboardVideoGenTaskInScopes(ctx.store(), sid, ctx.route())
    }

    function isStoryboardVideoGenerationInProgress(storyboardId: number | null | undefined): boolean {
        const sid = Number(storyboardId)
        if (!Number.isFinite(sid) || sid <= 0) return false
        return hasStoryboardVideoPendingState(sid)
    }

    function removeLocalGeneratingPlaceholders(videos: any[]): any[] {
        return videos.filter((v) => !v?._localGeneratingPlaceholder)
    }

    return {
        defaultVideoProgressTextForTaskKind,
        hasStoryboardVideoPendingState,
        isModalVideoGenOwnerScene,
        isStoryboardVideoGenerationInProgress,
        normalizeModalVideoGenTaskKind,
        overlayKeyParts,
        readSessionForScene,
        removeLocalGeneratingPlaceholders,
        resolveModalVideoGenOwnerSceneIdx,
        resolveStoryboardIdForSceneIndex,
        resolveVideoGenTaskSnapshotForStoryboard,
        sceneStoryboardIdNum,
        shouldRestoreStoryboardVideoGenerate,
        storyboardVideoModalSessionScope,
        suspendLateModalVideoFollowIfScopeChanged,
    }
}
