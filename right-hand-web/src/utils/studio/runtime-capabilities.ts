import {translate as translateGlobal} from '@/locales'

export function isStudioLocalDemoEnabled(): boolean {
    return process.env.NEXT_PUBLIC_STUDIO_DEMO_MODE === 'true'
}

export const STUDIO_LOCAL_DEMO_UNAVAILABLE_MESSAGE_KEY =
    'components.utils.studio.runtime.capabilities.8c0e9edf'

export function studioLocalDemoUnavailableMessage(): string {
    return translateGlobal(STUDIO_LOCAL_DEMO_UNAVAILABLE_MESSAGE_KEY)
}
