'use client'

import {useTranslation} from '@/locales'
import {useEffect, useState} from 'react'
import {Button} from 'antd'
import {PlayCircleOutlined, StepForwardOutlined} from '@ant-design/icons'
import {
    createStudioFlowPipelineState,
    nextStudioFlowPipelineStage,
    readStudioFlowPipelineState,
    STUDIO_FLOW_PIPELINE_STAGES,
    type StudioFlowPipelineState,
    writeStudioFlowPipelineState
} from '@/utils/studio/flow-pipeline'

export function StudioFlowPipelinePanel({projectId, episodeId}: {projectId: number; episodeId: number}) {
    const translate = useTranslation()
    const [pipeline, setPipeline] = useState<StudioFlowPipelineState | null>(null)

    useEffect(() => {
        const timer = window.setTimeout(() => {
            setPipeline(readStudioFlowPipelineState(projectId, episodeId))
        }, 0)
        return () => window.clearTimeout(timer)
    }, [episodeId, projectId])

    const currentStage = STUDIO_FLOW_PIPELINE_STAGES.find((stage) => stage.id === pipeline?.stageId)

    const startPipeline = () => {
        const next = createStudioFlowPipelineState(projectId, episodeId)
        writeStudioFlowPipelineState(next)
        setPipeline(next)
    }

    const confirmStage = () => {
        if (!pipeline) return
        const nextStageId = nextStudioFlowPipelineStage(pipeline.stageId)
        if (!nextStageId) {
            const completed = {
                ...pipeline,
                phase: 'completed' as const,
                updatedAt: new Date().toISOString()
            }
            writeStudioFlowPipelineState(completed)
            setPipeline(completed)
            return
        }
        const next = {
            ...pipeline,
            stageId: nextStageId,
            phase: 'await-confirm' as const,
            updatedAt: new Date().toISOString()
        }
        writeStudioFlowPipelineState(next)
        setPipeline(next)
    }

    if (!pipeline) {
        return (
            <article className="studio-flow-pipeline">
                <header>
                    <strong>{translate('components.studio.flow.agent.studio.flow.pipeline.panel.eb5632f3')}</strong>
                </header>
                <p>{translate('components.studio.flow.agent.studio.flow.pipeline.panel.d4cddccb')}</p>
                <Button block type="primary" icon={<PlayCircleOutlined />} onClick={startPipeline}>
                    {translate('components.studio.flow.agent.studio.flow.pipeline.panel.58051972')}
                </Button>
            </article>
        )
    }

    return (
        <article className="studio-flow-pipeline">
            <header>
                <strong>
                    {translate('components.studio.flow.agent.studio.flow.pipeline.panel.8451dd40', {
                        p0: currentStage?.title ?? pipeline.stageId ?? ''
                    })}
                </strong>
            </header>
            <p>{currentStage?.summary}</p>
            <p className="studio-flow-pipeline__phase">
                {pipeline.phase === 'completed'
                    ? translate('components.studio.flow.agent.studio.flow.pipeline.panel.ba6d19b1')
                    : translate('components.studio.flow.agent.studio.flow.pipeline.panel.a191abcd')}
            </p>
            {pipeline.phase !== 'completed' ? (
                <Button block type="primary" icon={<StepForwardOutlined />} onClick={confirmStage}>
                    {translate('components.studio.flow.agent.studio.flow.pipeline.panel.40bbac82')}
                </Button>
            ) : null}
        </article>
    )
}
