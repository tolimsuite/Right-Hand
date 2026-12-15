import {translate as translateGlobal} from '@/locales'
import type {DirectorSceneData, DirectorViewMode} from "@/types"

export type DirectorInspectorPanelKind = 'scene' | 'character' | 'prop' | 'camera' | 'light'

export function isDirectorCameraSelection(scene: DirectorSceneData, selectedObjectId: string | null): boolean {
    if (!selectedObjectId) return false
    if (selectedObjectId === 'main-camera') return scene.mainCameraPresent !== false
    return scene.cameraBookmarks?.some((bookmark) => bookmark.id === selectedObjectId) ?? false
}

export function resolveDirectorInspectorPanelKind(
    scene: DirectorSceneData,
    selectedObjectId: string | null,
    viewMode: DirectorViewMode
): DirectorInspectorPanelKind {
    if (isDirectorCameraSelection(scene, selectedObjectId)) return 'camera'

    const selected = selectedObjectId
        ? scene.objects.find((object) => object.id === selectedObjectId)
        : undefined

    if (selected?.kind === 'actor') return 'character'
    if (selected?.kind === 'prop') return 'prop'
    if (scene.lights.some(light => light.id === selectedObjectId)) return 'light'
    if (viewMode === 'camera') return 'camera'

    return 'scene'
}

export function resolveDirectorInspectorTitle(kind: DirectorInspectorPanelKind): string {
    if (kind === 'scene') return translateGlobal('components.studio.director.director.inspector.state.9591bb9f')
    if (kind === 'character') return translateGlobal('components.studio.director.director.inspector.state.f07d3c17')
    if (kind === 'prop') return translateGlobal('components.studio.director.director.inspector.state.c15e86a0')
    if (kind === 'light') return translateGlobal('components.studio.director.director.inspector.state.5a5972d6')
    return translateGlobal('components.studio.director.director.inspector.state.aff2006a')
}
