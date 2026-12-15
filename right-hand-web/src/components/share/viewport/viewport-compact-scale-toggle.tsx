'use client'

import {useTranslation} from '@/locales'
import {Switch} from 'antd'
import {useEffect, useRef, useState} from 'react'
import {
    applyViewportCompactScale,
    isCompactViewport,
    readViewportCompactScalePreference,
    VIEWPORT_COMPACT_MEDIA,
    VIEWPORT_COMPACT_SCALE_CHANGED_EVENT,
    writeViewportCompactScalePreference
} from '@/utils/viewport-compact-scale'

const rawConfig = process.env.NEXT_PUBLIC_VIEWPORT_COMPACT_SCALE
const configEnabled = rawConfig === '1' || rawConfig === 'true'

export function ViewportCompactScaleToggle() {
    const translate = useTranslation()
    const [userEnabled, setUserEnabled] = useState(true)
    const [inCompactRange, setInCompactRange] = useState(false)
    const userEnabledRef = useRef(true)

    const canToggle = configEnabled && inCompactRange

    function reapply() {
        applyViewportCompactScale(configEnabled && userEnabledRef.current)
    }

    function setEnabled(next: boolean) {
        userEnabledRef.current = next
        setUserEnabled(next)
        writeViewportCompactScalePreference(next)
        reapply()
    }

    useEffect(() => {
        const syncFromStorage = () => {
            const stored = readViewportCompactScalePreference()
            userEnabledRef.current = stored
            setUserEnabled(stored)
        }
        const onPreferenceChanged = () => {
            syncFromStorage()
            reapply()
        }
        const onMediaChange = () => {
            setInCompactRange(isCompactViewport())
            reapply()
        }

        syncFromStorage()
        setInCompactRange(isCompactViewport())
        reapply()

        window.addEventListener(VIEWPORT_COMPACT_SCALE_CHANGED_EVENT, onPreferenceChanged)

        const mq = window.matchMedia(VIEWPORT_COMPACT_MEDIA)
        if (typeof mq.addEventListener === 'function') {
            mq.addEventListener('change', onMediaChange)
        } else {
            ;(mq as unknown as { addListener: (fn: () => void) => void }).addListener(onMediaChange)
        }

        return () => {
            window.removeEventListener(VIEWPORT_COMPACT_SCALE_CHANGED_EVENT, onPreferenceChanged)
            if (typeof mq.removeEventListener === 'function') {
                mq.removeEventListener('change', onMediaChange)
            } else {
                ;(mq as unknown as { removeListener: (fn: () => void) => void }).removeListener(
                    onMediaChange
                )
            }
        }

    }, [])

    if (!canToggle) return null

    return (
        <div
            className="viewport-compact-scale-toggle fixed right-[16px] bottom-[16px] z-[900] flex items-center gap-[8px] px-[12px] py-[8px] rounded-[999px] border border-solid border-[var(--ant-color-border-secondary)] bg-[var(--ant-color-bg-elevated)] backdrop-blur-[8px]"
            style={{boxShadow: 'var(--ant-box-shadow)'}}
            role="group"
            aria-label={translate('components.share.viewport.viewport.compact.scale.toggle.ff36bca0')}
        >
      <span
          className="viewport-compact-scale-toggle__label text-[12px] text-[var(--ant-color-text)] whitespace-nowrap select-none">
        {translate('components.share.viewport.viewport.compact.scale.toggle.55a8db3e')}</span>
            <Switch
                checked={userEnabled}
                size="small"
                aria-label={translate('components.share.viewport.viewport.compact.scale.toggle.ff36bca0')}
                onChange={(checked) => setEnabled(checked)}
            />
        </div>
    )
}
