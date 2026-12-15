export const VIDEO_CAPTURE_FRAME_FIRST = '\u9996\u5e27'
export const VIDEO_CAPTURE_FRAME_CURRENT = '\u5f53\u524d\u5e27'
export const VIDEO_CAPTURE_FRAME_LAST = '\u5c3e\u5e27'

export type VideoCaptureFrame =
    | typeof VIDEO_CAPTURE_FRAME_FIRST
    | typeof VIDEO_CAPTURE_FRAME_CURRENT
    | typeof VIDEO_CAPTURE_FRAME_LAST

export const CAPTURE_VIDEO_FRAME_EVENT = 'canvas:capture-video-frame'

export function dispatchCaptureVideoFrame(nodeId: string, frame: VideoCaptureFrame) {
    window.dispatchEvent(new CustomEvent(CAPTURE_VIDEO_FRAME_EVENT, {
        detail: {nodeId, frame}
    }))
}

export function parseCaptureVideoFrameEvent(event: Event): {
    nodeId?: string
    frame?: VideoCaptureFrame
} {
    return (event as CustomEvent<{ nodeId?: string; frame?: VideoCaptureFrame }>).detail ?? {}
}
