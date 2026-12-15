import {translate as translateGlobal} from '@/locales'
import type {CanvasSkillDraft} from '@/types/canvas-skill-api'

export const SKILL_CREATOR_CODE = 'skill_authoring_flow'
const packageFields = [
    'skillId',
    'baseVersionId',
    'skillMarkdown',
    'systemPrompt',
    'modelCode',
    'defaultModelCode',
    'selectableModelCodes',
    'modelConfigJson',
    'inputSchemaJson',
    'outputSchemaJson',
    'definitionJson',
    'maxOutputTokens',
    'contextWindowTokens',
    'safetyMarginTokens',
    'resources',
    'relations'
] as const

export function skillDraftPayload(
    draft: CanvasSkillDraft,
    includeRevision = true
): CanvasSkillDraft {
    const result = Object.fromEntries(
        packageFields.filter((key) => draft[key] !== undefined).map((key) => [key, draft[key]])
    )
    if (includeRevision && draft.draftId)
        Object.assign(result, {
            draftId: draft.draftId,
            draftDigest: draft.draftDigest
        })
    return result as unknown as CanvasSkillDraft
}

export function skillReferencePathValid(path: string): boolean {
    return (
        path.length <= 192 &&
        /^references\/[^\u0000-\u001f\u007f\\]+\.(md|txt)$/i.test(path) &&
        !path.split('/').some((part) => !part || part === '.' || part === '..')
    )
}

export function skillAuthoringPrompt(material = '') {
    return (
        (material
            ? translateGlobal('components.utils.studio.canvas.skill.authoring.695c2bb9')
            : translateGlobal('components.utils.studio.canvas.skill.authoring.a6e4548c')) +
        translateGlobal('components.utils.studio.canvas.skill.authoring.a85be416') +
        translateGlobal('components.utils.studio.canvas.skill.authoring.860b74bf') +
        (material ? translateGlobal('components.utils.studio.canvas.skill.authoring.86a693c6') + material : '')
    )
}

export async function readSkillAuthoringFiles(files: File[]) {
    if (!files.length || files.length > 67)
        throw new Error(translateGlobal('components.utils.studio.canvas.skill.authoring.6cd77ae7'))
    const withPaths = files.map((file) => ({
        file,
        path: file.webkitRelativePath ? file.webkitRelativePath.replace(/^[^/]+\//, '') : file.name
    }))
    const sourceFiles = withPaths.filter(item => item.path !== 'studio-skill.json')
    if (!sourceFiles.length || sourceFiles.length > 66)
        throw new Error(translateGlobal('components.utils.studio.canvas.skill.authoring.6cd77ae7'))
    const seen = new Set<string>()
    let total = 0
    for (const {file, path} of sourceFiles) {
        if (
            path !== 'SKILL.md' &&
            path !== 'system_prompt.md' &&
            !skillReferencePathValid(path) &&
            !(files.length === 1 && /^[^/\\]+\.md$/i.test(path))
        )
            throw new Error(translateGlobal('components.utils.studio.canvas.skill.authoring.7d02be7c', {p0: (path) ?? ''}))
        if (seen.has(path)) throw new Error(translateGlobal('components.utils.studio.canvas.skill.authoring.86071172', {p0: (path) ?? ''}))
        seen.add(path)
        total += file.size
        if (!file.size || file.size > 100 * 1024 || total > 512 * 1024)
            throw new Error(translateGlobal('components.utils.studio.canvas.skill.authoring.ce8ed6ad'))
    }
    if (files.length > 1 && !seen.has('SKILL.md')) throw new Error(translateGlobal('components.utils.studio.canvas.skill.authoring.bc3498cb'))
    const material = (
        await Promise.all(sourceFiles.map(async ({
                                                     file,
                                                     path
                                                 }) => translateGlobal('components.utils.studio.canvas.skill.authoring.55fb81f7', {
            p0: (path) ?? '',
            p1: (await file.text()) ?? ''
        })))
    ).join('\n\n')
    if (!material.trim() || material.length > 90000)
        throw new Error(translateGlobal('components.utils.studio.canvas.skill.authoring.c799d16c'))
    return material
}
