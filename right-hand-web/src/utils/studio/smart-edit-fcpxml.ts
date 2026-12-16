import {translate as translateGlobal} from '@/locales'
import type {
    SmartEditAudioClip,
    SmartEditSubtitleCue,
    SmartEditTextItem,
    SmartEditTimeline,
    SmartEditTrack,
    SmartEditVideoClip
} from '@/types'
import {clipEndSeconds, smartEditMediaClips, timelineDurationSeconds} from './smart-edit'
import {validateSmartEditExport} from './smart-edit-export'

const xml = (value: string) =>
    value
        .replace(/[\x00-\x08\x0b\x0c\x0e-\x1f]/g, '')
        .replace(/&/g, '&amp;')
        .replace(/</g, '&lt;')
        .replace(/>/g, '&gt;')
        .replace(/"/g, '&quot;')
        .replace(/'/g, '&apos;')
const comment = (value: string) => `<!-- ${xml(value).replace(/--/g, '—')} -->`
export const smartEditFcpxmlTime = (seconds: number, fps = 30) => `${Math.max(0, Math.round(seconds * fps))}/${fps}s`

export function buildSmartEditFcpxml(
    timeline: SmartEditTimeline,
    options: {
        projectName: string
        width: number
        height: number
        fps?: number
        hiddenTracks?: SmartEditTrack[]
        baseUrl?: string
    }
) {
    validateSmartEditExport(timeline)
    const fps = options.fps || 30
    const time = (seconds: number) => smartEditFcpxmlTime(seconds, fps)
    const hidden = options.hiddenTracks || []
    const resources: string[] = [
        `<format id="r1" frameDuration="1/${fps}s" width="${options.width}" height="${options.height}" colorSpace="1-1-1 (Rec. 709)"/>`,
        '<effect id="titleEffect" name="Basic Title" uid=".../Titles.localized/Bumper:Opener.localized/Basic Title.localized/Basic Title.moti"/>'
    ]
    const ids = new Map<string, string>()
    const notes: string[] = [comment(translateGlobal('components.utils.studio.smart.edit.fcpxml.f579dcd0'))]
    for (const clip of smartEditMediaClips(timeline)) {
        const sourceUrl =
            /^\.?\.?\//.test(clip.sourceUrl) && options.baseUrl
                ? new URL(clip.sourceUrl, options.baseUrl).href
                : clip.sourceUrl
        if (!/^https?:\/\//i.test(sourceUrl))
            throw new Error(translateGlobal('components.utils.studio.smart.edit.fcpxml.39086aab'))
        const id = `asset${ids.size + 1}`
        ids.set(clip.id, id)
        const video = 'track' in clip
        resources.push(
            `<asset id="${id}" name="${xml(clip.sourceNodeId)}" start="0s" duration="${time(clip.sourceDurationSeconds)}"${video ? ' hasVideo="1" format="r1"' : ''} hasAudio="1" audioSources="1" audioChannels="2" audioRate="48000"><media-rep kind="original-media" src="${xml(sourceUrl)}"/></asset>`
        )
    }
    const media = (clip: SmartEditAudioClip, lane: number, enabled = true) => {
        const video = 'track' in clip ? (clip as SmartEditVideoClip) : null
        const rect = video?.overlayRect
        const adjust = rect
            ? `<adjust-transform position="${((((rect.x + rect.w / 2 - 0.5) * options.width) / options.height) * 100).toFixed(5)} ${((0.5 - rect.y - rect.h / 2) * 100).toFixed(5)}" scale="${rect.w} ${rect.h}"/>`
            : ''
        if (video?.transitionOut && video.transitionOut.type !== 'cut')
            notes.push(
                comment(
                    translateGlobal('components.utils.studio.smart.edit.fcpxml.c9e6f034', {
                        p0: clip.id ?? '',
                        p1: video.transitionOut.type ?? '',
                        p2: video.transitionOut.durationSeconds ?? ''
                    })
                )
            )
        const db = clip.volume > 0 ? `${(20 * Math.log10(clip.volume)).toFixed(3)}dB` : '-96dB'
        return `<asset-clip ref="${ids.get(clip.id)}" name="${xml(clip.id)}"${lane ? ` lane="${lane}"` : ''} offset="${time(clip.timelineStartSeconds)}" start="${time(clip.range.startSeconds)}" duration="${time(clip.range.endSeconds - clip.range.startSeconds)}" enabled="${enabled ? 1 : 0}"${video ? ' format="r1"' : ' audioRole="dialogue"'}>${adjust}<adjust-volume amount="${db}"/></asset-clip>`
    }
    const main = [...timeline.videoClips].sort((a, b) => a.timelineStartSeconds - b.timelineStartSeconds)
    const mainSpine: string[] = []
    let end = 0
    const gapName = xml(translateGlobal('components.utils.studio.smart.edit.fcpxml.da196973'))
    const timelineName = xml(translateGlobal('components.utils.studio.smart.edit.fcpxml.61bbce2a'))
    const overlap = main.some(
        (clip, index) => index > 0 && clip.timelineStartSeconds < clipEndSeconds(main[index - 1]) - 0.001
    )
    const connected: string[] = []
    if (overlap) {
        notes.push(comment(translateGlobal('components.utils.studio.smart.edit.fcpxml.3532dd7a')))
        timeline.videoClips.forEach((clip, index) => connected.push(media(clip, index + 1, !hidden.includes('video'))))
    } else {
        for (const clip of main) {
            if (clip.timelineStartSeconds > end)
                mainSpine.push(
                    `<gap name="${gapName}" offset="${time(end)}" start="0s" duration="${time(clip.timelineStartSeconds - end)}"/>`
                )
            mainSpine.push(media(clip, 0, !hidden.includes('video')))
            end = clipEndSeconds(clip)
        }
        if (mainSpine.length) connected.push(`<spine lane="1" offset="0s">${mainSpine.join('')}</spine>`)
    }
    const overlayLane = Math.max(2, main.length + 1)
    timeline.overlayClips.forEach((clip, index) =>
        connected.push(media(clip, overlayLane + index, !hidden.includes('overlay')))
    )
    timeline.audioClips.forEach((clip, index) => connected.push(media(clip, -index - 1, !hidden.includes('audio'))))
    const title = (item: SmartEditSubtitleCue | SmartEditTextItem, index: number, subtitle: boolean) => {
        const styleId = `textStyle${index}`
        const isText = 'fontSize' in item
        const color =
            isText && /^#[0-9a-f]{6}$/i.test(item.color)
                ? [1, 3, 5].map((i) => parseInt(item.color.slice(i, i + 2), 16) / 255).join(' ') + ' 1'
                : '1 1 1 1'
        if (isText)
            notes.push(
                comment(
                    translateGlobal('components.utils.studio.smart.edit.fcpxml.0423c21a', {
                        p0: item.id ?? '',
                        p1: JSON.stringify(item.rect) ?? '',
                        p2:
                            (item.animation !== 'none'
                                ? translateGlobal('components.utils.studio.smart.edit.fcpxml.a9332859', {
                                      p0: item.animation ?? ''
                                  })
                                : '') ?? ''
                    })
                )
            )
        const position = isText
            ? `${((((item.rect.x + item.rect.w / 2 - 0.5) * options.width) / options.height) * 100).toFixed(5)} ${((0.5 - item.rect.y - item.rect.h / 2) * 100).toFixed(5)}`
            : '0 -36'
        return `<title ref="titleEffect" lane="${overlayLane + timeline.overlayClips.length + index}" name="${xml(item.id)}" offset="${time(item.timelineStartSeconds)}" start="0s" duration="${time(item.durationSeconds)}" enabled="${hidden.includes(subtitle ? 'subtitle' : 'text') ? 0 : 1}"><text><text-style ref="${styleId}">${xml(item.text)}</text-style></text><text-style-def id="${styleId}"><text-style font="Arial" fontSize="${isText ? item.fontSize : 40}" fontColor="${color}" alignment="center"/></text-style-def><adjust-transform position="${position}"/></title>`
    }
    timeline.subtitles.forEach((cue, index) => connected.push(title(cue, index + 1, true)))
    timeline.texts.forEach((item, index) => connected.push(title(item, timeline.subtitles.length + index + 1, false)))
    const duration = time(timelineDurationSeconds(timeline))
    return `<?xml version="1.0" encoding="UTF-8"?>\n<!DOCTYPE fcpxml>\n<fcpxml version="1.9"><resources>${resources.join('')}</resources><library><event name="Right-Hand Studio"><project name="${xml(options.projectName)}"><sequence format="r1" duration="${duration}" tcStart="0s" tcFormat="NDF" audioLayout="stereo" audioRate="48k"><spine><gap name="${timelineName}" offset="0s" start="0s" duration="${duration}">${connected.join('')}</gap></spine></sequence></project></event></library>${notes.join('\n')}</fcpxml>`
}
