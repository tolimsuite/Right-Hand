import {translate as translateGlobal} from '@/locales'
import type {AuthUploadPublicConfig, AuthUploadTypeLimit} from '@/types/business-api'

export type UploadLimitCheckResult = {ok: true} | {ok: false; message: string}

function fileExt(fileName: string): string {
    const name = String(fileName || '').trim()
    const i = name.lastIndexOf('.')
    if (i < 0 || i === name.length - 1) return ''
    return name.slice(i + 1).toLowerCase()
}

function parseGlobalExts(raw: unknown): string[] {
    const s = String(raw || '').trim()
    if (!s) return []
    return s
        .split(/[,，\s]+/)
        .map((x) => x.replace(/^\./, '').trim().toLowerCase())
        .filter(Boolean)
}

function mbToBytes(mb: number): number {
    return Math.max(0, mb) * 1024 * 1024
}

function findUploadTypeLimit(limits: AuthUploadTypeLimit[], extension: string) {
    return limits.find(
        (limit) =>
            Array.isArray(limit.extensions) &&
            limit.extensions.some(
                (value) =>
                    String(value || '')
                        .replace(/^\./, '')
                        .toLowerCase() === extension
            )
    )
}

export function getUploadMaxSizeMb(
    config: AuthUploadPublicConfig | null | undefined,
    extension: string
): number | null {
    if (!config) return null
    const limits = Array.isArray(config.typeLimits) ? config.typeLimits : []
    const typeLimit = findUploadTypeLimit(limits, extension.replace(/^\./, '').toLowerCase())
    const maxMb = Number(limits.length ? typeLimit?.maxSizeMb : config.globalMaxSizeMb)
    return Number.isFinite(maxMb) && maxMb > 0 ? maxMb : null
}

export function checkFileAgainstUploadLimits(
    file: File,
    config?: AuthUploadPublicConfig | null
): UploadLimitCheckResult {
    if (!file || !config) return {ok: true}

    const ext = fileExt(file.name)
    const typeLimits = Array.isArray(config.typeLimits) ? config.typeLimits : []

    if (typeLimits.length) {
        const hit = findUploadTypeLimit(typeLimits, ext)
        if (!hit) {
            return {ok: false, message: translateGlobal('components.supporting.utils.upload.limit.check.f18d28b2')}
        }
        const maxMb = Number(hit.maxSizeMb)
        if (Number.isFinite(maxMb) && maxMb > 0 && file.size > mbToBytes(maxMb)) {
            return {
                ok: false,
                message: translateGlobal('components.supporting.utils.upload.limit.check.8bd146f1', {
                    p0: (hit.name || translateGlobal('components.supporting.utils.upload.limit.check.9293d5dd')) ?? '',
                    p1: maxMb ?? ''
                })
            }
        }
        return {ok: true}
    }

    const globalExts = parseGlobalExts(config.globalAllowedExtensions)
    if (globalExts.length && ext && !globalExts.includes(ext)) {
        return {ok: false, message: translateGlobal('components.supporting.utils.upload.limit.check.f18d28b2')}
    }
    const globalMb = Number(config.globalMaxSizeMb)
    if (Number.isFinite(globalMb) && globalMb > 0 && file.size > mbToBytes(globalMb)) {
        return {
            ok: false,
            message: translateGlobal('components.supporting.utils.upload.limit.check.2a2a51ea', {p0: globalMb ?? ''})
        }
    }
    return {ok: true}
}

export function assertFilesAgainstUploadLimits(
    files: File[],
    config?: AuthUploadPublicConfig | null
): UploadLimitCheckResult {
    for (const file of files) {
        const r = checkFileAgainstUploadLimits(file, config)
        if (!r.ok) return r
    }
    return {ok: true}
}
