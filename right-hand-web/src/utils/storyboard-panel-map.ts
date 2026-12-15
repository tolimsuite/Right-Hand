import {translate as translateGlobal} from '@/locales'
import type {StoryboardPanel} from '@/types/creation'
import type {UserStoryboardListRow} from '@/types/business-api'
import {parseServerStoryboardId} from '@/hooks/use-storyboard-workbench-mutations'
import {scriptApiTextToEditorHtml} from '@/utils/html-plain'
import {extractStoryboardTitleSuffix, formatStoryboardScriptTitle} from '@/utils/storyboard-panel-title'
import {normalizeStoryboardReferenceImages} from '@/utils/storyboard-reference-images'

const STORYBOARD_SCRIPT_SKELETON_ID_PREFIX = 'gen-skeleton-'

export function isStoryboardScriptSkeletonPanelId(id: unknown): boolean {
    return String(id ?? '').startsWith(STORYBOARD_SCRIPT_SKELETON_ID_PREFIX)
}

export function stripStoryboardScriptSkeletonPanels(panels: StoryboardPanel[]): StoryboardPanel[] {
    return panels.filter((p) => !isStoryboardScriptSkeletonPanelId(p.id))
}

export function getPersistedStoryboardScriptPanels(panels: StoryboardPanel[]): StoryboardPanel[] {
    return stripStoryboardScriptSkeletonPanels(panels).filter(
        (p) => parseServerStoryboardId(p.id) != null
    )
}

function mapFinalImageToPanelImages(row: UserStoryboardListRow): StoryboardPanel['images'] {
    const url = (row.finalImageUrl ?? '').trim()
    if (!url) return undefined
    const imageId = row.finalImageId
    return [
        {
            id: imageId != null ? String(imageId) : `final-image-${row.id}`,
            url,
            thumbnail: url,
            title: translateGlobal('components.supporting.utils.storyboard.panel.map.69249bbd'),
            isSelected: true,
            _fromServer: true,
            _serverRow: {id: imageId ?? undefined, isSelected: 1}
        }
    ]
}

export function mapStoryboardListRowToPanel(
    row: UserStoryboardListRow,
    index: number
): StoryboardPanel {
    const story = (row.storyScript ?? '').trim()
    const dialogue = row.dialogueText != null ? String(row.dialogueText).trim() : ''
    const subtitle = row.subtitleText != null ? String(row.subtitleText).trim() : ''
    const suffix = extractStoryboardTitleSuffix(row.title)
    const finalImageUrl = (row.finalImageUrl ?? '').trim() || undefined
    const finalVideoUrl = (row.finalVideoUrl ?? '').trim() || undefined
    const finalVideoId =
        row.finalVideoId != null && Number(row.finalVideoId) > 0 ? Number(row.finalVideoId) : undefined
    const finalComposeVideoUrl = (row.finalComposeVideoUrl ?? '').trim() || undefined
    const referenceImages = normalizeStoryboardReferenceImages(row.referenceImages)
    const speakerRoles = Array.isArray(row.speakerRoles) ? row.speakerRoles : undefined
    const speakerVoices = Array.isArray(row.speakerVoices) ? row.speakerVoices : undefined
    return {
        id: String(row.id),
        title: formatStoryboardScriptTitle(index, suffix),
        scriptContent: story ? scriptApiTextToEditorHtml(story) : undefined,
        dialogueText: dialogue || undefined,
        subtitleText: subtitle || undefined,
        voiceType: row.voiceType != null ? String(row.voiceType) : undefined,
        speakerRoles,
        speakerVoices,
        audioStatus: row.audioStatus != null ? String(row.audioStatus) : undefined,
        finalImageUrl,
        finalVideoUrl,
        finalVideoId,
        finalComposeVideoUrl,
        referenceImages: referenceImages.length > 0 ? referenceImages : undefined,
        images: mapFinalImageToPanelImages(row)
    }
}
