export function mapYawDegreesToPromptTags(yawDegrees: number): string {
    let y = ((Number(yawDegrees) % 360) + 360) % 360
    if (y > 180) y = 360 - y
    const a = y
    if (a <= 15) return 'front view, straight-on'
    if (a <= 45) return 'slight angle, off-center view'
    if (a <= 75) return 'three-quarter view, angled view'
    if (a <= 105) return 'side view, profile view'
    if (a <= 135) return 'rear three-quarter view, back and side view'
    if (a <= 160) return 'mostly back view'
    return 'back view, from behind'
}

export function mapPitchDegreesToPromptTags(pitchDegrees: number): string {
    const p = Number(pitchDegrees)
    if (p >= 70) return "bird's-eye view, top-down view, zenith view"
    if (p >= 35) return 'high angle shot, extreme from above'
    if (p >= 15) return 'slight high angle, from above'
    if (p > -15 && p < 15) return 'eye-level shot, straight-on, neutral angle'
    if (p >= -35) return 'slight low angle, from below'
    if (p >= -70) return 'low angle shot, extreme from below'
    return "worm's-eye view, nadir view, directly below"
}

export function mapFocalUi0to10ToPromptTags(focalUi0to10: number): string {
    const t = Math.max(0, Math.min(10, Number(focalUi0to10)))
    const f = ((10 - t) / 10) * 80
    if (f <= 15) return 'extreme close-up, macro shot, detail shot'
    if (f <= 35) return 'close-up shot, close range'
    if (f <= 60) return 'medium shot, mid-range view'
    return 'wide shot, full view, complete view'
}

export type MultiAnglePromptParts = {
    yawTags: string
    pitchTags: string
    focalTags: string
    concat: string
}

export type MultiAngleGeneratePayload = {
    mode?: 'single' | 'nineGridFixed'
    horizontalRotation: number
    verticalAngle: number
    focalLength: number
    imageUrl: string
    angles: Array<{angle: string; url: string}>
    multiAnglePromptConcat: string
    multiAnglePromptParts: MultiAnglePromptParts
    nineGridAngles?: string[]
}

export function buildMultiAnglePromptParts(
    yawDegrees: number,
    pitchDegrees: number,
    focalUi0to10: number
): MultiAnglePromptParts {
    const yawTags = mapYawDegreesToPromptTags(yawDegrees)
    const pitchTags = mapPitchDegreesToPromptTags(pitchDegrees)
    const focalTags = mapFocalUi0to10ToPromptTags(focalUi0to10)
    const yaw = ((yawDegrees % 360) + 360) % 360
    const direction =
        yaw > 180
            ? 'camera on the left side of the subject'
            : yaw > 0 && yaw < 180
              ? 'camera on the right side of the subject'
              : ''
    const concat = [
        yawTags,
        direction,
        `camera azimuth ${yaw} degrees, elevation ${pitchDegrees} degrees`,
        pitchTags,
        focalTags
    ]
        .filter(Boolean)
        .join(', ')
    return {yawTags, pitchTags, focalTags, concat}
}
