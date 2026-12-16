import {translate as translateGlobal} from '@/locales'
import type {StoryboardImageReference} from '@/types/business-api'
import {
    userAssetRpsCreate,
    userAssetRpsFormCreate,
    userAssetRpsFormImageCreate,
    userAssetRpsFormImageList,
    userAssetRpsList
} from '@/utils/business/rps'
import {assistantSha256} from '@/utils/assistant/assistant-sha256'
import {setFormImageInUse} from '@/utils/form-image-auto-use'
import {formatAssetApiPlaceholder, normalizePromptAssetPlaceholderName} from '@/utils/storyboard-prompt-asset-ref'
import {resolveStoryboardImageAssetsFromPlain} from '@/utils/storyboard-prompt-generate-flow'
import {resolveCreatedFormImageId} from '@/utils/series-asset-design-flow'
import {LEGACY_STORYBOARD_REFERENCE_IMAGE_NAMES} from '@/utils/steps/legacy-zh'

export interface StoryboardReferencePick {
    url?: string
    thumbnail?: string
    title?: string
    name?: string
    kind?: string
}

export interface StoryboardReferenceImage {
    id: string
    title: string
    promptReferenceName: string
    url: string
    thumbnail: string
}

type ProjectScope = {projectId: number; episodeId: number}

const projectImports = new Map<string, Promise<unknown>>()

