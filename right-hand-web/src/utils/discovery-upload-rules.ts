import {translate as translateGlobal} from '@/locales'
import type {AuthUploadPublicConfig} from '@/types/business-api'
import {matchesLocalizedPattern} from '@/utils/localized-text-match'

export type DiscoveryUploadKind = 'image' | 'video'

export interface VisibleUploadRule {
    accept: string
    text: string
    extensions: string[]
    available: boolean
    configured: boolean
}

const TYPE_NAME_PATTERN_KEYS: Record<DiscoveryUploadKind, string> = {
    image: 'components.utils.match.discovery_upload.image',
    video: 'components.utils.match.discovery_upload.video'
}

function normalizeExtensions(extensions: unknown): string[] {
    if (!Array.isArray(extensions)) return []
    return [
        ...new Set(
            extensions
                .map((extension) =>
                    String(extension || '')
                        .trim()
                        .replace(/^\./, '')
                        .toLowerCase()
                )
                .filter(Boolean)
        )
    ]
}

function normalizeGlobalExtensions(raw: unknown): string[] {
    return [
        ...new Set(
            String(raw || '')
                .split(/[,，\s]+/)
                .map((extension) => extension.trim().replace(/^\./, '').toLowerCase())
                .filter(Boolean)
        )
    ]
}

export function resolveVisibleUploadRule(
    config: AuthUploadPublicConfig | null | undefined,
    kind: DiscoveryUploadKind
): VisibleUploadRule {
    const typeLimits = Array.isArray(config?.typeLimits) ? config.typeLimits : []
    const typeLimit = typeLimits.find((item) =>
        matchesLocalizedPattern(String(item.name || '').trim(), TYPE_NAME_PATTERN_KEYS[kind], 'i')
    )
    if (!typeLimit) {
        if (typeLimits.length > 0) {
            return {
                accept: `${kind}/*`,
                extensions: [],
                available: false,
                configured: true,
                text:
                    kind === 'image'
                        ? translateGlobal('components.supporting.utils.discovery.upload.rules.f65fbbb4')
                        : translateGlobal('components.supporting.utils.discovery.upload.rules.a785e760')
            }
        }
        if (config) {
            const extensions = normalizeGlobalExtensions(config.globalAllowedExtensions)
            const globalMax = Number(config.globalMaxSizeMb)
            const maxSize = Number.isFinite(globalMax) && globalMax > 0 ? globalMax : null
            const accept = extensions.length ? extensions.map((extension) => `.${extension}`).join(',') : `${kind}/*`
            const typeText = extensions.length
                ? extensions
                      .map((extension) => extension.toUpperCase())
                      .join(translateGlobal('components.shared.bac0ba03'))
                : kind === 'image'
                  ? translateGlobal('components.supporting.utils.discovery.upload.rules.052cbae5')
                  : translateGlobal('components.supporting.utils.discovery.upload.rules.52c09f09')
            return {
                accept,
                extensions,
                available: true,
                configured: true,
                text: translateGlobal('components.supporting.utils.discovery.upload.rules.9a99b7f2', {
                    p0: typeText ?? '',
                    p1:
                        (maxSize
                            ? translateGlobal('components.supporting.utils.discovery.upload.rules.6e2e9528', {
                                  p0: maxSize ?? ''
                              })
                            : translateGlobal('components.supporting.utils.discovery.upload.rules.5c12c2d5')) ?? ''
                })
            }
        }
        return {
            accept: `${kind}/*`,
            extensions: [],
            available: true,
            configured: false,
            text:
                kind === 'image'
                    ? translateGlobal('components.supporting.utils.discovery.upload.rules.63e28ab5')
                    : translateGlobal('components.supporting.utils.discovery.upload.rules.6bc61868')
        }
    }

    const extensions = normalizeExtensions(typeLimit.extensions)
    const configuredMax = Number(typeLimit?.maxSizeMb)
    const maxSize = Number.isFinite(configuredMax) && configuredMax > 0 ? configuredMax : null
    if (!extensions.length) {
        return {
            accept: `${kind}/*`,
            extensions: [],
            available: false,
            configured: true,
            text:
                kind === 'image'
                    ? translateGlobal('components.supporting.utils.discovery.upload.rules.cd908c20')
                    : translateGlobal('components.supporting.utils.discovery.upload.rules.72b910ed')
        }
    }
    const accept = extensions.length ? extensions.map((extension) => `.${extension}`).join(',') : `${kind}/*`
    const typeText = extensions.length
        ? extensions.map((extension) => extension.toUpperCase()).join(translateGlobal('components.shared.bac0ba03'))
        : kind === 'image'
          ? translateGlobal('components.supporting.utils.discovery.upload.rules.fa89cf74')
          : translateGlobal('components.supporting.utils.discovery.upload.rules.75725d50')

    return {
        accept,
        extensions,
        available: true,
        configured: true,
        text: translateGlobal('components.supporting.utils.discovery.upload.rules.9a99b7f2', {
            p0: typeText ?? '',
            p1:
                (maxSize
                    ? translateGlobal('components.supporting.utils.discovery.upload.rules.6e2e9528', {
                          p0: maxSize ?? ''
                      })
                    : translateGlobal('components.supporting.utils.discovery.upload.rules.5c12c2d5')) ?? ''
        })
    }
}

export function fileMatchesUploadKind(
    file: Pick<File, 'name' | 'type'>,
    kind: DiscoveryUploadKind,
    rule: VisibleUploadRule
): boolean {
    if (!rule.available) return false
    const mime = String(file.type || '')
        .trim()
        .toLowerCase()
    const hasSpecificMime = Boolean(mime && mime !== 'application/octet-stream')
    const extension =
        String(file.name || '')
            .split('.')
            .pop()
            ?.toLowerCase() || ''
    if (!rule.configured) {
        return hasSpecificMime ? mime.startsWith(`${kind}/`) : true
    }
    if (!rule.extensions.length) {
        return hasSpecificMime ? mime.startsWith(`${kind}/`) : true
    }
    const extensionAllowed = rule.extensions.includes(extension)
    if (!extensionAllowed) return false
    return hasSpecificMime ? mime.startsWith(`${kind}/`) : true
}
