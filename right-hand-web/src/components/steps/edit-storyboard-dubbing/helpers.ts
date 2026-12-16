import {translate as translateGlobal} from '@/locales'
import type {DubbingPanel, StoryboardVideoPanel} from '@/types/creation'
import type {StoryboardRecordRow} from '@/types/business-api'
import {resolveStoryboardRecordDisplayName} from '@/utils/storyboard-record-row'
import {getPanelStoryboardVideoUrl} from '@/utils/storyboard-video-cover'
import {
    hasLegacyStoryboardGenerating,
    hasLegacyUnsetStoryboardLabel,
    replaceLegacyStoryboardGenerating,
    stripLegacyStoryboardGenerating,
    stripLegacyTrailingColon,
    stripStoryboardUnsetSuffix
} from '@/utils/steps/legacy-zh'
import type {ServerVideoThumb} from './types'

export function formatDubTime(d = new Date()) {
    const p = (n: number) => String(n).padStart(2, '0')
    return `${d.getFullYear()}-${p(d.getMonth() + 1)}-${p(d.getDate())} ${p(d.getHours())}:${p(d.getMinutes())}`
}

export function isPanelDubbingConfigured(p: DubbingPanel | undefined): boolean {
    if (!p) return false
    if (p.dubbingLipSyncVideoUrl && String(p.dubbingLipSyncVideoUrl).trim()) return true
    if (p.storyboardDubbingConfirmed === true) return true
    if (p.status === 'done') return true
    if (String(p.status) === 'done') return true
    if (p.dialogue && String(p.dialogue).trim()) return true
    if (p.dubbingVoiceName != null && String(p.dubbingVoiceName).trim() !== '') return true
    return false
}

export function mapRecordRowToVideoThumb(r: StoryboardRecordRow): ServerVideoThumb {
    const url = (r.fileUrl || '').trim()
    return {
        id: String(r.id ?? ''),
        url,
        title: resolveStoryboardRecordDisplayName(r) || undefined,
        isSelected: r.isSelected === 1,
        _serverRow: r
    }
}

export function panelHasStoryboardVideoUrl(vPanels: StoryboardVideoPanel[], idx: number): boolean {
    const panel = vPanels[idx]
    return !!getPanelStoryboardVideoUrl(panel)
}

export function formatDubbingSceneTabLabel(title: string, hasStoryboardVideo: boolean, index: number): string {
    const raw = (title || '').trim()
    if (hasStoryboardVideo) {
        return (
            stripLegacyStoryboardGenerating(raw) ||
            raw ||
            translateGlobal('components.steps.edit.storyboard.dubbing.helpers.0338f0fa', {
                p0: index + 1
            })
        )
    }
    const unsetLabel = translateGlobal('components.steps.edit.storyboard.dubbing.helpers.unset-storyboard')
    if (hasLegacyStoryboardGenerating(raw)) {
        return replaceLegacyStoryboardGenerating(raw, unsetLabel)
    }
    const base = stripLegacyTrailingColon(raw).trim() || raw
    if (!base) return translateGlobal('components.steps.edit.storyboard.dubbing.helpers.47873373', {p0: index + 1})
    return base.includes(unsetLabel) || hasLegacyUnsetStoryboardLabel(base)
        ? base
        : translateGlobal('components.steps.edit.storyboard.dubbing.helpers.90fd9224', {p0: base})
}

export function formatDubbingSceneTabPrimaryLabel(title: string, hasStoryboardVideo: boolean, index: number): string {
    const label = formatDubbingSceneTabLabel(title, hasStoryboardVideo, index)
    if (hasStoryboardVideo) return label
    return (
        stripStoryboardUnsetSuffix(
            label,
            translateGlobal('components.steps.edit.storyboard.dubbing.helpers.unset-storyboard')
        ) || label
    )
}

export function resolveEmotionApiCode(emotionNameToCode: Map<string, string>, label: string): string {
    const raw = (label || '').trim()
    if (!raw) return 'neutral'
    const hit = emotionNameToCode.get(raw)
    if (hit) return hit
    if (/^[a-z][a-z0-9_]*$/i.test(raw)) return raw.toLowerCase()
    return 'neutral'
}

export function fallbackEmotionNameToCode(): Map<string, string> {
    return new Map([
        [translateGlobal('components.steps.edit.storyboard.dubbing.helpers.a18f2e95'), 'neutral'],
        [translateGlobal('components.steps.edit.storyboard.dubbing.helpers.5c8a5606'), 'happy'],
        [translateGlobal('components.steps.edit.storyboard.dubbing.helpers.f4bb1657'), 'happy'],
        [translateGlobal('components.steps.edit.storyboard.dubbing.helpers.13fbd660'), 'sad'],
        [translateGlobal('components.steps.edit.storyboard.dubbing.helpers.9fb8b86d'), 'angry'],
        [translateGlobal('components.steps.edit.storyboard.dubbing.helpers.99843890'), 'angry'],
        [translateGlobal('components.steps.edit.storyboard.dubbing.helpers.98131397'), 'excited'],
        ['neutral', 'neutral'],
        ['happy', 'happy'],
        ['sad', 'sad'],
        ['angry', 'angry']
    ])
}

export function loadAudioDurationSec(url: string): Promise<number> {
    return new Promise((resolve, reject) => {
        const a = new Audio()
        a.preload = 'metadata'
        a.onloadedmetadata = () => {
            const d = a.duration
            a.removeAttribute('src')
            a.load()
            if (Number.isFinite(d) && d > 0) resolve(d)
            else reject(new Error(translateGlobal('components.steps.edit.storyboard.dubbing.helpers.6b3c1de7')))
        }
        a.onerror = () =>
            reject(new Error(translateGlobal('components.steps.edit.storyboard.dubbing.helpers.a79c11b6')))
        a.src = url
    })
}

export function buildTtsPreviewSignature(
    previewText: string,
    voiceLibraryId: number,
    voiceModelId: number,
    timbreCode: string
): string {
    return `${previewText}|lib:${voiceLibraryId}|model:${voiceModelId}|t:${timbreCode}`
}
