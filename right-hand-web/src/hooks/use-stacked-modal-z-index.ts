'use client'

import {useEffect, useState} from 'react'
import {resolveStackedModalZIndex} from '@/utils/stacked-modal-z-index'

const DEFAULT_MODAL_Z_INDEX = 1000

export function useStackedModalZIndex(open: boolean, zIndex?: number): number {
    const [resolvedZIndex, setResolvedZIndex] = useState(zIndex ?? DEFAULT_MODAL_Z_INDEX)

    useEffect(() => {
        if (!open || zIndex != null) return
        setResolvedZIndex(resolveStackedModalZIndex())
    }, [open, zIndex])

    return zIndex ?? resolvedZIndex
}
