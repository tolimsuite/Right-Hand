'use client'

import { Modal } from 'antd'

const DUBBING_GENERATION_CONFIRM_CONTENT = '请确认当前分镜视频是否已有配音！'

export function confirmDubbingGeneration(
  onConfirm: () => void | Promise<void>,
  options?: { useRecording?: boolean }
): void {
  Modal.confirm({
    title: options?.useRecording ? '开始对口型' : '生成配音确认',
    content: options?.useRecording
      ? '使用已上传的录音为当前分镜对口型。'
      : DUBBING_GENERATION_CONFIRM_CONTENT,
    okText: '确定',
    cancelText: '取消',
    onOk: onConfirm
  })
}
