'use client'

import {translate as translateGlobal} from '@/locales'
import {message} from 'antd'
import {handleSseErrorRecharge} from '@/utils/api'
import {shouldOpenUserRechargeFromSseError} from '@/utils/insufficient-balance-recharge'
import type {ExtractAgents, ExtractModalScope} from '@/components/steps/extract-agent-modal'
import {createTaskStream} from '@/hooks/use-task-stream'
import type {AssetExtractType, UserTaskStatus} from '@/types/business-api'
import {
    userAssetExtractEstimate,
    userAssetExtractParallel,
    userBalance,
    userBillingQuote,
    userTaskDetailCached
} from '@/utils/business-api'
import type {ExtractModelCodes} from '@/utils/extract-agent-biz'
import {shouldAnnounceExtractSuccess} from '@/utils/extract-task-success-announce'
import {inferExtractAssetTabFromSse} from '@/utils/infer-extract-asset-tab-from-sse'
import {buildAssetExtractSubmitBody} from '@/utils/asset-extract-submit-body'
import {scriptExtractBaselineStore} from '@/utils/script-extract-baseline'
import {resolveStoryScriptSaveContext} from '@/utils/story-script-save-context'
import {
    buildTaskResumeBillingRequest,
    formatPartialFailedMessage,
    parseTaskPartialFailedData,
    taskPartialFailedNeedsUserRecharge
} from '@/utils/task-partial-failed'
import {resolveStepIndexTotalFromSse} from '@/utils/task-sse-progress-text'
import {requestCancelUserTaskById} from '@/utils/user-task-cancel-flow'

import {
    type ExtractAgentsRuntime,
    extractResultRefreshTypes,
    getExtractFlowContextKey,
    isBenignExtractStreamAbortError,
    isStoryScriptContentFilledForExtract,
    MIN_EXTRACTING_VISIBLE_MS,
    parseTaskId,
    releaseExtractStreamFollow,
    scopeToExtractTypes,
    sleep,
    store,
    syncExtractedAssetsFromServer
} from '@/hooks/create-flow-extract-agents/extract-runtime'

