'use client'

import {translate as translateGlobal} from '@/locales'
import {message} from 'antd'
import {useCreationStore} from '@/stores/canvas/creation'
import {userEpisodeList, userEpisodeSubmitAudit, userProjectPublish, userProjectSubmitAudit} from '@/utils/business-api'
import {applyEpisodeRowToCreationStore} from '@/utils/hydrate-creation-store-from-project-detail'
import {
    auditSubmitBlockedReason,
    canSubmitAudit,
    hasPendingReauditVideo,
    isProjectPublicLockError,
    needsSubmitAuditBeforePublish,
    projectPublicLockUserHint
} from '@/utils/project-audit'
import {fetchUserProjectDetailOnce} from '@/utils/user-project-detail-once'

export interface FlowSubmitDeps {
    getCanSubmit(): boolean

    navigateToWorks(): void
}

export async function runFlowSubmit(
    deps: FlowSubmitDeps,
    opts?: {
        alsoPublish?: boolean
        coverUrl?: string
        projectDesc?: string
    }
): Promise<boolean> {
    const creationStore = useCreationStore.getState()
    const hasExportedVideo =
        creationStore.currentExportStatus === 2 ||
        Boolean(String(creationStore.currentFinalVideoUrl || '').trim()) ||
        Boolean(String(creationStore.currentPendingVideoUrl || '').trim())
    if (!deps.getCanSubmit() && !(opts?.alsoPublish && hasExportedVideo)) {
        message.warning(translateGlobal('components.supporting.hooks.create.flow.route.steps.step.submit.5997752a'))
        return false
    }
    const projectId = creationStore.currentProjectId
    if (!projectId || projectId <= 0) {
        message.error(translateGlobal('components.supporting.hooks.create.flow.route.steps.step.submit.b62c9d78'))
        return false
    }
    const projectType = creationStore.currentProjectType ?? 'movie'
    try {
        const projectDetail = await fetchUserProjectDetailOnce(projectId)
        const resolvePublishBody = () => {
            const coverUrl = String(opts?.coverUrl || projectDetail.coverUrl || '').trim()
            const projectDesc = String(opts?.projectDesc || projectDetail.projectDesc || '').trim()
            if (!coverUrl) {
                message.warning(
                    translateGlobal('components.supporting.hooks.create.flow.route.steps.step.submit.e2328e23')
                )
                return null
            }
            if (!projectDesc) {
                message.warning(
                    translateGlobal('components.supporting.hooks.create.flow.route.steps.step.submit.c4f7a8ca')
                )
                return null
            }
            return {id: projectId, coverUrl, projectDesc}
        }
        if (projectType === 'series') {
            const episodeId = creationStore.currentEpisodeId
            if (episodeId == null || episodeId <= 0) {
                message.error(
                    translateGlobal('components.supporting.hooks.create.flow.route.steps.step.submit.13627ba0')
                )
                return false
            }
            const episodes = await userEpisodeList({projectId})
            const episode = episodes.find((row) => row.id === episodeId)
            if (!episode) {
                message.error(
                    translateGlobal('components.supporting.hooks.create.flow.route.steps.step.submit.7286d76a')
                )
                return false
            }
            applyEpisodeRowToCreationStore(useCreationStore.getState(), episode)

            if (episode.status === 3) {
                message.warning(
                    translateGlobal('components.supporting.hooks.create.flow.route.steps.step.submit.94a7d0e6')
                )
                return false
            }

            const shouldAudit = needsSubmitAuditBeforePublish(episode)
            if (opts?.alsoPublish) {
                const publishBody = resolvePublishBody()
                if (!publishBody) return false
                if (shouldAudit) {
                    await userEpisodeSubmitAudit({id: episodeId})
                }
                try {
                    await userProjectPublish(publishBody)
                    message.success(
                        shouldAudit
                            ? hasPendingReauditVideo(episode)
                                ? translateGlobal(
                                      'components.supporting.hooks.create.flow.route.steps.step.submit.3b9928d7'
                                  )
                                : translateGlobal(
                                      'components.supporting.hooks.create.flow.route.steps.step.submit.b355a85d'
                                  )
                            : translateGlobal(
                                  'components.supporting.hooks.create.flow.route.steps.step.submit.e7a632bc'
                              )
                    )
                } catch (publishErr: unknown) {
                    if (shouldAudit) {
                        message.success(
                            translateGlobal('components.supporting.hooks.create.flow.route.steps.step.submit.efd4c268')
                        )
                    } else {
                        throw publishErr
                    }
                }
                return true
            }

            const blocked = auditSubmitBlockedReason(episode)
            if (blocked) {
                message.warning(blocked)
                return false
            }
            await userEpisodeSubmitAudit({id: episodeId})
            message.success(
                hasPendingReauditVideo(episode)
                    ? translateGlobal('components.supporting.hooks.create.flow.route.steps.step.submit.fb8c03fd')
                    : translateGlobal('components.supporting.hooks.create.flow.route.steps.step.submit.da63f661')
            )
        } else {
            useCreationStore.getState().setCurrentMediaContext({
                projectStatus: projectDetail.status ?? null,
                projectIsPublic: projectDetail.isPublic ?? null,
                episodeStatus: projectDetail.status ?? null,
                episodeEditorId: projectDetail.episodeEditorId ?? null,
                finalVideoUrl: projectDetail.finalVideoUrl ?? null,
                pendingVideoUrl: projectDetail.pendingVideoUrl ?? null,
                exportStatus: projectDetail.exportStatus ?? null
            })

            if (projectDetail.status === 3) {
                message.warning(
                    translateGlobal('components.supporting.hooks.create.flow.route.steps.step.submit.94a7d0e6')
                )
                return false
            }

            const shouldAudit = needsSubmitAuditBeforePublish(projectDetail)
            if (opts?.alsoPublish) {
                const publishBody = resolvePublishBody()
                if (!publishBody) return false
                if (shouldAudit) {
                    await userProjectSubmitAudit({id: projectId})
                }
                try {
                    await userProjectPublish(publishBody)
                    message.success(
                        shouldAudit
                            ? hasPendingReauditVideo(projectDetail)
                                ? translateGlobal(
                                      'components.supporting.hooks.create.flow.route.steps.step.submit.3b9928d7'
                                  )
                                : translateGlobal(
                                      'components.supporting.hooks.create.flow.route.steps.step.submit.b355a85d'
                                  )
                            : translateGlobal(
                                  'components.supporting.hooks.create.flow.route.steps.step.submit.e7a632bc'
                              )
                    )
                } catch (publishErr: unknown) {
                    if (shouldAudit) {
                        message.success(
                            translateGlobal('components.supporting.hooks.create.flow.route.steps.step.submit.efd4c268')
                        )
                    } else {
                        throw publishErr
                    }
                }
                return true
            }

            const blocked = auditSubmitBlockedReason(projectDetail)
            if (blocked) {
                message.warning(blocked)
                return false
            }
            if (!canSubmitAudit(projectDetail)) {
                message.warning(
                    translateGlobal('components.supporting.hooks.create.flow.route.steps.step.submit.6428bab5')
                )
                return false
            }
            await userProjectSubmitAudit({id: projectId})
            message.success(
                hasPendingReauditVideo(projectDetail)
                    ? translateGlobal('components.supporting.hooks.create.flow.route.steps.step.submit.fb8c03fd')
                    : translateGlobal('components.supporting.hooks.create.flow.route.steps.step.submit.33e19882')
            )
        }
        deps.navigateToWorks()
        return true
    } catch (e: unknown) {
        if (isProjectPublicLockError(e)) {
            message.error(projectPublicLockUserHint())
            return false
        }
        const err = e as {msg?: string; message?: string}
        message.error(
            err?.msg ||
                err?.message ||
                (opts?.alsoPublish
                    ? translateGlobal('components.supporting.hooks.create.flow.route.steps.step.submit.eeee3e11')
                    : translateGlobal('components.supporting.hooks.create.flow.route.steps.step.submit.d7da0005'))
        )
        return false
    }
}
