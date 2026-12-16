import {type ComponentType, lazy, type ReactNode, Suspense} from 'react'

type DynamicOptions = {
    loading?: ComponentType | ReactNode
    ssr?: boolean
}

export default function dynamic<P extends object = Record<string, unknown>>(
    loader: () => Promise<ComponentType<P> | {default: ComponentType<P>}>,
    options?: DynamicOptions
) {
    const LazyComponent = lazy(async () => {
        const loaded = await loader()
        return {default: 'default' in loaded ? loaded.default : loaded}
    })
    const loading = options?.loading
    const LoadingFallback = typeof loading === 'function' ? loading : null
    const fallback = LoadingFallback ? <LoadingFallback /> : (loading as ReactNode)

    return function DynamicComponent(props: P) {
        return (
            <Suspense fallback={fallback}>
                <LazyComponent {...props} />
            </Suspense>
        )
    }
}
