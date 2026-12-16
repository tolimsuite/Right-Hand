'use client'

import {useTranslation} from '@/locales'
import {type CSSProperties, useCallback, useEffect, useRef, useState} from 'react'
import {useCreationStore} from '@/stores/canvas/creation'

export function useCreateFlowTitleMeasure(pageReady: boolean) {
    const translate = useTranslation()
    const workTitle = useCreationStore((s) => s.workTitle)
    const titleMeasureRef = useRef<HTMLElement | null>(null)
    const [titleInputWidthPx, setTitleInputWidthPx] = useState(160)

    const trimmedTitle = workTitle?.trim()
    const titleMeasureText =
        trimmedTitle && trimmedTitle.length > 0
            ? trimmedTitle
            : translate('components.supporting.hooks.use.create.flow.title.measure.4335111b')
    const titleInputWrapStyle: CSSProperties = {width: `${titleInputWidthPx}px`}

    const syncTitleInputWidth = useCallback(() => {
        setTimeout(() => {
            const el = titleMeasureRef.current
            if (!el) return
            const w = el.offsetWidth
            const pad = 40
            setTitleInputWidthPx(Math.min(Math.max(w + pad, 96), 560))
        }, 0)
    }, [])

    useEffect(() => {
        syncTitleInputWidth()
    }, [workTitle, pageReady, syncTitleInputWidth])

    return {
        titleMeasureRef,
        titleMeasureText,
        titleInputWrapStyle,
        syncTitleInputWidth
    }
}
