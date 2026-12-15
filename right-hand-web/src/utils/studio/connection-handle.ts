export const CONNECTION_RADIUS_PX = 28
export const CONNECTION_HANDLE_SIZE_PX = 22
export const CONNECTION_HANDLE_ZONE_PX = 48
export const CONNECTION_HANDLE_TRAVEL_PX = 12
export const CONNECTION_HANDLE_OUTSET_PX = 10

export type ConnectionSide = 'left' | 'right'

export interface ConnectionHandleHit {
    side: ConnectionSide
    x: number
    y: number
}

export function resolveConnectionHandle(input: {
    pointerX: number
    pointerY: number
    rect: { left: number; top: number; right: number; bottom: number; height: number }
}): ConnectionHandleHit | null {
    const {pointerX, pointerY, rect} = input
    const centerY = rect.top + rect.height / 2
    const zone = CONNECTION_HANDLE_ZONE_PX
    const halfZone = zone / 2

    const inLeftZone =
        pointerX >= rect.left - zone &&
        pointerX <= rect.left &&
        pointerY >= centerY - halfZone &&
        pointerY <= centerY + halfZone

    const inRightZone =
        pointerX >= rect.right &&
        pointerX <= rect.right + zone &&
        pointerY >= centerY - halfZone &&
        pointerY <= centerY + halfZone

    const side = inLeftZone ? 'left' : inRightZone ? 'right' : null
    if (!side) return null

    const centerX = side === 'left'
        ? rect.left - CONNECTION_HANDLE_OUTSET_PX
        : rect.right + CONNECTION_HANDLE_OUTSET_PX
    const clampTravel = (value: number) => Math.max(
        -CONNECTION_HANDLE_TRAVEL_PX,
        Math.min(CONNECTION_HANDLE_TRAVEL_PX, value)
    )

    return {
        side,
        x: clampTravel(pointerX - centerX),
        y: clampTravel(pointerY - centerY)
    }
}

export function connectionPreviewPath(
    start: { x: number; y: number },
    end: { x: number; y: number },
    side: 'source' | 'target' = 'source'
): string {
    const bend = Math.max(56, Math.abs(end.x - start.x) * 0.45)
    const direction = side === 'source' ? 1 : -1
    return `M ${start.x} ${start.y} C ${start.x + bend * direction} ${start.y}, ${end.x - bend * direction} ${end.y}, ${end.x} ${end.y}`
}
