'use client'

import {loadPublicConfig} from '@/hooks/use-auth-public-config'
import {useRouter} from 'next/navigation'
import {resolveSafeHttpUrl} from '@/utils/safe-navigation'

export function useHomeSidebarExtraNav() {
    const router = useRouter()

    async function openTutorial() {
        const config = await loadPublicConfig()
        const raw = config?.basic?.tutorial_url
        const tutorialUrl = typeof raw === 'string' ? raw.trim() : ''
        const url = resolveSafeHttpUrl(tutorialUrl, window.location.href)
        if (url) {
            window.open(url, '_blank', 'noopener,noreferrer')
            return
        }
        router.push('/faq')
    }

    return {openTutorial}
}
