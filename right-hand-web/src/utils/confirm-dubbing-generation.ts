'use client'

import { translate as translateGlobal } from '@/locales'
import { Modal } from 'antd'

const DUBBING_GENERATION_CONFIRM_CONTENT = '请确认当前分镜视频是否已有配音！'

export function confirmDubbingGeneration(
  onConfirm: () => void | Promise<void>,
  options?: { useRecording?: boolean }
): void {
  Modal.confirm({
    title: options?.useRecording ? translateGlobal('components.supporting.utils.confirm.dubbing.generation.d6d1f2e3') : translateGlobal('components.supporting.utils.confirm.dubbing.generation.8710815d'),
    content: options?.useRecording
      ? translateGlobal('components.supporting.utils.confirm.dubbing.generation.9f8c3faa')
      : DUBBING_GENERATION_CONFIRM_CONTENT,
    okText: translateGlobal('components.supporting.utils.confirm.dubbing.generation.276b46df'),
    cancelText: translateGlobal('components.supporting.utils.confirm.dubbing.generation.000894d0'),
    onOk: onConfirm
  })
}
