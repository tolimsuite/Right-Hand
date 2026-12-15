export interface AgentOption {
    id: string
    name: string
    desc?: string
    thumbnail?: string
    bizCategoryCode?: string
    defaultModelCode?: string
}

export interface ModelOption {
    id: string
    name: string
    icon?: string
    iconBg?: string
    tag?: string
    tagType?: 'best' | 'cost-effective' | 'default'
    desc?: string
    prices?: Array<{ resolution: string; cost: number }>
    serverModelId?: number
    legacyModelCodes?: string[]
    legacyModelIds?: number[]
    capabilityCode?: string
    supportsAudio?: boolean
    isFree?: boolean
    billing?: ModelBillingDetailVO | null
}

import type {ModelBillingDetailVO} from '@/types/business-api'
