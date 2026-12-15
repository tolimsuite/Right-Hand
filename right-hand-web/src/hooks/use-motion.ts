import type {RefObject} from 'react'
import {useCallback, useEffect, useRef} from 'react'
import {loadGsap} from '@/hooks/use-gsap'

type MotionGsap = typeof import('gsap').gsap
type MotionCallback = (gsap: MotionGsap) => void

export function useMotion<T extends HTMLElement>(rootRef: RefObject<T | null>) {
    const ctxRef = useRef<{ revert: () => void } | null>(null)
    const runTokenRef = useRef(0)

    const kill = useCallback(() => {
        ctxRef.current?.revert()
        ctxRef.current = null
    }, [])

    const run = useCallback(
        async (callback: MotionCallback) => {
            if (!(typeof window !== 'undefined')) return
            const token = ++runTokenRef.current
            kill()
            const root = rootRef.current
            if (!root) return
            const gsap = await loadGsap()
            if (token !== runTokenRef.current || rootRef.current !== root) return
            ctxRef.current = gsap.context(() => {
                callback(gsap)
            }, root)
        },
        [kill, rootRef]
    )

    useEffect(() => {
        return () => {
            runTokenRef.current += 1
            kill()
        }
    }, [kill])

    return {
        run,
        kill
    }
}
