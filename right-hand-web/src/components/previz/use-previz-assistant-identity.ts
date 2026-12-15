"use client";

import {useTranslation} from '@/locales'
import {mainAssistantTransport} from '@/utils/business/assistant';

export function usePrevizAssistantIdentity() {
    const translate = useTranslation()
    const identity = mainAssistantTransport.identityKey();
    return {
        identity,
        connected: false,
        retry: () => {
        },
        actorId: "",
        error: translate('components.previz.use.previz.assistant.identity.e8ed8b96')
    };
}
