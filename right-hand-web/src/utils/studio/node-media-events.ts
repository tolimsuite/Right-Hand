export type VideoCaptureFrame = '首帧' | '当前帧' | '尾帧'

export const CAPTURE_VIDEO_FRAME_EVENT = 'canvas:capture-video-frame'

export function dispatchCaptureVideoFrame(nodeId: string, frame: VideoCaptureFrame) {
  window.dispatchEvent(new CustomEvent(CAPTURE_VIDEO_FRAME_EVENT, {
    detail: { nodeId, frame }
  }))
}

export function parseCaptureVideoFrameEvent(event: Event): {
  nodeId?: string
  frame?: VideoCaptureFrame
} {
  return (event as CustomEvent<{ nodeId?: string; frame?: VideoCaptureFrame }>).detail ?? {}
}