export function storyboardReferenceImageKey(url?: string) {
    return String(url || '')
        .trim()
        .split(/[?#]/, 1)[0]
}

function referenceImage(id: string, title: string, promptReferenceName: string, url: string): StoryboardReferenceImage {
    return {id, title, promptReferenceName, url, thumbnail: url}
}

async function importImages(scope: ProjectScope, picks: StoryboardReferencePick[], isCurrent: () => boolean) {
    const candidates = new Map<string, {name: string; url: string}>()
    for (const pick of picks) {
        if (pick.kind && pick.kind !== 'image') continue
        const url = String(pick.url || pick.thumbnail || '').trim()
        if (!url || (!/^https?:\/\//i.test(url) && !/^\/[^/]/.test(url))) continue
        const key = storyboardReferenceImageKey(url)
        if (!candidates.has(key)) {
            candidates.set(key, {
                name: normalizePromptAssetPlaceholderName(
                    pick.title || pick.name,
                    translateGlobal('components.steps.edit.storyboard.image.storyboard.reference.images.044b17cd')
                ),
                url
            })
        }
    }
    const sources = [...candidates.values()]
    if (!sources.length || !isCurrent()) return {images: [], failures: []}

    const lookup = sources.map(({name}, index) => formatAssetApiPlaceholder(index + 1, name)).join('\n')
    const {resolvedAssets} = await resolveStoryboardImageAssetsFromPlain(lookup, scope)
    const findResolved = (index: number) =>
        resolvedAssets.find(
            (item) =>
                item.imageIndex === index + 1 &&
                /^\d+$/.test(item.assetId) &&
                storyboardReferenceImageKey(item.url) === storyboardReferenceImageKey(sources[index].url)
        )

    const images: StoryboardReferenceImage[] = []
    const failures: string[] = []
    let registration: Awaited<ReturnType<typeof loadReferenceAsset>> | undefined
    for (const [index, source] of sources.entries()) {
        if (!isCurrent()) break
        try {
            const existing = findResolved(index)
            if (existing) {
                images.push(referenceImage(existing.assetId, source.name, existing.name, source.url))
                continue
            }

            registration ??= await loadReferenceAsset(scope, isCurrent)
            if (!isCurrent()) break
            const digest = assistantSha256(new TextEncoder().encode(storyboardReferenceImageKey(source.url))).slice(
                0,
                12
            )
            const name = translateGlobal(
                'components.steps.edit.storyboard.image.storyboard.reference.images.1b97befb',
                {
                    p0: source.name.slice(0, 84),
                    p1: digest
                }
            )
            const formId = await ensureReferenceForm(
                scope,
                registration,
                translateGlobal('components.steps.edit.storyboard.image.storyboard.reference.images.6710e8bd', {
                    p0: digest
                })
            )
            if (!isCurrent()) break
            const registeredImages = await userAssetRpsFormImageList({formId, isUse: null})
            if (!isCurrent()) break
            const row = registeredImages.find(
                (item) =>
                    storyboardReferenceImageKey(item.imageUrl ?? undefined) === storyboardReferenceImageKey(source.url)
            )
            let imageId = row ? Number(row.id) : null
            if (!imageId) {
                const created = await userAssetRpsFormImageCreate({
                    formId,
                    imageUrl: source.url,
                    name,
                    sourceType: 'upload'
                })
                imageId = resolveCreatedFormImageId(created)
            }
            if (!imageId)
                throw new Error(
                    translateGlobal('components.steps.edit.storyboard.image.storyboard.reference.images.65609c2d')
                )
            if (!isCurrent()) break
            if (!row?.isUse && !(await setFormImageInUse(imageId, {projectId: scope.projectId}))) {
                throw new Error(
                    translateGlobal('components.steps.edit.storyboard.image.storyboard.reference.images.2f20f8ad')
                )
            }
            images.push(referenceImage(String(imageId), source.name, row?.name || name, source.url))
        } catch (cause: unknown) {
            const error = cause as {msg?: string; message?: string}
            failures.push(
                translateGlobal('components.steps.edit.storyboard.image.storyboard.reference.images.failure', {
                    p0: source.name,
                    p1:
                        error?.msg ||
                        error?.message ||
                        translateGlobal('components.steps.edit.storyboard.image.storyboard.reference.images.7934d71b')
                })
            )
        }
    }
    return {images, failures}
}

async function loadReferenceAsset(scope: ProjectScope, isCurrent: () => boolean) {
    const query = {...scope, assetType: 'prop' as const}
    const findReferenceAsset = async () => {
        const {rows} = await userAssetRpsList(query)
        return rows.find((row) => LEGACY_STORYBOARD_REFERENCE_IMAGE_NAMES.includes(String(row.assetName ?? '')))
    }
    let asset = await findReferenceAsset()
    if (!isCurrent())
        throw new Error(translateGlobal('components.steps.edit.storyboard.image.storyboard.reference.images.b4ae703e'))
    if (!asset) {
        try {
            asset = await userAssetRpsCreate({
                ...query,
                name: translateGlobal('components.utils.steps.legacy.storyboard_reference_image_name')
            })
        } catch (error) {
            if (!isCurrent()) throw error
            asset = await findReferenceAsset().catch(() => undefined)
            if (!asset) throw error
        }
    }
    if (!isCurrent())
        throw new Error(translateGlobal('components.steps.edit.storyboard.image.storyboard.reference.images.b4ae703e'))
    return {assetId: asset.id, forms: new Map((asset.forms ?? []).map((form) => [form.name, form.id]))}
}

async function ensureReferenceForm(
    scope: ProjectScope,
    registration: Awaited<ReturnType<typeof loadReferenceAsset>>,
    name: string
) {
    const existing = registration.forms.get(name)
    if (existing) return existing
    const asset = await userAssetRpsFormCreate({
        ...scope,
        assetId: registration.assetId,
        name,
        imageUrl: '',
        sourceType: 'upload'
    })
    const formId = Number(asset.forms?.find((form) => form.name === name)?.id)
    if (!Number.isFinite(formId) || formId <= 0)
        throw new Error(translateGlobal('components.steps.edit.storyboard.image.storyboard.reference.images.6736b30e'))
    registration.forms.set(name, formId)
    return formId
}

export async function importStoryboardReferenceImages(
    scope: ProjectScope,
    picks: StoryboardReferencePick[],
    isCurrent: () => boolean
) {
    const key = String(scope.projectId)
    const prior = projectImports.get(key)
    const pending = Promise.resolve(prior)
        .catch(() => undefined)
        .then(() => importImages(scope, picks, isCurrent))
    projectImports.set(key, pending)
    try {
        return await pending
    } finally {
        if (projectImports.get(key) === pending) projectImports.delete(key)
    }
}

export async function registerStoryboardImageBindings(
    scope: ProjectScope,
    references: StoryboardImageReference[],
    isCurrent: () => boolean
): Promise<StoryboardImageReference[]> {
    const pending = references.filter((reference) => !reference.imageId && reference.sourceUrl)
    if (!pending.length) return references

    const {images, failures} = await importStoryboardReferenceImages(
        scope,
        pending.map((reference) => ({url: reference.sourceUrl, title: reference.name})),
        isCurrent
    )
    if (!isCurrent()) return references
    if (failures.length) throw new Error(failures.join(translateGlobal('components.shared.9b091a81')))

    const byUrl = new Map(images.map((image) => [storyboardReferenceImageKey(image.url), image.id]))
    return references.map((reference) => {
        if (reference.imageId || !reference.sourceUrl) return reference
        const id = byUrl.get(storyboardReferenceImageKey(reference.sourceUrl))
        if (!id)
            throw new Error(
                translateGlobal('components.steps.edit.storyboard.image.storyboard.reference.images.a2ae3284', {
                    p0: reference.name
                })
            )
        return {index: reference.index, name: reference.name, imageId: id}
    })
}
