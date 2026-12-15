import type {
    ApiEnvelope,
    UserAssetExtractCancelRequest,
    UserAssetExtractEstimateData,
    UserAssetExtractEstimateRequest,
    UserAssetExtractFormGenerateCardImageData,
    UserAssetExtractFormGenerateCardImageRequest,
    UserAssetExtractFormGenerateCreationImageData,
    UserAssetExtractFormGenerateCreationImageRequest,
    UserAssetExtractFormGenerateData,
    UserAssetExtractFormGenerateEditImageData,
    UserAssetExtractFormGenerateEditImageRequest,
    UserAssetExtractFormGenerateImageData,
    UserAssetExtractFormGenerateImageRequest,
    UserAssetExtractFormGenerateMultiViewImageData,
    UserAssetExtractFormGenerateMultiViewImageRequest,
    UserAssetExtractFormGenerateRequest,
    UserAssetExtractParallelRequest,
    UserAssetExtractResumeData,
    UserAssetExtractResumeRequest,
    UserAssetExtractStoryboardGenerateMultiViewGridImageData,
    UserAssetExtractStoryboardGenerateMultiViewGridImageRequest,
    UserTaskRow
} from '@/types/business-api'
import {request} from '@/utils/api'
import {unwrap} from '@/utils/business/shared'
import {userTaskCancel, userTaskResume} from '@/utils/business/task'

export async function userAssetExtractFormGenerateMultiViewImage(
    body: UserAssetExtractFormGenerateMultiViewImageRequest
): Promise<UserAssetExtractFormGenerateMultiViewImageData> {
    const res = await request.post<ApiEnvelope<UserAssetExtractFormGenerateMultiViewImageData>>(
        '/api/user/asset/extract/form/generate-multi-view-image',
        body
    )
    return unwrap(res)
}

export async function userAssetExtractStoryboardGenerateMultiViewGridImage(
    body: UserAssetExtractStoryboardGenerateMultiViewGridImageRequest
): Promise<UserAssetExtractStoryboardGenerateMultiViewGridImageData> {
    const res = await request.post<ApiEnvelope<UserAssetExtractStoryboardGenerateMultiViewGridImageData>>(
        '/api/user/asset/extract/storyboard/generate-multi-view-grid-image',
        body
    )
    return unwrap(res)
}

export async function userAssetExtractFormGenerateCreationImage(
    body: UserAssetExtractFormGenerateCreationImageRequest
): Promise<UserAssetExtractFormGenerateCreationImageData> {
    const res = await request.post<ApiEnvelope<UserAssetExtractFormGenerateCreationImageData>>(
        '/api/user/asset/extract/form/generate-creation-image',
        body
    )
    return unwrap(res)
}

export async function userAssetExtractFormGenerateEditImage(
    body: UserAssetExtractFormGenerateEditImageRequest
): Promise<UserAssetExtractFormGenerateEditImageData> {
    return userAssetExtractFormGenerateCreationImage(body)
}

export async function userAssetExtractEstimate(
    body: UserAssetExtractEstimateRequest
): Promise<UserAssetExtractEstimateData> {
    const res = await request.post<ApiEnvelope<UserAssetExtractEstimateData>>(
        '/api/user/asset/extract/estimate',
        body
    )
    return unwrap(res)
}

export async function userAssetExtractParallel(
    body: UserAssetExtractParallelRequest
): Promise<UserTaskRow> {
    const res = await request.post<ApiEnvelope<UserTaskRow>>('/api/user/asset/extract/parallel', body)
    return unwrap(res)
}

export async function userAssetExtractCancel(body: UserAssetExtractCancelRequest): Promise<unknown> {
    return userTaskCancel({taskId: body.taskId})
}

export async function userAssetExtractResume(
    body: UserAssetExtractResumeRequest
): Promise<UserAssetExtractResumeData> {
    return userTaskResume(body)
}

export async function userAssetExtractFormGenerate(
    body: UserAssetExtractFormGenerateRequest
): Promise<UserAssetExtractFormGenerateData> {
    const res = await request.post<ApiEnvelope<UserAssetExtractFormGenerateData>>(
        '/api/user/asset/extract/form/generate',
        body
    )
    return unwrap(res)
}

export async function userAssetExtractFormGenerateImage(
    body: UserAssetExtractFormGenerateImageRequest
): Promise<UserAssetExtractFormGenerateImageData> {
    const res = await request.post<ApiEnvelope<UserAssetExtractFormGenerateImageData>>(
        '/api/user/asset/extract/form/generate-image',
        body
    )
    return unwrap(res)
}

export async function userAssetExtractFormGenerateCardImage(
    body: UserAssetExtractFormGenerateCardImageRequest
): Promise<UserAssetExtractFormGenerateCardImageData> {
    const res = await request.post<ApiEnvelope<UserAssetExtractFormGenerateCardImageData>>(
        '/api/user/asset/extract/form/generate-card-image',
        body
    )
    return unwrap(res)
}
