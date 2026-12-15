import type {MessageParams} from '@/locales'
import {buildMultiAnglePromptParts} from '@/utils/multi-angle-camera-prompt'

export type MultiAnglePresetId =
    | 'custom'
    | 'fisheye'
    | 'dutch'
    | 'frontHigh'
    | 'frontLow'
    | 'panoramic'
    | 'back'

export interface StudioMultiAngleValues {
    preset: MultiAnglePresetId
    horizontal: number
    vertical: number
    focal: number
    promptHint: boolean
}

export const DEFAULT_MULTI_ANGLE: StudioMultiAngleValues = {
    preset: 'custom',
    horizontal: 0,
    vertical: 0,
    focal: 5,
    promptHint: false
}

export const MULTI_ANGLE_PRESET_TABS: Array<{ id: MultiAnglePresetId; labelKey: string }> = [
    {id: 'custom', labelKey: 'components.studio.composer.multi.angle.multi.angle.scene.math.4547aaf5'},
    {id: 'fisheye', labelKey: 'components.studio.composer.multi.angle.multi.angle.scene.math.222cea23'},
    {id: 'dutch', labelKey: 'components.studio.composer.multi.angle.multi.angle.scene.math.b97c8704'},
    {id: 'frontHigh', labelKey: 'components.studio.composer.multi.angle.multi.angle.scene.math.b8cb8349'},
    {id: 'frontLow', labelKey: 'components.studio.composer.multi.angle.multi.angle.scene.math.07024a24'},
    {id: 'panoramic', labelKey: 'components.studio.composer.multi.angle.multi.angle.scene.math.5cf16ddd'},
    {id: 'back', labelKey: 'components.studio.composer.multi.angle.multi.angle.scene.math.a40d24a7'}
]

export const MULTI_ANGLE_PRESETS: Record<
    Exclude<MultiAnglePresetId, 'custom'>,
    Pick<StudioMultiAngleValues, 'horizontal' | 'vertical' | 'focal'> & {
    promptExtra?: string;
    promptExtraKey?: string
}
> = {
    fisheye: {
        horizontal: 0,
        vertical: 30,
        focal: 9,
        promptExtraKey: 'components.studio.composer.multi.angle.multi.angle.scene.math.bf3c7665'
    },
    dutch: {
        horizontal: 45,
        vertical: -30,
        focal: 5,
        promptExtra: 'dutch angle, tilted frame'
    },
    frontHigh: {
        horizontal: 0,
        vertical: 60,
        focal: 5,
        promptExtra: ''
    },
    frontLow: {
        horizontal: 0,
        vertical: -30,
        focal: 5,
        promptExtra: ''
    },
    panoramic: {
        horizontal: 45,
        vertical: 30,
        focal: 1,
        promptExtra: ''
    },
    back: {
        horizontal: 180,
        vertical: 0,
        focal: 5,
        promptExtra: ''
    }
}

export const ORBIT_RADIUS = 1.92
export const FRAME_BOX_SIZE = 1.08
export const FRAME_BOX_ROUNDNESS = 0.14

export const CUBE_PRESENTATION_TILT_X = -22
export const CUBE_PRESENTATION_TILT_Y = -32

export function normalizeHorizontal(deg: number): number {
    let v = deg % 360
    if (v < 0) v += 360
    return v
}

export function clampVertical(deg: number): number {
    return Math.max(-75, Math.min(75, deg))
}

export function clampFocal(value: number): number {
    return Math.max(0, Math.min(10, value))
}

export function cubeRotationFromAngles(horizontalDeg: number, verticalDeg: number) {
    return {
        rotateX: CUBE_PRESENTATION_TILT_X - clampVertical(verticalDeg),
        rotateY: CUBE_PRESENTATION_TILT_Y + normalizeHorizontal(horizontalDeg)
    }
}

type Translate = (key: string, params?: MessageParams) => string

export function focalToLabel(focal: number, translate: Translate): string {
    const f = clampFocal(focal)
    if (f >= 8.5) return translate('components.studio.composer.multi.angle.multi.angle.scene.math.8f048c95')
    if (f >= 6.5) return translate('components.studio.composer.multi.angle.multi.angle.scene.math.5ba2f854')
    if (f >= 4) return translate('components.studio.composer.multi.angle.multi.angle.scene.math.0a4bddec')
    if (f >= 2) return translate('components.studio.composer.multi.angle.multi.angle.scene.math.087a1f2a')
    return translate('components.studio.composer.multi.angle.multi.angle.scene.math.a57551d0')
}

export function cameraPositionFromAngles(
    horizontalDeg: number,
    verticalDeg: number,
    radius = ORBIT_RADIUS
) {
    const theta = (normalizeHorizontal(horizontalDeg) * Math.PI) / 180
    const phi = (clampVertical(verticalDeg) * Math.PI) / 180
    return {
        x: radius * Math.cos(phi) * Math.sin(theta),
        y: radius * Math.sin(phi),
        z: radius * Math.cos(phi) * Math.cos(theta)
    }
}

export function anglesFromCameraPosition(x: number, y: number, z: number) {
    const r = Math.sqrt(x * x + y * y + z * z) || ORBIT_RADIUS
    const vertical = clampVertical((Math.asin(Math.max(-1, Math.min(1, y / r))) * 180) / Math.PI)
    let horizontal = (Math.atan2(x, z) * 180) / Math.PI
    if (horizontal < 0) horizontal += 360
    return {horizontal: normalizeHorizontal(horizontal), vertical}
}

export function applyMultiAnglePreset(preset: MultiAnglePresetId): StudioMultiAngleValues {
    if (preset === 'custom') return {...DEFAULT_MULTI_ANGLE}
    const p = MULTI_ANGLE_PRESETS[preset]
    return {
        preset,
        horizontal: p.horizontal,
        vertical: p.vertical,
        focal: p.focal,
        promptHint: Boolean(p.promptExtra || p.promptExtraKey)
    }
}

function resolvePromptExtra(
    preset: Exclude<MultiAnglePresetId, 'custom'>,
    translate: Translate
): string {
    const extra = MULTI_ANGLE_PRESETS[preset]
    return extra.promptExtraKey ? translate(extra.promptExtraKey) : extra.promptExtra ?? ''
}

export function buildStudioMultiAnglePrompt(values: StudioMultiAngleValues, translate: Translate): string {
    const parts = buildMultiAnglePromptParts(values.horizontal, values.vertical, values.focal)
    if (!values.promptHint || values.preset === 'custom') return parts.concat
    const extra = resolvePromptExtra(values.preset, translate)
    if (!extra) return parts.concat
    return `${parts.concat}, ${extra}`
}

export function presetPromptHint(preset: MultiAnglePresetId, translate: Translate): string {
    if (preset === 'custom') return ''
    return resolvePromptExtra(preset, translate)
}
