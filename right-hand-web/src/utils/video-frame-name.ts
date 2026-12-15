import {translate as translateGlobal} from '@/locales'

function pad2(value: number): string {
    return String(value).padStart(2, '0')
}

function pad3(value: number): string {
    return String(value).padStart(3, '0')
}

export function formatVideoFrameName(
    sourceLabel: string,
    capturedAtMs: number,
    at: Date = new Date()
): string {
    const label = String(sourceLabel || translateGlobal('components.supporting.utils.video.frame.name.47cee22c')).trim() || translateGlobal('components.supporting.utils.video.frame.name.47cee22c')
    const milliseconds = Math.max(0, Math.floor(Number(capturedAtMs) || 0))
    const timePart = `${pad2(Math.floor(milliseconds / 1000))}.${pad3(milliseconds % 1000)}`
    const stamp =
        `${at.getFullYear()}${pad2(at.getMonth() + 1)}${pad2(at.getDate())}` +
        `${pad2(at.getHours())}${pad2(at.getMinutes())}`
    return translateGlobal('components.supporting.utils.video.frame.name.2610d6ee', {
        p0: (label) ?? '',
        p1: (timePart) ?? '',
        p2: (stamp) ?? ''
    })
}
