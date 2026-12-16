import {setAuthPublicConfigData} from '@/hooks/use-auth-public-config'
import {authPublicConfig} from '@/utils/business-api'
import type {AuthPublicConfigData} from '@/types/business-api'

let pending: Promise<AuthPublicConfigData> | null = null

export function loadRechargePaymentConfiguration(): Promise<AuthPublicConfigData> {
    if (pending) return pending
    pending = authPublicConfig()
        .then((config) => {
            setAuthPublicConfigData(config)
            return config
        })
        .finally(() => {
            pending = null
        })
    return pending
}
