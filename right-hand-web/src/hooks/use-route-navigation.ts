'use client'

import {useCallback, useTransition} from 'react'
import {useRouter} from 'next/navigation'

export function useRouteNavigation() {
    const router = useRouter()
    const [isPending, startTransition] = useTransition()
    const navigate = useCallback(
        (href: string) => {
            startTransition(() => router.push(href))
        },
        [router]
    )
    return {navigate, isPending}
}
