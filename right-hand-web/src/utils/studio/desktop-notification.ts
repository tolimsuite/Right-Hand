import {translate as translateGlobal} from '@/locales'
import type {UserGenerationKind} from '@/types/generation-api'

export type DesktopNotificationPermission = NotificationPermission | 'unsupported'

export type DesktopNotificationPageState = {
    permission: DesktopNotificationPermission
    visible: boolean
    focused: boolean
}

export type GenerationNoticeTask = {
    kind: UserGenerationKind | 'director_space' | 'previz_scene'
    nodeId?: string
    nodeTitle?: string
    prompt?: string
    projectName?: string
    operation?: 'generate' | 'upscale'
}

export const DESKTOP_NOTIFICATION_ICON_PATH = '/media/studio/notification-icon.png'

export function shouldShowDesktopNotification(state: DesktopNotificationPageState): boolean {
    return state.permission === 'granted' && (!state.visible || !state.focused)
}

function clipNoticeText(value: string, max: number): string {
    const text = value.replace(/\s+/g, ' ').trim()
    if (!text) return ''
    if (text.length <= max) return text
    return `${text.slice(0, Math.max(1, max - 1))}…`
}

function generationKindLabel(kind: GenerationNoticeTask['kind']): string {
    if (kind === 'director_space') return translateGlobal('components.utils.studio.desktop.notification.83ccd3e1')
    if (kind === 'previz_scene') return translateGlobal('components.utils.studio.desktop.notification.129bdcad')
    return kind === 'text'
        ? translateGlobal('components.utils.studio.desktop.notification.2a405997')
        : kind === 'video'
          ? translateGlobal('components.utils.studio.desktop.notification.f0387568')
          : kind === 'audio'
            ? translateGlobal('components.utils.studio.desktop.notification.4ff8df03')
            : translateGlobal('components.utils.studio.desktop.notification.1f7ddfb7')
}

export function generationCompleteNotice(task: GenerationNoticeTask): {
    title: string
    body: string
    toastTitle: string
} {
    const label = generationKindLabel(task.kind)
    const toastTitle =
        task.operation === 'upscale'
            ? translateGlobal('components.utils.studio.desktop.notification.f610555b')
            : translateGlobal('components.utils.studio.desktop.notification.25c481fd', {p0: label ?? ''})
    const spatial = task.kind === 'director_space' || task.kind === 'previz_scene'
    const project =
        clipNoticeText(task.projectName || '', 20) ||
        (task.kind === 'director_space'
            ? translateGlobal('components.utils.studio.desktop.notification.2c6bdb8a')
            : task.kind === 'previz_scene'
              ? translateGlobal('components.utils.studio.desktop.notification.2c6bdb8a')
              : translateGlobal('components.utils.studio.desktop.notification.b27936bf'))
    const nodeTitle = clipNoticeText(task.nodeTitle || '', 24)
    const named = nodeTitle
        ? translateGlobal('components.utils.studio.desktop.notification.b963d0d3', {p0: nodeTitle})
        : ''
    const prompt = clipNoticeText(task.prompt || '', 80)
    const headline = `${project} · ${label}${spatial ? '' : translateGlobal('components.utils.studio.desktop.notification.89061bf1')}${named}`
    return {
        title: translateGlobal('components.utils.studio.desktop.notification.5b6b3e3b', {p0: toastTitle}),
        body: prompt
            ? `${headline}\n${prompt}`
            : translateGlobal('components.utils.studio.desktop.notification.604bfdfb', {p0: headline ?? ''}),
        toastTitle
    }
}

export function isNotifiableGenerationSuccess(
    kind: UserGenerationKind,
    latest?: {textContent?: string | null} | null
): boolean {
    if (!latest) return false
    if (kind === 'text' && !String(latest.textContent ?? '').trim()) return false
    return true
}

export function desktopNotificationIconUrl(origin?: string): string {
    const base = origin || (typeof location === 'undefined' ? '' : location.origin)
    if (!base) return DESKTOP_NOTIFICATION_ICON_PATH
    return new URL(DESKTOP_NOTIFICATION_ICON_PATH, base.endsWith('/') ? base : `${base}/`).href
}

function readPermission(): DesktopNotificationPermission {
    if (typeof Notification === 'undefined') return 'unsupported'
    return Notification.permission
}

function readPageState(): Pick<DesktopNotificationPageState, 'visible' | 'focused'> {
    if (typeof document === 'undefined') return {visible: true, focused: true}
    return {
        visible: document.visibilityState === 'visible',
        focused: typeof document.hasFocus === 'function' ? document.hasFocus() : true
    }
}

export async function requestDesktopNotificationPermission(): Promise<DesktopNotificationPermission> {
    if (typeof Notification === 'undefined' || typeof Notification.requestPermission !== 'function') {
        return 'unsupported'
    }
    if (Notification.permission !== 'default') return Notification.permission
    try {
        const next = await Notification.requestPermission()
        return next || readPermission()
    } catch {
        return readPermission()
    }
}

export function notifyGenerationComplete(
    task: GenerationNoticeTask,
    page?: Partial<Pick<DesktopNotificationPageState, 'visible' | 'focused'>> & {origin?: string}
): boolean {
    const state: DesktopNotificationPageState = {
        permission: readPermission(),
        ...readPageState(),
        ...(page?.visible !== undefined ? {visible: page.visible} : {}),
        ...(page?.focused !== undefined ? {focused: page.focused} : {})
    }
    if (!shouldShowDesktopNotification(state)) return false
    const notice = generationCompleteNotice(task)
    try {
        const notification = new Notification(notice.title, {
            body: notice.body,
            icon: desktopNotificationIconUrl(page?.origin),
            tag: task.nodeId ? `generation-${task.nodeId}` : undefined,
            silent: false
        })
        notification.onclick = () => {
            try {
                window.focus()
            } catch {}
            notification.close()
        }
        return true
    } catch {
        return false
    }
}
