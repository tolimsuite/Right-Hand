import type {PrevizProject} from './previz'
import type {DirectorSceneData} from './'

export interface ThreePrevizModeling {
    schemaVersion: 1
    project: PrevizProject
    directorBindings?: ThreePrevizDirectorLayer['bindings']
}

export interface ThreePrevizProjectPackage {
    format: 'STUDIO-3D-PREVIZ'
    packageVersion: 1
    scene: DirectorSceneData
    assetPool?: string[]
}

export interface ThreePrevizDirectorLayer {
    scene: DirectorSceneData
    bindings: Record<string, { kind: 'object' | 'camera' | 'light'; id: string }>
}
