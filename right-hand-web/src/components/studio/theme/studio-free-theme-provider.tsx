'use client'

import './studio-surface-motion-styles'
import './studio-free-control-tokens-styles'
import './studio-matte-palette-styles'

import {ConfigProvider} from 'antd'
import {ThemeProvider} from '@/styles/antd-style'
import {getV10Theme, setV10Theme, subscribeV10Theme} from '@/utils/v10-theme-preference'
import {canvasThemeFromSite, siteThemeFromCanvas} from '@/utils/studio/site-theme'
import {
    createContext,
    type ReactNode,
    useCallback,
    useContext,
    useEffect,
    useLayoutEffect,
    useMemo,
    useRef,
    useState
} from 'react'
import './studio-free-themes-styles'
import './studio-surface-materials-styles'
import {
    clearStudioFreeThemePreference,
    millisecondsUntilNextStudioThemeBoundary,
    readStudioFreeThemePreference,
    resolveStudioFreeThemeAt,
    type StudioFreeTheme,
    writeStudioFreeThemePreference
} from '@/utils/studio/free-theme'
import {studioThemeConfig} from './studio-theme-config'

type StudioFreeThemeContextValue = {
    theme: StudioFreeTheme
    isAutomatic: boolean
    siteSynced: boolean
    selectTheme: (theme: StudioFreeTheme) => void
    toggleTheme: () => void
}

const defaultStudioFreeThemeContext: StudioFreeThemeContextValue = {
    theme: 'soft-mist',
    isAutomatic: true,
    siteSynced: false,
    selectTheme: () => undefined,
    toggleTheme: () => undefined
}

const StudioFreeThemeContext = createContext<StudioFreeThemeContextValue>(defaultStudioFreeThemeContext)

const useBrowserLayoutEffect = typeof window === 'undefined' ? useEffect : useLayoutEffect

function browserThemeStorage(): Storage | null {
    try {
        return window.localStorage
    } catch {
        return null
    }
}

function useReducedMotion() {
    const [reduced, setReduced] = useState(false)

    useBrowserLayoutEffect(() => {
        const media = window.matchMedia('(prefers-reduced-motion: reduce)')
        const sync = () => setReduced(media.matches)
        sync()
        media.addEventListener('change', sync)
        return () => media.removeEventListener('change', sync)
    }, [])

    return reduced
}

function useStudioFreeThemeController(enabled: boolean, syncWithSiteTheme = false): StudioFreeThemeContextValue {
    const [theme, setTheme] = useState<StudioFreeTheme>('soft-mist')
    const [preference, setPreference] = useState<StudioFreeTheme | null>(null)
    const preferenceRef = useRef<StudioFreeTheme | null>(null)

    const syncAutomaticTheme = useCallback(() => {
        if (preferenceRef.current) return
        setTheme(resolveStudioFreeThemeAt(new Date()))
    }, [])

    useBrowserLayoutEffect(() => {
        if (!enabled) return
        if (syncWithSiteTheme) {
            const sync = () => setTheme(canvasThemeFromSite(getV10Theme()))
            sync()
            return subscribeV10Theme(sync)
        }
        const stored = readStudioFreeThemePreference(browserThemeStorage())
        preferenceRef.current = stored
        setPreference(stored)
        setTheme(stored ?? resolveStudioFreeThemeAt(new Date()))
    }, [enabled, syncWithSiteTheme])

    useEffect(() => {
        if (!enabled || syncWithSiteTheme || preference) return

        let boundaryTimer: number | null = null
        const scheduleBoundary = () => {
            if (boundaryTimer != null) window.clearTimeout(boundaryTimer)
            syncAutomaticTheme()
            boundaryTimer = window.setTimeout(scheduleBoundary, millisecondsUntilNextStudioThemeBoundary(new Date()) + 50)
        }
        const handleVisible = () => {
            if (document.visibilityState === 'visible') scheduleBoundary()
        }

        scheduleBoundary()
        window.addEventListener('focus', scheduleBoundary)
        document.addEventListener('visibilitychange', handleVisible)
        return () => {
            if (boundaryTimer != null) window.clearTimeout(boundaryTimer)
            window.removeEventListener('focus', scheduleBoundary)
            document.removeEventListener('visibilitychange', handleVisible)
        }
    }, [enabled, syncWithSiteTheme, preference, syncAutomaticTheme])

    const selectTheme = useCallback((nextTheme: StudioFreeTheme) => {
        if (syncWithSiteTheme) {
            setV10Theme(siteThemeFromCanvas(nextTheme))
            return
        }
        preferenceRef.current = nextTheme
        setPreference(nextTheme)
        setTheme(nextTheme)
        writeStudioFreeThemePreference(browserThemeStorage(), nextTheme)
    }, [syncWithSiteTheme])

    const toggleTheme = useCallback(() => {
        if (syncWithSiteTheme) {
            setV10Theme(getV10Theme() === 'paper' ? 'graphite' : 'paper')
            return
        }
        if (preference == null) {
            selectTheme('opal')
            return
        }
        if (preference === 'soft-mist') {
            preferenceRef.current = null
            setPreference(null)
            setTheme(resolveStudioFreeThemeAt(new Date()))
            clearStudioFreeThemePreference(browserThemeStorage())
            return
        }
        selectTheme('soft-mist')
    }, [syncWithSiteTheme, preference, selectTheme])

    return useMemo<StudioFreeThemeContextValue>(() => ({
        theme,
        isAutomatic: !syncWithSiteTheme && preference == null,
        siteSynced: syncWithSiteTheme,
        selectTheme,
        toggleTheme
    }), [syncWithSiteTheme, preference, selectTheme, theme, toggleTheme])
}

