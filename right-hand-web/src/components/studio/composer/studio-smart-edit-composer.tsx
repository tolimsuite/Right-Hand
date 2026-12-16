'use client'

import {useTranslation} from '@/locales'
import {message} from 'antd'
import {useState} from 'react'
import {SelectOutlined} from '@ant-design/icons'
import {StudioChromeIcon} from '../theme/studio-chrome-icon'
import type {CanvasNode as StudioCanvasNode} from '@/types'
import {useUiStore as useStudioUiStore} from '@/stores/canvas/ui'
import {openSmartEditEditor, useSmartEdit as useStudioSmartEdit} from '@/stores/canvas/smart-edit'
import {useCanvasProjectRuntime} from '../free/canvas-project-runtime-context'
import {StudioComposerFrame} from './studio-composer-frame'
import {StudioModelPicker} from './studio-model-picker'
import {useSmartEditGeneration} from '@/hooks/studio/use-smart-edit-generation'
import {startSmartEditJob} from '@/utils/studio/smart-edit-job'
import {StudioComposerChip} from './studio-composer-chip'
import {CanvasDropdownPopover as StudioCanvasDropdownPopover} from '@/components/canvas/chrome/canvas-dropdown-menu'

export function StudioSmartEditComposer({node}: {node: StudioCanvasNode}) {
    const translate = useTranslation()
    const runtime = useCanvasProjectRuntime()
    const generateNode = useSmartEditGeneration()
    const scopeKey = useStudioUiStore((state) => state.scopeKey)
    const [ratioOpen, setRatioOpen] = useState(false)
    const exporting = useStudioSmartEdit((state) => state.exportProgress[`${scopeKey}:${node.id}`] !== undefined)
    const disabled =
        exporting ||
        node.data.status === 'generating' ||
        Boolean(runtime && (!runtime.canEdit || !runtime.canMutate || runtime.nodeEditLockOwner(node.id)))
    const options = node.data.generationOptions || {}
    const patchOptions = (patch: typeof options) =>
        useStudioUiStore.getState().updateNodeData(node.id, {generationOptions: {...options, ...patch}})
    return (
        <StudioComposerFrame
            node={node}
            showCredits={false}
            allowEmptySubmit
            readOnly={disabled}
            placeholder={translate('components.studio.composer.studio.smart.edit.composer.7d74ce5f')}
            submitDisabledReason={
                node.data.status === 'generating'
                    ? translate('components.studio.composer.studio.smart.edit.composer.0978fdbd')
                    : exporting
                      ? translate('components.studio.composer.studio.smart.edit.composer.2b548cb9')
                      : disabled
                        ? translate('components.studio.composer.studio.smart.edit.composer.66017b87')
                        : null
            }
            onSubmit={async (prompt) => {
                const result = await startSmartEditJob(node.id, prompt, {
                    generateNode,
                    canEdit: !disabled
                })
                if (!result.ok) message.warning(result.message)
                else openSmartEditEditor(node.id)
            }}
            bottomLeft={
                <>
                    <StudioComposerChip
                        icon={<StudioChromeIcon name="reference" fallback={<SelectOutlined />} />}
                        label={translate('components.studio.composer.studio.smart.edit.composer.5a18e3b7')}
                        arrow={false}
                        disabled={disabled}
                        onClick={() => useStudioUiStore.getState().beginReferencePick(node.id)}
                    />
                    <StudioCanvasDropdownPopover
                        open={ratioOpen}
                        onOpenChange={setRatioOpen}
                        nodePlacement
                        ariaLabel={translate('components.studio.composer.studio.smart.edit.composer.d9fa7853')}
                        activeKey={options.aspectRatio || '16:9'}
                        items={['16:9', '9:16', '1:1', '4:3'].map((ratio) => ({key: ratio, label: ratio}))}
                        onSelect={(value) => patchOptions({aspectRatio: value})}
                        trigger={
                            <StudioComposerChip
                                label={options.aspectRatio || '16:9'}
                                disabled={disabled}
                                active={ratioOpen}
                            />
                        }
                    />
                    <label className="composer-chip smart-edit-composer-chip">
                        {translate('components.studio.composer.studio.smart.edit.composer.de18925a')}
                        <input
                            type="number"
                            aria-label={translate('components.studio.composer.studio.smart.edit.composer.c85165e8')}
                            min={1}
                            max={60}
                            value={options.duration || 5}
                            disabled={disabled}
                            style={{width: 40}}
                            onChange={(event) =>
                                patchOptions({duration: Math.max(1, Math.min(60, Number(event.target.value)))})
                            }
                        />{' '}
                        {translate('components.studio.composer.studio.smart.edit.composer.5de8eb9e')}
                    </label>
                    {node.data.smartEdit?.playbook !== 'mix' ? (
                        <StudioModelPicker
                            value={node.data.model}
                            mediaKind="video"
                            onChange={(model, item) => {
                                if (!disabled)
                                    useStudioUiStore
                                        .getState()
                                        .updateNodeData(node.id, {model, modelName: item.modelName})
                            }}
                        />
                    ) : null}
                </>
            }
        />
    )
}
