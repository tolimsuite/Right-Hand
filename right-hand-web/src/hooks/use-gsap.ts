const pluginMap = {
    ScrollTrigger: () => import('gsap/ScrollTrigger'),
    Flip: () => import('gsap/Flip'),
    ScrollToPlugin: () => import('gsap/ScrollToPlugin'),
    TextPlugin: () => import('gsap/TextPlugin')
} as const

type PluginName = keyof typeof pluginMap

type GsapCore = typeof import('gsap').gsap

let gsapLoader: Promise<GsapCore> | null = null

export function loadGsap(): Promise<GsapCore> {
    if (!gsapLoader) {
        gsapLoader = import('gsap').then((mod) => mod.gsap)
    }
    return gsapLoader
}

export function useGSAP() {
    async function lazyLoadPlugin(name: PluginName) {
        const gsap = await loadGsap()
        const mod = (await pluginMap[name]()) as Record<string, unknown>
        const plugin = mod[name]
        if (plugin) {
            gsap.registerPlugin(plugin as object)
        }
        return plugin
    }

    return {
        loadGsap,
        lazyLoadPlugin
    }
}
