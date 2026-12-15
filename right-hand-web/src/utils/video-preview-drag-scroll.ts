export function dragPointerDeltaSec(input: {
    clientX: number
    startX: number
    scrollLeft: number
    originScrollLeft: number
    pxPerSec?: number
}): number {
    const pxPerSec = input.pxPerSec ?? 90
    const dx =
        input.clientX - input.startX + (input.scrollLeft - input.originScrollLeft)
    return dx / pxPerSec
}
