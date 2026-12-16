import {localeMessageValues} from '@/locales/locale-values'

export const VIDEO_CAPTURE_FRAME_FIRST: string = localeMessageValues(
    'components.canvas.node.node.media.toolbar.b562915a'
)[0]!
export const VIDEO_CAPTURE_FRAME_CURRENT: string = localeMessageValues(
    'components.canvas.node.node.media.toolbar.a1458186'
)[0]!
export const VIDEO_CAPTURE_FRAME_LAST: string = localeMessageValues(
    'components.canvas.node.node.media.toolbar.f38a87a5'
)[0]!

export type VideoCaptureFrame = string

export const CAPTURE_VIDEO_FRAME_EVENT = 'canvas:capture-video-frame'

export function dispatchCaptureVideoFrame(nodeId: string, frame: VideoCaptureFrame) {
    window.dispatchEvent(
        new CustomEvent(CAPTURE_VIDEO_FRAME_EVENT, {
            detail: {nodeId, frame}
        })
    )
}

export function parseCaptureVideoFrameEvent(event: Event): {
    nodeId?: string
    frame?: VideoCaptureFrame
} {
    return (event as CustomEvent<{nodeId?: string; frame?: VideoCaptureFrame}>).detail ?? {}
}
