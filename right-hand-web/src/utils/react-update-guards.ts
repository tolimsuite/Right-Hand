export interface PreviewExportBusyState {
    exporting: boolean
    segmentsDownloading: boolean
}

interface PreviewExportBusyLike {
    exporting?: boolean
    segmentsDownloading?: boolean
}

export function retainPreviewExportBusyState(
    current: PreviewExportBusyState,
    bridge: PreviewExportBusyLike | null
): PreviewExportBusyState {
    const exporting = Boolean(bridge?.exporting)
    const segmentsDownloading = Boolean(bridge?.segmentsDownloading)
    if (
        current.exporting === exporting &&
        current.segmentsDownloading === segmentsDownloading
    ) {
        return current
    }
    return {exporting, segmentsDownloading}
}

export function retainFloatingPosition(
    current: Record<string, string>,
    next: { left: string; top: string }
): Record<string, string> {
    return current.left === next.left && current.top === next.top ? current : next
}
