import {translate as translateGlobal} from '@/locales'
import {message} from 'antd'
import {userReferenceAudioDelete, userReferenceAudioUpload} from '@/utils/business-api'
import {type ReferenceAudioCapability, validateReferenceAudioAdd} from '@/utils/reference-audio-capability'
import {fromUploadedReferenceAudio, type ReferenceMediaItem} from '@/utils/reference-media-item'
import {resolveAudioRelativePath} from './asset-groups'

export interface UploadLocalReferenceAudiosOptions {
    files: File[]
    projectId: number
    episodeId?: number
    capability: ReferenceAudioCapability
    getPendingAudioItems: () => ReferenceMediaItem[]
    appendItem: (media: ReferenceMediaItem) => void
}

export async function uploadLocalReferenceAudios(opts: UploadLocalReferenceAudiosOptions) {
    const projectId = Number(opts.projectId)
    if (!Number.isFinite(projectId) || projectId <= 0) {
        message.error(translateGlobal('components.steps.select.asset.image.reference.audio.upload.408efc4e'))
        return
    }
    const {uploadAudioToOssWithToast} = await import('@/utils/oss-upload')
    let okCount = 0
    for (const file of opts.files) {
        const ext = String(file.name.split('.').pop() || '').toLowerCase()
        const preCheck = validateReferenceAudioAdd({
            capability: opts.capability,
            existing: opts.getPendingAudioItems(),
            next: {durationMs: undefined, audioFormat: ext}
        })
        if (!preCheck.ok) {
            message.warning(
                'message' in preCheck
                    ? preCheck.message
                    : translateGlobal('components.steps.select.asset.image.reference.audio.upload.328e287c')
            )
            break
        }
        const ossUrl = await uploadAudioToOssWithToast(file)
        if (!ossUrl) continue
        const audioUrl = resolveAudioRelativePath(ossUrl)
        const audioName =
            file.name.replace(/\.[^/.]+$/, '') ||
            translateGlobal('components.steps.select.asset.image.reference.audio.upload.07694e07', {
                p0: Date.now() ?? ''
            })
        try {
            const body: Parameters<typeof userReferenceAudioUpload>[0] = {
                projectId,
                audioName,
                audioUrl
            }
            const ep = Number(opts.episodeId)
            if (Number.isFinite(ep) && ep > 0) body.episodeId = ep
            const vo = await userReferenceAudioUpload(body)
            const media = fromUploadedReferenceAudio({
                id: Number(vo.id),
                audioName: vo.audioName || audioName,
                audioUrl: vo.audioUrl || ossUrl,
                durationMs: vo.durationMs,
                audioFormat: vo.audioFormat || ext
            })
            const postCheck = validateReferenceAudioAdd({
                capability: opts.capability,
                existing: opts.getPendingAudioItems(),
                next: {durationMs: media.durationMs, audioFormat: media.audioFormat}
            })
            if (!postCheck.ok) {
                try {
                    await userReferenceAudioDelete({id: Number(vo.id)})
                } catch {}
                message.warning(
                    'message' in postCheck
                        ? postCheck.message
                        : translateGlobal('components.steps.select.asset.image.reference.audio.upload.328e287c')
                )
                break
            }
            opts.appendItem(media)
            okCount += 1
        } catch (e: unknown) {
            const err = e as {msg?: string; message?: string}
            message.error(
                err?.msg ||
                    err?.message ||
                    translateGlobal('components.steps.select.asset.image.reference.audio.upload.7b144968')
            )
            break
        }
    }
    if (okCount > 0)
        message.success(
            translateGlobal('components.steps.select.asset.image.reference.audio.upload.80636221', {p0: okCount ?? ''})
        )
}