export function StudioFreeThemeProvider({
                                            enabled,
                                            syncWithSiteTheme = false,
                                            children
                                        }: {
    enabled: boolean
    syncWithSiteTheme?: boolean
    children: ReactNode
}) {
    const value = useStudioFreeThemeController(enabled, syncWithSiteTheme)
    const {theme} = value
    const reducedMotion = useReducedMotion()
    const componentTheme = useMemo(
        () => studioThemeConfig(theme, !reducedMotion),
        [reducedMotion, theme]
    )

    useBrowserLayoutEffect(() => {
        const root = document.documentElement
        if (!enabled) {
            root.removeAttribute('data-canvas-free-theme')
            root.style.removeProperty('color-scheme')
            return
        }

        root.dataset.canvasFreeTheme = theme
        root.style.colorScheme = theme === 'opal' ? 'light' : 'dark'
        return () => {
            root.removeAttribute('data-canvas-free-theme')
            root.style.removeProperty('color-scheme')
        }
    }, [enabled, theme])

    return (
        <StudioFreeThemeContext.Provider value={value}>
            {enabled ? (
                <ThemeProvider appearance={theme === 'opal' ? 'light' : 'dark'} theme={componentTheme}>
                    {children}
                </ThemeProvider>
            ) : children}
        </StudioFreeThemeContext.Provider>
    )
}

export function StudioFreeThemeScope({
                                         enabled = true,
                                         className,
                                         themeOverride,
                                         children
                                     }: {
    enabled?: boolean
    className?: string
    themeOverride?: StudioFreeTheme
    children: ReactNode
}) {
    const value = useStudioFreeThemeController(enabled && !themeOverride)
    const theme = themeOverride ?? value.theme
    const scopedValue = useMemo(() => themeOverride
        ? {...defaultStudioFreeThemeContext, theme: themeOverride, isAutomatic: false}
        : value, [themeOverride, value])
    const scopeRef = useRef<HTMLDivElement>(null)
    const getPopupContainer = useCallback(() => scopeRef.current ?? document.body, [])
    const reducedMotion = useReducedMotion()
    const componentTheme = useMemo(
        () => studioThemeConfig(theme, !reducedMotion),
        [reducedMotion, theme]
    )
    const scopeClassName = enabled
        ? ['studio-free-theme-scope', `studio-free-theme-scope--${theme}`, className].filter(Boolean).join(' ')
        : className

    return (
        <StudioFreeThemeContext.Provider value={scopedValue}>
            <ThemeProvider
                appearance={theme === 'opal' ? 'light' : 'dark'}
                theme={enabled ? componentTheme : undefined}
            >
                <ConfigProvider getPopupContainer={enabled ? getPopupContainer : undefined}>
                    <div
                        ref={scopeRef}
                        className={scopeClassName}
                        data-canvas-free-theme-scope={enabled ? theme : undefined}
                        style={enabled ? {colorScheme: theme === 'opal' ? 'light' : 'dark'} : undefined}
                        suppressHydrationWarning
                    >
                        {children}
                    </div>
                </ConfigProvider>
            </ThemeProvider>
        </StudioFreeThemeContext.Provider>
    )
}

export function useStudioFreeTheme(): StudioFreeThemeContextValue {
    return useContext(StudioFreeThemeContext)
}
