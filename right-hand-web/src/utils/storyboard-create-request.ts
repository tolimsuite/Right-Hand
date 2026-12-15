import type {UserStoryboardCreateRequest} from '@/types/business-api'

export interface StoryboardCreateContext {
    projectId: number
    episodeId: number
}

export function buildStoryboardCreateRequest(
    context: StoryboardCreateContext,
    title?: string,
    sourceStoryboardId?: number
): UserStoryboardCreateRequest {
    const request: UserStoryboardCreateRequest = {
        projectId: context.projectId,
        episodeId: context.episodeId,
        title
    }
    if (sourceStoryboardId != null && Number.isFinite(sourceStoryboardId) && sourceStoryboardId > 0) {
        request.sourceStoryboardId = sourceStoryboardId
    }
    return request
}
