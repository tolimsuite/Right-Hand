import { triggerBrowserBlobDownload,userEpisodeExportDownload } from '@/utils/business-api'
import { downloadMediaFile } from '@/utils/media-file-download'
function normalizeMediaUrl(url: unknown): string {
  const raw = String(url || '').trim()
  if (!raw || /^(blob:|data:)/i.test(raw) || /\/blob:/i.test(raw)) return ''
  return raw
}

function guessExportFilename(url: string): string {
  try {
    const path = new URL(url, typeof window !== 'undefined' ? window.location.href : undefined)
      .pathname
    const base = path.split('/').pop() || ''
    if (/\.(mp4|mov|webm|mkv|m4v)(\?|$)/i.test(base)) {
      return decodeURIComponent(base.split('?')[0] || base)
    }
  } catch {
  }
  return `完整视频_${Date.now()}.mp4`
}

export async function openExportedVideo(videoUrl: string): Promise<void> {
  const url = normalizeMediaUrl(videoUrl)
  if (!url) throw new Error('暂无可保存的视频地址')
  if (typeof window === 'undefined') throw new Error('仅支持在浏览器中下载')

  const filename = guessExportFilename(url)
  await downloadMediaFile(url, filename)
}

export async function downloadExportedFinalVideo(payload: {
  episodeEditorId?: number | null
  projectId?: number | null
  episodeId?: number | null
}): Promise<void> {
  if (typeof window === 'undefined') throw new Error('仅支持在浏览器中下载')
  const { blob, filename } = await userEpisodeExportDownload({
    episodeEditorId: payload.episodeEditorId,
    projectId: payload.projectId ?? undefined,
    episodeId: payload.episodeId ?? undefined
  })
  triggerBrowserBlobDownload(blob, filename)
}
