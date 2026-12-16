import {translate as translateGlobal} from '@/locales'
import {message} from 'antd'
import {loadPublicConfig} from '@/hooks/use-auth-public-config'
import {ossRemoteUploadImages, ossRemoteUploadSingle} from '@/utils/business-api'
import {assertFilesAgainstUploadLimits, checkFileAgainstUploadLimits} from '@/utils/upload-limit-check'

export const OSS_DIR = {
    images: 'images',
    video: 'video',
    audio: 'audio',
    files: 'files',
    avatar: 'avatar'
} as const

async function resolveUploadConfig() {
    const config = await loadPublicConfig()
    return config?.upload ?? null
}

async function guardUploadFiles(files: File[]): Promise<boolean> {
    const upload = await resolveUploadConfig()
    const check = assertFilesAgainstUploadLimits(files, upload)
    if (check.ok === false) {
        message.error(check.message)
        return false
    }
    return true
}

export async function uploadImageToOssWithToast(
    file: File,
    onProgress?: (percent: number) => void,
    options?: {showLoading?: boolean}
): Promise<string | null> {
    if (!(await guardUploadFiles([file]))) return null
    onProgress?.(0)
    const close =
        options?.showLoading === false
            ? undefined
            : message.loading(translateGlobal('components.supporting.utils.oss.upload.8efa411e'), 0)
    try {
        const r = await ossRemoteUploadSingle(file, OSS_DIR.images, onProgress)
        onProgress?.(100)
        return r.url
    } catch (e: unknown) {
        const err = e as {msg?: string; message?: string}
        message.error(err?.msg || err?.message || translateGlobal('components.supporting.utils.oss.upload.ef0a9a40'))
        return null
    } finally {
        close?.()
    }
}

export async function uploadImagesToOssWithToast(files: File[]): Promise<string[] | null> {
    if (!files.length) return []
    if (!(await guardUploadFiles(files))) return null
    const close = message.loading(
        translateGlobal('components.supporting.utils.oss.upload.527963d3', {p0: files.length ?? ''}),
        0
    )
    try {
        return await ossRemoteUploadImages(files, OSS_DIR.images)
    } catch (e: unknown) {
        const err = e as {msg?: string; message?: string}
        message.error(err?.msg || err?.message || translateGlobal('components.supporting.utils.oss.upload.ef0a9a40'))
        return null
    } finally {
        close()
    }
}

export async function uploadVideoToOssWithToast(
    file: File,
    onProgress?: (percent: number) => void
): Promise<string | null> {
    if (!(await guardUploadFiles([file]))) return null
    onProgress?.(0)
    const close = message.loading(translateGlobal('components.supporting.utils.oss.upload.fa9d2ab7'), 0)
    try {
        const r = await ossRemoteUploadSingle(file, OSS_DIR.video, onProgress)
        onProgress?.(100)
        return r.url
    } catch (e: unknown) {
        const err = e as {msg?: string; message?: string}
        message.error(err?.msg || err?.message || translateGlobal('components.supporting.utils.oss.upload.2da8f3f1'))
        return null
    } finally {
        close()
    }
}

export async function uploadAudioToOssWithToast(file: File): Promise<string | null> {
    if (!(await guardUploadFiles([file]))) return null
    const close = message.loading(translateGlobal('components.supporting.utils.oss.upload.778369d2'), 0)
    try {
        const r = await ossRemoteUploadSingle(file, OSS_DIR.audio)
        return r.url
    } catch (e: unknown) {
        const err = e as {msg?: string; message?: string}
        message.error(err?.msg || err?.message || translateGlobal('components.supporting.utils.oss.upload.8ff42015'))
        return null
    } finally {
        close()
    }
}

export async function uploadFileToOssWithToast(file: File, customDir: string = OSS_DIR.files): Promise<string | null> {
    const upload = await resolveUploadConfig()
    const check = checkFileAgainstUploadLimits(file, upload)
    if (check.ok === false) {
        message.error(check.message)
        return null
    }
    const close = message.loading(translateGlobal('components.supporting.utils.oss.upload.814ede6e'), 0)
    try {
        const r = await ossRemoteUploadSingle(file, customDir)
        return r.url
    } catch (e: unknown) {
        const err = e as {msg?: string; message?: string}
        message.error(err?.msg || err?.message || translateGlobal('components.supporting.utils.oss.upload.3d39386e'))
        return null
    } finally {
        close()
    }
}
