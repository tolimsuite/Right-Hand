import {createRandomUuid} from '@/utils/client-id'
import {translate as translateGlobal} from '@/locales'
import type {DirectorSceneData} from '@/types'
import {parseDirectorProjectText} from '@/components/studio/director/director-project-io'
import {downloadPreviz, readPackage} from '@/utils/previz/export'
import {createProject} from '@/utils/previz/core'
import {
    isThreePrevizPackage,
    serializeThreePreviz,
    THREE_PREVIZ_MAX_BYTES,
    unpackThreePrevizAssets,
    validateThreePrevizModeling
} from './three-previz-document'

function readDirectorBase(scene: unknown) {
    return parseDirectorProjectText(
        JSON.stringify({
            kind: 'studio-director-project',
            schemaVersion: 3,
            version: 3,
            scene
        }),
        THREE_PREVIZ_MAX_BYTES
    )
}

export async function readThreePrevizProject(file: File, current: DirectorSceneData): Promise<DirectorSceneData> {
    if (!file.size || file.size > THREE_PREVIZ_MAX_BYTES)
        throw new Error(translateGlobal('components.utils.studio.three-previz-project-io.9d47d6e3'))
    const text = await file.text()
    let raw: unknown
    try {
        raw = JSON.parse(text)
    } catch {
        throw new Error(translateGlobal('components.utils.studio.three-previz-project-io.5ed73dc7'))
    }
    if (isThreePrevizPackage(raw)) {
        const {modeling, ...director} = raw.scene
        const scene = unpackThreePrevizAssets({...readDirectorBase(director), modeling}, raw.assetPool)
        validateThreePrevizModeling(scene)
        if (scene.modeling) {
            const source = scene.modeling.project
            const {
                remoteWorkspaceId: _project,
                remoteRole: _role,
                remoteDocumentVersion: _document,
                remoteSourceVersion: _source,
                editorVersion: _editor,
                ...project
            } = source
            const versions = project.versions.map((version) => {
                const layer = version.scene.directorLayer
                if (!layer) return version
                return {
                    ...version,
                    scene: {...version.scene, directorLayer: {...layer, scene: readDirectorBase(layer.scene)}}
                }
            })
            scene.modeling = {...scene.modeling, project: {...project, id: createRandomUuid(), versions}}
        }
        return scene
    }
    if (raw && typeof raw === 'object' && (raw as {format?: string}).format === 'STUDIO-3D-BOX') {
        const imported = await readPackage(file)
        const project = Object.assign(createProject(imported.title), imported)
        return {
            ...current,
            name: project.title,
            aspectRatio: project.scene.aspectRatio,
            environmentColor: project.scene.environment.background,
            environmentPreset: project.scene.environment.presetCode,
            modeling: {schemaVersion: 1, project}
        }
    }
    return {...parseDirectorProjectText(text), modeling: current.modeling}
}

export function downloadThreePrevizProject(scene: DirectorSceneData) {
    downloadPreviz(
        new Blob([serializeThreePreviz(scene)], {type: 'application/json'}),
        `${scene.name || translateGlobal('components.utils.studio.three-previz-project-io.2c6bdb8a')}.studio-previz.json`
    )
}
