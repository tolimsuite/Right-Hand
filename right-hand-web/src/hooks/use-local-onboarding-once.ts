import {useCallback, useEffect, useRef} from 'react'

export type LocalOnboardingStatus = 'completed' | 'skipped'

export function useLocalOnboardingOnce(key: string, enabled: boolean, open: () => void) {
    const storageKey = `right_hand:onboarding:${key}:v1`
    const opened = useRef(false)

    useEffect(() => {
        if (!enabled || opened.current) return
        try {
            if (window.localStorage.getItem(storageKey)) return
        } catch {
            return
        }
        opened.current = true
        const frame = window.requestAnimationFrame(() => {
            try {
                window.localStorage.setItem(storageKey, 'opened')
            } catch {}
            open()
        })
        return () => window.cancelAnimationFrame(frame)
    }, [enabled, open, storageKey])

    return useCallback(
        (status: LocalOnboardingStatus) => {
            try {
                window.localStorage.setItem(storageKey, status)
            } catch {}
        },
        [storageKey]
    )
}
