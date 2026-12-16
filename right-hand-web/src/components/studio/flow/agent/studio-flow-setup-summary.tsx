'use client'

import {useTranslation} from '@/locales'
import {Button} from 'antd'
import {EditOutlined, EyeOutlined, SettingOutlined, SkinOutlined} from '@ant-design/icons'
import type {GlobalSettingData} from '@/types/creation'
import {useUiStore as useStudioUiStore} from '@/stores/canvas/ui'
import {hasImmediateProjectConfigAssetLock} from '@/utils/project-config-asset-guard'
import {useStudioFlowRuntime} from '../studio-flow-runtime-provider'

const CREATION_MODE_LABEL_KEYS: Record<string, string> = {
    i2v: 'components.studio.flow.agent.studio.flow.setup.summary.50a2e36d',
    multi: 'components.studio.flow.agent.studio.flow.setup.summary.2d7cfdac',
    pro: 'components.studio.flow.agent.studio.flow.setup.summary.46dcd69d',
    auto_grid: 'components.studio.flow.agent.studio.flow.setup.summary.0d8fc911'
}

export function StudioFlowSetupSummary({draft}: {draft: GlobalSettingData}) {
    const translate = useTranslation()
    const runtime = useStudioFlowRuntime()
    const nodes = useStudioUiStore((state) => state.nodes)
    const creationModeLabelKey = CREATION_MODE_LABEL_KEYS[draft.creationMode || '']
    const contentLocked = hasImmediateProjectConfigAssetLock({
        styleLocked: draft.styleLocked === true,
        nodes
    })
    return (
        <article className="studio-flow-setup-summary">
            <header>
                <SettingOutlined />
                <strong>{translate('components.studio.flow.agent.studio.flow.setup.summary.2a17fedd')}</strong>
                <Button
                    type="text"
                    size="small"
                    icon={contentLocked ? <EyeOutlined /> : <EditOutlined />}
                    onClick={() => runtime?.openEditor('global-setting')}
                >
                    {contentLocked
                        ? translate('components.studio.flow.agent.studio.flow.setup.summary.4a16a42b')
                        : translate('components.studio.flow.agent.studio.flow.setup.summary.bf08d45b')}
                </Button>
            </header>
            <div className="studio-flow-setup-summary__chips">
                <span className="studio-flow-setup-summary__chip">
                    {draft.selectedStyle?.thumbnail ? (
                        <i
                            className="studio-flow-setup-style__preview"
                            style={{
                                backgroundImage: `url("${String(draft.selectedStyle.thumbnail).replace(/"/g, '%22')}")`
                            }}
                        />
                    ) : (
                        <SkinOutlined />
                    )}
                    {draft.selectedStyle?.name ||
                        translate('components.studio.flow.agent.studio.flow.setup.summary.780ee980')}
                </span>
                <span className="studio-flow-setup-summary__chip">
                    {creationModeLabelKey ? translate(creationModeLabelKey) : draft.creationMode}
                </span>
                <span className="studio-flow-setup-summary__chip">{draft.aspectRatio}</span>
                <span className="studio-flow-setup-summary__chip">
                    {draft.scriptType === 'monologue'
                        ? translate('components.studio.flow.agent.studio.flow.setup.summary.2889c1e7')
                        : translate('components.studio.flow.agent.studio.flow.setup.summary.fddd527d')}
                </span>
            </div>
            <p>{translate('components.studio.flow.agent.studio.flow.setup.summary.d602fddf')}</p>
        </article>
    )
}
