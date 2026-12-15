import {translate as translateGlobal} from '@/locales'

export type StudioFlowPipelineStageId =
    | 'p0-create'
    | 'p1-config'
    | 'p2-script'
    | 'p3-rps'
    | 'p4-rps-image'
    | 'p5-storyboard'
    | 'p6-video'
    | 'p7-delivery'

export type StudioFlowPipelinePhase = 'running' | 'await-confirm' | 'paused' | 'completed'

export interface StudioFlowPipelineState {
    projectId: number
    episodeId: number
    stageId: StudioFlowPipelineStageId
    phase: StudioFlowPipelinePhase
    updatedAt: string
}

export const STUDIO_FLOW_PIPELINE_STAGES: Array<{
    id: StudioFlowPipelineStageId
    title: string
    summary: string
}> = [
    {
        id: 'p0-create',
        get title() {
            return translateGlobal('components.utils.studio.flow.pipeline.51238f93')
        },
        get summary() {
            return translateGlobal('components.utils.studio.flow.pipeline.fd87cdc5')
        }
    },
    {
        id: 'p1-config',
        get title() {
            return translateGlobal('components.utils.studio.flow.pipeline.2a17fedd')
        },
        get summary() {
            return translateGlobal('components.utils.studio.flow.pipeline.b712bbec')
        }
    },
    {
        id: 'p2-script',
        get title() {
            return translateGlobal('components.utils.studio.flow.pipeline.39fb1497')
        },
        get summary() {
            return translateGlobal('components.utils.studio.flow.pipeline.b799a4fd')
        }
    },
    {
        id: 'p3-rps',
        get title() {
            return translateGlobal('components.utils.studio.flow.pipeline.7b514666')
        },
        get summary() {
            return translateGlobal('components.utils.studio.flow.pipeline.09b3cb0d')
        }
    },
    {
        id: 'p4-rps-image',
        get title() {
            return translateGlobal('components.utils.studio.flow.pipeline.47e90a46')
        },
        get summary() {
            return translateGlobal('components.utils.studio.flow.pipeline.13d8ea92')
        }
    },
    {
        id: 'p5-storyboard',
        get title() {
            return translateGlobal('components.utils.studio.flow.pipeline.e84170b9')
        },
        get summary() {
            return translateGlobal('components.utils.studio.flow.pipeline.915c71a9')
        }
    },
    {
        id: 'p6-video',
        get title() {
            return translateGlobal('components.utils.studio.flow.pipeline.201273e6')
        },
        get summary() {
            return translateGlobal('components.utils.studio.flow.pipeline.dd84ad78')
        }
    },
    {
        id: 'p7-delivery',
        get title() {
            return translateGlobal('components.utils.studio.flow.pipeline.25af97b6')
        },
        get summary() {
            return translateGlobal('components.utils.studio.flow.pipeline.041c03ad')
        }
    }
]

export function studioFlowPipelineStorageKey(projectId: number, episodeId: number): string {
    return `studio-flow-pipeline:${projectId}:${episodeId}`
}

export function readStudioFlowPipelineState(
    projectId: number,
    episodeId: number
): StudioFlowPipelineState | null {
    if (typeof window === 'undefined') return null
    const raw = window.localStorage.getItem(studioFlowPipelineStorageKey(projectId, episodeId))
    if (!raw) return null
    try {
        const parsed = JSON.parse(raw) as StudioFlowPipelineState
        if (parsed.projectId !== projectId || parsed.episodeId !== episodeId) return null
        return parsed
    } catch {
        return null
    }
}

export function writeStudioFlowPipelineState(state: StudioFlowPipelineState): void {
    if (typeof window === 'undefined') return
    window.localStorage.setItem(
        studioFlowPipelineStorageKey(state.projectId, state.episodeId),
        JSON.stringify(state)
    )
}

export function nextStudioFlowPipelineStage(
    stageId: StudioFlowPipelineStageId
): StudioFlowPipelineStageId | null {
    const index = STUDIO_FLOW_PIPELINE_STAGES.findIndex((stage) => stage.id === stageId)
    if (index < 0 || index >= STUDIO_FLOW_PIPELINE_STAGES.length - 1) return null
    return STUDIO_FLOW_PIPELINE_STAGES[index + 1]?.id ?? null
}

export function createStudioFlowPipelineState(
    projectId: number,
    episodeId: number
): StudioFlowPipelineState {
    return {
        projectId,
        episodeId,
        stageId: 'p1-config',
        phase: 'await-confirm',
        updatedAt: new Date().toISOString()
    }
}
