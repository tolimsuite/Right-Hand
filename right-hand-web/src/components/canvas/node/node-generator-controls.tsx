'use client'

import {useTranslation} from '@/locales'
import {useEffect, useState} from 'react'
import {Input, Select} from 'antd'
import {useModels} from '@/hooks/studio/use-catalog'
import {useUiStore} from '@/stores/canvas/ui'
import {estimateCredits} from '@/utils/studio/credit-estimate'
import {StudioCreditSendButton} from '@/components/studio/composer/studio-credit-send-button'

const {TextArea} = Input

export function NodeGeneratorControls({nodeId, compact = false}: {nodeId: string; compact?: boolean}) {
    return <NodeGeneratorControlsInner key={nodeId} nodeId={nodeId} compact={compact} />
}

function NodeGeneratorControlsInner({nodeId, compact}: {nodeId: string; compact: boolean}) {
    const translate = useTranslation()
    const node = useUiStore((state) => state.nodes.find((item) => item.id === nodeId))
    const task = useUiStore((state) =>
        state.tasks.find((item) => item.nodeId === nodeId && (item.status === 'running' || item.status === 'queued'))
    )
    const updateNodeData = useUiStore((state) => state.updateNodeData)
    const [promptDraft, setPromptDraft] = useState(node?.data.prompt ?? '')
    const {data: models, loading: modelsLoading} = useModels(node?.data.mediaKind ?? 'image')

    useEffect(() => {
        const defaultModel = models[0]
        if (!node || node.data.model || !defaultModel) return
        updateNodeData(nodeId, {
            model: defaultModel.modelCode,
            modelName: defaultModel.modelName,
            modelCostCredits: defaultModel.costCredits,
            modelIsFree: defaultModel.isFree
        })
    }, [models, node, nodeId, updateNodeData])

    if (!node) return null
    const options = node.data.generationOptions ?? {}
    const isFree = Boolean(node.data.modelIsFree)
    const credits = isFree
        ? 0
        : estimateCredits({
              costCredits: node.data.modelCostCredits,
              mediaKind: node.data.mediaKind,
              count: options.count,
              durationSeconds: options.duration
          })
    const isVideo = node.data.mediaKind === 'video'
    const isAudio = node.data.mediaKind === 'audio'
    const isText = node.data.mediaKind === 'text'
    const commitPrompt = () => {
        if (promptDraft !== node.data.prompt) updateNodeData(nodeId, {prompt: promptDraft})
    }

    return (
        <div className={`generator nodrag nowheel${compact ? ' generator--compact' : ''}`}>
            <TextArea
                aria-label={translate('components.canvas.node.node.generator.controls.75a33954', {
                    p0: node.data.title ?? ''
                })}
                value={promptDraft}
                autoSize={{minRows: compact ? 2 : 3, maxRows: compact ? 4 : 6}}
                placeholder={translate('components.canvas.node.node.generator.controls.64ed91cd')}
                onPointerDown={(event) => event.stopPropagation()}
                onChange={(event) => setPromptDraft(event.target.value)}
                onBlur={commitPrompt}
            />
            <div className="generator__options">
                <Select
                    aria-label={translate('components.canvas.node.node.generator.controls.24665b03')}
                    size="small"
                    value={node.data.model}
                    loading={modelsLoading}
                    options={models.map((model) => ({value: model.modelCode, label: model.modelName}))}
                    onChange={(modelCode) => {
                        const model = models.find((item) => item.modelCode === modelCode)
                        updateNodeData(nodeId, {
                            model: modelCode,
                            modelName: model?.modelName,
                            modelCostCredits: model?.costCredits,
                            modelIsFree: model?.isFree
                        })
                    }}
                />
                {!isText && !isAudio ? (
                    <Select
                        aria-label={translate('components.canvas.node.node.generator.controls.565038f3')}
                        size="small"
                        value={options.aspectRatio ?? '16:9'}
                        options={['16:9', '9:16', '1:1', '4:3'].map((value) => ({value, label: value}))}
                        onChange={(aspectRatio) =>
                            updateNodeData(nodeId, {
                                generationOptions: {...options, aspectRatio}
                            })
                        }
                    />
                ) : null}
                {isVideo ? (
                    <Select
                        aria-label={translate('components.canvas.node.node.generator.controls.5e7894f6')}
                        size="small"
                        value={options.duration ?? 5}
                        options={[3, 5, 8].map((value) => ({
                            value,
                            label: translate('components.canvas.node.node.generator.controls.276bfdc0', {
                                p0: value ?? ''
                            })
                        }))}
                        onChange={(duration) =>
                            updateNodeData(nodeId, {
                                generationOptions: {...options, duration}
                            })
                        }
                    />
                ) : null}
                {isAudio ? (
                    <Select
                        aria-label={translate('components.canvas.node.node.generator.controls.ef082895')}
                        size="small"
                        value={options.voice ?? translate('components.canvas.node.node.generator.controls.5939ab35')}
                        options={[
                            translate('components.canvas.node.node.generator.controls.5939ab35'),
                            translate('components.canvas.node.node.generator.controls.cabd12cb'),
                            translate('components.canvas.node.node.generator.controls.5dd996af')
                        ].map((value) => ({
                            value,
                            label: value
                        }))}
                        onChange={(voice) =>
                            updateNodeData(nodeId, {
                                generationOptions: {...options, voice}
                            })
                        }
                    />
                ) : null}
            </div>
            <div className="generator__actions">
                <span>
                    {task
                        ? task.stage
                        : isFree
                          ? translate('components.canvas.node.node.generator.controls.1cbbbe94')
                          : translate('components.canvas.node.node.generator.controls.92d79778', {p0: credits ?? ''})}
                </span>
                {task ? (
                    <span>{translate('components.canvas.node.node.generator.controls.6a4d599a')}</span>
                ) : (
                    <StudioCreditSendButton
                        credits={credits}
                        isFree={isFree}
                        hasContent={Boolean(promptDraft.trim())}
                        mode="agent"
                        className="generator__send"
                        disabled
                        disabledReason={translate('components.canvas.node.node.generator.controls.8cace62d')}
                        onSend={commitPrompt}
                    />
                )}
            </div>
        </div>
    )
}
