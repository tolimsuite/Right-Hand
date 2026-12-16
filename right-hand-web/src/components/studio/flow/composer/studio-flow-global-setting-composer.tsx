'use client'

import {useTranslation} from '@/locales'
import {useMemo} from 'react'
import {Tag} from 'antd'
import {SettingOutlined} from '@ant-design/icons'
import type {CanvasNode as StudioCanvasNode} from '@/types'
import {useCreationStore} from '@/stores/canvas/creation'
import {useCreateFlowGlobalSettingModal} from '@/hooks/use-create-flow-global-setting-modal'
import {StudioComposerFrame} from '@/components/studio/composer/studio-composer-frame'
import {StudioComposerChip} from '@/components/studio/composer/studio-composer-chip'
import {requestFlowAdvancedModal as requestStudioFlowAdvancedModal} from '@/utils/studio/flow-advanced-modal'
import {StudioFlowComposerHeader} from './studio-flow-composer-shared'

export function StudioFlowGlobalSettingComposer({node}: {node: StudioCanvasNode}) {
    const translate = useTranslation()
    const globalSetting = useCreationStore((state) => state.formData.globalSetting)
    const workTitle = useCreationStore((state) => state.workTitle)
    const {handleGlobalSettingConfirm} = useCreateFlowGlobalSettingModal()
    const parameters = useMemo(
        () =>
            [
                globalSetting.aspectRatio
                    ? translate('components.studio.flow.composer.studio.flow.global.setting.composer.93a7c5e6', {
                          p0: globalSetting.aspectRatio ?? ''
                      })
                    : '',
                globalSetting.creationMode
                    ? translate('components.studio.flow.composer.studio.flow.global.setting.composer.d89215a1', {
                          p0: globalSetting.creationMode ?? ''
                      })
                    : '',
                globalSetting.modelStrategy
                    ? translate('components.studio.flow.composer.studio.flow.global.setting.composer.6a8921b8', {
                          p0: globalSetting.modelStrategy ?? ''
                      })
                    : '',
                globalSetting.scriptType
                    ? translate('components.studio.flow.composer.studio.flow.global.setting.composer.03fae25e', {
                          p0: globalSetting.scriptType ?? ''
                      })
                    : ''
            ].filter(Boolean),
        [globalSetting, translate]
    )

    return (
        <div className="studio-flow-composer nodrag nowheel">
            <StudioFlowComposerHeader
                node={node}
                subtitle={translate('components.studio.flow.composer.studio.flow.global.setting.composer.11977045', {
                    p0:
                        (workTitle ||
                            translate(
                                'components.studio.flow.composer.studio.flow.global.setting.composer.9a5f9082'
                            )) ??
                        ''
                })}
            />
            <div className="studio-flow-composer__parameters">
                {parameters.map((item) => (
                    <Tag key={item}>{item}</Tag>
                ))}
            </div>
            <StudioComposerFrame
                node={node}
                readOnly
                showSend={false}
                placeholder={translate('components.studio.flow.composer.studio.flow.global.setting.composer.6f91fc22')}
                bottomLeft={
                    <>
                        <StudioComposerChip
                            icon={<SettingOutlined />}
                            label={translate(
                                'components.studio.flow.composer.studio.flow.global.setting.composer.7d3f99fd'
                            )}
                            arrow={false}
                            onClick={() => requestStudioFlowAdvancedModal({kind: 'project-gen-config'})}
                        />
                        <StudioComposerChip
                            icon={<SettingOutlined />}
                            label={translate(
                                'components.studio.flow.composer.studio.flow.global.setting.composer.1dcc6ea6'
                            )}
                            arrow={false}
                            onClick={() => requestStudioFlowAdvancedModal({kind: 'global-setting'})}
                        />
                    </>
                }
            />
            <button
                type="button"
                className="studio-flow-composer__primary-action"
                onClick={() => void handleGlobalSettingConfirm({navigateAfterSave: false})}
            >
                {translate('components.studio.flow.composer.studio.flow.global.setting.composer.25f68838')}
            </button>
        </div>
    )
}