export function startExtractAssets(
    runtime: ExtractAgentsRuntime,
    payload: {
        agents: ExtractAgents
        modelCodes: ExtractModelCodes
        manualModelPickByKind?: Partial<Record<AssetExtractType, boolean>>
        scope: ExtractModalScope
        overwrite?: boolean
    }
) {
    void (async () => {
        const {agents, modelCodes, scope} = payload
        const overwrite = payload.overwrite === true
        const manualModelPickByKind = payload.manualModelPickByKind ?? {}
        const flowCtxAtStart = getExtractFlowContextKey(runtime)
        const sessionAtStart = runtime.extractFollowSession.value
        store().updateExtractAgents(agents)
        store().updateExtractModelCodes(modelCodes)
        store().setExtractingAssets(true)
        runtime.extractStopRequested.value = false
        runtime.extractActiveTaskId.value = null
        runtime.extractStreamCloser.value = null
        store().syncExtractUiToCurrentScope()
        const extractingVisibleStartedAt = Date.now()
        let shouldKeepExtractingVisible = false

        const finishExtracting = () => {
            store().finishAssetExtractUiForCurrentScope()
        }

        const hasStoryScript = () => isStoryScriptContentFilledForExtract(store().formData.storyScript.content)

        const ctx = await resolveStoryScriptSaveContext(store(), runtime.getRoute())
        if (!ctx) {
            message.warning(
                translateGlobal('components.supporting.hooks.create.flow.extract.agents.extract.start.be1f22e1')
            )
            finishExtracting()
            return
        }
        if (!hasStoryScript()) {
            message.warning(
                translateGlobal('components.supporting.hooks.create.flow.extract.agents.extract.start.6a3e880b')
            )
            finishExtracting()
            return
        }

        const extractTypes = scopeToExtractTypes(scope)
        store().setExtractingStage(extractTypes[0] || 'scene')
        store().setExtractingStages({
            scene: extractTypes.includes('scene'),
            character: extractTypes.includes('character'),
            prop: extractTypes.includes('prop')
        })
        store().setExtractingTaskProgress({
            percent: 0,
            stepTitle: translateGlobal('components.supporting.hooks.create.flow.extract.agents.extract.start.22a2973a'),
            message: '',
            stepIndex: null,
            stepTotal: null
        })

        try {
            const estimate = await userAssetExtractEstimate({
                projectId: ctx.projectId,
                episodeId: ctx.episodeId,
                extractTypes
            })
            if ((estimate?.existingCharacterCount ?? 0) > 0 && extractTypes.includes('character')) {
                message.warning(
                    translateGlobal('components.supporting.hooks.create.flow.extract.agents.extract.start.853b5aa2')
                )
            }

            if (runtime.extractStopRequested.value) {
                return
            }

            let rechargeRequired = false
            const runExtractOnce = async (types: AssetExtractType[]): Promise<boolean> => {
                if (types.length === 0) return true
                if (runtime.extractStopRequested.value) return false
                if (
                    sessionAtStart !== runtime.extractFollowSession.value ||
                    getExtractFlowContextKey(runtime) !== flowCtxAtStart
                ) {
                    return false
                }
                store().setExtractingStage(types[0] || 'scene')
                store().setExtractingStages({
                    scene: types.includes('scene'),
                    character: types.includes('character'),
                    prop: types.includes('prop')
                })
                store().setExtractingTaskProgress({
                    percent: 0,
                    stepTitle: translateGlobal(
                        'components.supporting.hooks.create.flow.extract.agents.extract.start.22a2973a'
                    ),
                    message: '',
                    stepIndex: null,
                    stepTotal: null
                })

                if (runtime.extractStopRequested.value) return false

                const submitBody = await buildAssetExtractSubmitBody({
                    store: store(),
                    route: runtime.getRoute(),
                    extractTypes: types,
                    modelCodes,
                    manualModelPickByKind,
                    overwrite
                })
                if (!submitBody)
                    throw new Error(
                        translateGlobal('components.supporting.hooks.create.flow.extract.agents.extract.start.33c807ce')
                    )
                const task = await userAssetExtractParallel(submitBody)
                const taskId = parseTaskId((task as {taskId?: number}).taskId ?? task.id)
                if (!taskId)
                    throw new Error(
                        translateGlobal('components.supporting.hooks.create.flow.extract.agents.extract.start.039e0895')
                    )
                if (runtime.extractStopRequested.value) {
                    try {
                        await requestCancelUserTaskById(taskId)
                    } catch {}
                    return false
                }
                shouldKeepExtractingVisible = true
                runtime.extractActiveTaskId.value = taskId
                runtime.extractStreamScopeKey.value = store().step3GenVisualScopeKey()
                store().setAssetExtractFollowTask(runtime.extractStreamScopeKey.value, taskId)
                store().setAssetExtractShellLiveTaskId(taskId)
                if (typeof window !== 'undefined') {
                    window.dispatchEvent(new CustomEvent('create-flow-global-tasks-updated'))
                }

                let statusRes: {
                    status: UserTaskStatus
                    errorMessage?: string | null
                    needsRecharge?: boolean
                } | null = null
                let streamConnected = false
                try {
                    const stream = createTaskStream(taskId)
                    runtime.extractStreamCloser.value = () => {
                        try {
                            stream.close()
                        } catch {}
                    }
                    const stopWatch = stream.subscribeProgress((p) => {
                        if (sessionAtStart !== runtime.extractFollowSession.value) return
                        if (getExtractFlowContextKey(runtime) !== flowCtxAtStart) return
                        if (!p) return
                        store().setExtractingAssets(true)
                        const msgText = String(p.message || '').trim()
                        const titleText = String(p.stepTitle || '').trim()
                        const {stepIndex, stepTotal} = resolveStepIndexTotalFromSse(p)
                        store().setExtractingTaskProgress({
                            percent:
                                typeof p.progress === 'number' ? p.progress : store().extractingTaskProgress.percent,
                            stepTitle: titleText || msgText || store().extractingTaskProgress.stepTitle,
                            message: msgText || titleText,
                            stepIndex,
                            stepTotal
                        })
                        store().syncExtractUiToCurrentScope()
                        const tab = inferExtractAssetTabFromSse({
                            stage: p.stage,
                            stepTitle: p.stepTitle,
                            message: p.message
                        })
                        if (tab) store().setExtractingStage(tab)
                    })
                    try {
                        const res = await stream.done
                        if (res.type === 'error') {
                            statusRes = {
                                status: 'FAILED',
                                errorMessage:
                                    res.errorMessage ||
                                    translateGlobal(
                                        'components.supporting.hooks.create.flow.extract.agents.extract.start.df100508'
                                    ),
                                needsRecharge: shouldOpenUserRechargeFromSseError(res.errorData, res.errorMessage)
                            }
                        } else if (res.type === 'cancelled') {
                            statusRes = {
                                status: 'CANCELLED',
                                errorMessage:
                                    res.message ||
                                    translateGlobal(
                                        'components.supporting.hooks.create.flow.extract.agents.extract.start.44e60ec3'
                                    )
                            }
                        } else if (res.type === 'partial_failed') {
                            statusRes = {
                                status: 'PARTIAL_FAILED',
                                needsRecharge: taskPartialFailedNeedsUserRecharge(res.data),
                                errorMessage: formatPartialFailedMessage(
                                    res.data,
                                    translateGlobal(
                                        'components.supporting.hooks.create.flow.extract.agents.extract.start.9d19280b'
                                    )
                                )
                            }
                        } else {
                            statusRes = {status: 'SUCCEEDED', errorMessage: null}
                        }
                    } finally {
                        streamConnected = stream.isConnected()
                        stopWatch()
                        runtime.extractStreamCloser.value = null
                        runtime.extractActiveTaskId.value = null
                        releaseExtractStreamFollow(runtime)
                        try {
                            stream.close()
                        } catch {}
                    }
                } catch (e: unknown) {
                    runtime.extractStreamCloser.value = null
                    runtime.extractActiveTaskId.value = null
                    releaseExtractStreamFollow(runtime)
                    if (
                        sessionAtStart !== runtime.extractFollowSession.value ||
                        getExtractFlowContextKey(runtime) !== flowCtxAtStart
                    ) {
                        return false
                    }
                    if (isBenignExtractStreamAbortError(e)) return false
                    if (!streamConnected) throw e
                    statusRes = {
                        status: 'FAILED',
                        errorMessage: String(
                            (
                                e as {
                                    message?: string
                                }
                            )?.message ||
                                translateGlobal(
                                    'components.supporting.hooks.create.flow.extract.agents.extract.start.fa4696b6'
                                )
                        )
                    }
                }

                if (runtime.extractStopRequested.value) {
                    return false
                }
                if (
                    sessionAtStart !== runtime.extractFollowSession.value ||
                    getExtractFlowContextKey(runtime) !== flowCtxAtStart
                ) {
                    return false
                }

                if (!statusRes) {
                    throw new Error(
                        translateGlobal('components.supporting.hooks.create.flow.extract.agents.extract.start.aa7e2f63')
                    )
                }

                if (typeof window !== 'undefined') {
                    window.dispatchEvent(new CustomEvent('create-flow-global-tasks-updated'))
                }

                store().setExtractingTaskProgress({
                    percent: 100,
                    stepTitle: translateGlobal(
                        'components.supporting.hooks.create.flow.extract.agents.extract.start.3ab0595e'
                    ),
                    message: ''
                })
                if (
                    (statusRes.status === 'PARTIAL_FAILED' || statusRes.status === 'FAILED') &&
                    !statusRes.needsRecharge
                ) {
                    const detail = await userTaskDetailCached(taskId, {force: true}).catch(() => null)
                    if (
                        runtime.extractStopRequested.value ||
                        sessionAtStart !== runtime.extractFollowSession.value ||
                        getExtractFlowContextKey(runtime) !== flowCtxAtStart
                    )
                        return false
                    if (detail?.status === 'PARTIAL_FAILED' || detail?.status === 'FAILED') {
                        const failure = parseTaskPartialFailedData(detail.resultData, detail.errorMessage || undefined)
                        statusRes.needsRecharge = failure
                            ? taskPartialFailedNeedsUserRecharge(failure)
                            : shouldOpenUserRechargeFromSseError(null, detail.errorMessage || undefined)

                        if (detail.status === 'PARTIAL_FAILED' && !failure && !statusRes.needsRecharge) {
                            const request = buildTaskResumeBillingRequest(taskId)
                            if (request) {
                                const funds = await Promise.all([
                                    userBillingQuote(request, {force: true}),
                                    userBalance()
                                ]).catch(() => null)
                                if (
                                    runtime.extractStopRequested.value ||
                                    sessionAtStart !== runtime.extractFollowSession.value ||
                                    getExtractFlowContextKey(runtime) !== flowCtxAtStart
                                )
                                    return false
                                if (funds) {
                                    const [quote, account] = funds
                                    const required = Number(quote.preHoldAmount ?? NaN)
                                    const available = Number(account.balance ?? NaN)
                                    statusRes.needsRecharge =
                                        quote.matched === true &&
                                        quote.isFree === false &&
                                        Number.isFinite(required) &&
                                        Number.isFinite(available) &&
                                        required > 0 &&
                                        available < required
                                }
                            }
                        }
                    }
                }
                if (statusRes.needsRecharge) {
                    rechargeRequired = true
                    handleSseErrorRecharge({needRecharge: true, rechargeOwner: 'USER'})
                }

                const refreshTypes = extractResultRefreshTypes(scope, types, runtime.getRoute())
                if (refreshTypes.length > 0) {
                    const pending = await syncExtractedAssetsFromServer(ctx, refreshTypes)
                    store().mergePendingExtractFormAssets(pending)
                }

                if (rechargeRequired) return false
                if (statusRes.status === 'PARTIAL_FAILED') {
                    message.warning(
                        statusRes.errorMessage ||
                            translateGlobal(
                                'components.supporting.hooks.create.flow.extract.agents.extract.start.9d19280b'
                            )
                    )
                    return false
                }

                if (statusRes.status !== 'SUCCEEDED') {
                    throw new Error(
                        statusRes.errorMessage ||
                            translateGlobal(
                                'components.supporting.hooks.create.flow.extract.agents.extract.start.aa7e2f63'
                            )
                    )
                }
                return true
            }

            const isSeries = String(estimate?.projectType || '').toLowerCase() === 'series'
            const hasCharacter = extractTypes.includes('character')
            const hasSceneOrProp = extractTypes.includes('scene') || extractTypes.includes('prop')
            let extractOk = false
            if (isSeries && hasCharacter && hasSceneOrProp) {
                message.info(
                    translateGlobal('components.supporting.hooks.create.flow.extract.agents.extract.start.4ecd3778')
                )
                const charOk = await runExtractOnce(['character'])
                if (runtime.extractStopRequested.value) {
                    message.info(
                        translateGlobal('components.supporting.hooks.create.flow.extract.agents.extract.start.f9c3446a')
                    )
                    runtime.extractStopRequested.value = false
                    return
                }
                if (rechargeRequired) return
                const rest: AssetExtractType[] = []
                if (extractTypes.includes('scene')) rest.push('scene')
                if (extractTypes.includes('prop')) rest.push('prop')
                const restOk = await runExtractOnce(rest)
                extractOk = charOk && restOk
            } else {
                extractOk = await runExtractOnce(extractTypes)
            }

            if (runtime.extractStopRequested.value) {
                message.info(
                    translateGlobal('components.supporting.hooks.create.flow.extract.agents.extract.start.f9c3446a')
                )
                runtime.extractStopRequested.value = false
            } else if (
                shouldAnnounceExtractSuccess({
                    extractOk,
                    stopRequested: runtime.extractStopRequested.value,
                    sessionAtStart,
                    sessionNow: runtime.extractFollowSession.value,
                    flowCtxAtStart,
                    flowCtxNow: getExtractFlowContextKey(runtime)
                })
            ) {
                if (scope === 'all')
                    message.success(
                        translateGlobal('components.supporting.hooks.create.flow.extract.agents.extract.start.fa332971')
                    )
                else if (scope === 'scene')
                    message.success(
                        translateGlobal('components.supporting.hooks.create.flow.extract.agents.extract.start.5cdab173')
                    )
                else if (scope === 'character')
                    message.success(
                        translateGlobal('components.supporting.hooks.create.flow.extract.agents.extract.start.04cc9554')
                    )
                else
                    message.success(
                        translateGlobal('components.supporting.hooks.create.flow.extract.agents.extract.start.ce36cf4a')
                    )
                scriptExtractBaselineStore.recordExtractSuccessBaseline({
                    projectId: ctx.projectId,
                    episodeId: ctx.episodeId,
                    comicVersion: Number(store().scriptComicVersion) || 0,
                    scriptHtml: store().formData.storyScript.content || ''
                })
                store().setExtractModalActionMode('start')
                store().setScriptChangeLightBannerVisible(false)
            }
        } catch (e: unknown) {
            if (
                sessionAtStart !== runtime.extractFollowSession.value ||
                getExtractFlowContextKey(runtime) !== flowCtxAtStart
            ) {
                return
            }
            if (runtime.extractStopRequested.value) {
                message.info(
                    translateGlobal('components.supporting.hooks.create.flow.extract.agents.extract.start.f9c3446a')
                )
                runtime.extractStopRequested.value = false
            } else if (!isBenignExtractStreamAbortError(e)) {
                const err = e as {msg?: string; message?: string}
                message.error(
                    err?.msg ||
                        err?.message ||
                        translateGlobal('components.supporting.hooks.create.flow.extract.agents.extract.start.aa7e2f63')
                )
            }
        } finally {
            if (
                sessionAtStart === runtime.extractFollowSession.value &&
                getExtractFlowContextKey(runtime) === flowCtxAtStart
            ) {
                if (shouldKeepExtractingVisible) {
                    const elapsed = Date.now() - extractingVisibleStartedAt
                    const remain = MIN_EXTRACTING_VISIBLE_MS - elapsed
                    if (remain > 0) {
                        await sleep(remain)
                    }
                }
                finishExtracting()
            }
        }
    })()
}
