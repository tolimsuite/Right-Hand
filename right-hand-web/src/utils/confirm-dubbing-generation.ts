'use client'

import {translate as translateGlobal} from '@/locales'
import {Modal} from 'antd'

export function confirmDubbingGeneration(
    onConfirm: () => void | Promise<void>,
    options?: {useRecording?: boolean}
): void {
    Modal.confirm({
        title: options?.useRecording
            ? translateGlobal('components.supporting.utils.confirm.dubbing.generation.d6d1f2e3')
            : translateGlobal('components.supporting.utils.confirm.dubbing.generation.8710815d'),
        content: options?.useRecording
            ? translateGlobal('components.supporting.utils.confirm.dubbing.generation.9f8c3faa')
            : translateGlobal('components.supporting.utils.confirm.dubbing.generation.existing_dubbing_content'),
        okText: translateGlobal('components.supporting.utils.confirm.dubbing.generation.276b46df'),
        cancelText: translateGlobal('components.supporting.utils.confirm.dubbing.generation.000894d0'),
        onOk: onConfirm
    })
}
