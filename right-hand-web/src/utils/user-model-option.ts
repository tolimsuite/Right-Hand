import {translate as translateGlobal} from '@/locales'
import type {UserModelListItem} from '@/types/business-api'
import type {ModelOption} from '@/types/model-agent-options'
import {resolveModelSupportsAudio} from '@/utils/model-capability'

export type UserModelOptionSource = Pick<
    UserModelListItem,
    | 'id'
    | 'modelCode'
    | 'modelName'
    | 'modelLogo'
    | 'providerName'
    | 'providerLogo'
    | 'capability'
    | 'isFree'
    | 'billing'
    | 'legacyModelCodes'
    | 'legacyModelIds'
    | 'capabilityCode'
>

export interface MapUserModelOptionConfig {
    iconBg?: string
    includePrices?: boolean
}

const DEFAULT_ICON_BG = '#10B981'

export function mapUserModelListItemToModelOption(
    item: UserModelOptionSource,
    config: MapUserModelOptionConfig = {}
): ModelOption {
    const code = String(item.modelCode || '').trim()
    const sid = Number(item.id)
    const logo = resolveUserModelProviderLogo(item)
    return {
        id: code || String(item.id),
        serverModelId: Number.isFinite(sid) && sid > 0 ? sid : undefined,
        legacyModelCodes: item.legacyModelCodes,
        legacyModelIds: item.legacyModelIds,
        capabilityCode: item.capabilityCode ?? undefined,
        name: item.modelName || code || translateGlobal('components.supporting.utils.user.model.option.8e2fa3fb'),
        icon: logo || undefined,
        iconBg: config.iconBg ?? DEFAULT_ICON_BG,
        desc: '',
        prices: config.includePrices ? [] : [],
        supportsAudio: resolveModelSupportsAudio(item as UserModelListItem),
        isFree: item.isFree === true,
        billing: item.billing ?? null
    }
}

export function mapUserModelListItemToPickerOption(item: UserModelListItem) {
    const modelCode = String(item.modelCode || '').trim()
    const logo = resolveUserModelProviderLogo(item)
    return {
        modelCode,
        name: String(
            item.modelName || modelCode || translateGlobal('components.supporting.utils.user.model.option.8e2fa3fb')
        ),
        desc: undefined,
        logo: logo || undefined,
        isFree: item.isFree === true,
        billing: item.billing ?? null
    }
}

export function resolveUserModelProviderLogo(item?: UserModelOptionSource | null): string {
    return String(item?.modelLogo || item?.providerLogo || '').trim()
}
