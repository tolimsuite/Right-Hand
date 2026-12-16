'use client'

import {useI18n, useTranslation} from '@/locales'
import {useCallback, useEffect, useRef, useState} from 'react'
import {AppstoreOutlined, CloseOutlined} from '@ant-design/icons'
import {message} from 'antd'
import {CanvasPopover as StudioCanvasPopover} from '@/components/canvas/chrome/canvas-popover'
import type {CanvasNode as StudioCanvasNode} from '@/types'
import type {BillingQuoteRequest, UserModelListItem} from '@/types/business-api'
import type {CanvasProjectWorkspaceRuntime} from '@/hooks/studio/use-canvas-project-workspace'
import type {CanvasRuntimeGroup, CanvasRuntimeMember, CanvasRuntimeRun} from '@/types/canvas-runtime-api'
import {
    canvasRuntimeCancel,
    canvasRuntimeGroups,
    canvasRuntimeMembers,
    canvasRuntimeModels,
    canvasRuntimeRespond,
    canvasRuntimeRunDetail,
    canvasRuntimeRunHistory
} from '@/utils/business/canvas-runtime'
import {canvasUserModelList} from '@/utils/business/model'
import {useCanvasBillingQuote} from '@/hooks/studio/use-canvas-billing-quote'
import {canvasQuoteCredits as studioCanvasQuoteCredits} from '@/utils/studio/canvas-quote-display'
import {canvasErrorMessage} from '@/utils/canvas/canvas-error-message'
import {canvasOperationId} from '@/utils/canvas/canvas-id'
import {canvasGenerationCapability} from '@/utils/studio/canvas-generation-models'
import {getComposerPopupContainer as getStudioComposerPopupContainer} from '@/utils/studio/composer-popup-container'
import {
    compatibleCanvasRuntimeMembers,
    studioRuntimeOutputKind,
    type StudioRuntimeWorkspaceView
} from '@/utils/studio/runtime-workspace'
import {StudioComposerChip} from './studio-composer-chip'
import {StudioCreatorPanel} from './studio-creator-panel'
import './studio-runtime-workspace-styles'
import {useStudioSkillWorkspace} from '@/components/studio/skills/studio-skill-workspace-provider'

const FINAL = new Set(['SUCCEEDED', 'FAILED', 'CANCELED'])

type Translate = ReturnType<typeof useTranslation>

const RUNTIME_NODE_KIND_LABEL_KEYS: Partial<Record<StudioCanvasNode['data']['kind'], string>> = {
    text: 'components.studio.composer.studio.runtime.panel.8bf3cf59',
    image: 'components.studio.composer.studio.runtime.panel.8fbee908',
    video: 'components.studio.composer.studio.runtime.panel.65b3e815'
}

const RUNTIME_STATUS_LABEL_KEYS: Record<string, string> = {
    CREATED: 'components.studio.composer.studio.runtime.panel.56e8794f',
    RUNNING: 'components.studio.composer.studio.runtime.panel.c2f177c4',
    WAITING_INPUT: 'components.studio.composer.studio.runtime.panel.e1c59eaa',
    SUCCEEDED: 'components.studio.composer.studio.runtime.panel.5e7b376a',
    FAILED: 'components.studio.composer.studio.runtime.panel.eb208cd0',
    CANCELED: 'components.studio.composer.studio.runtime.panel.212e800b'
}

function runtimeNodeKindLabel(kind: StudioCanvasNode['data']['kind'], translate: Translate): string {
    const key = RUNTIME_NODE_KIND_LABEL_KEYS[kind]
    return key ? translate(key) : translate('components.studio.composer.studio.runtime.panel.41c2c9c0')
}

function runtimeStatusCopy(status: string, translate: Translate): string {
    const key = RUNTIME_STATUS_LABEL_KEYS[status]
    return key ? translate(key) : status
}

function runtimeMemberTypeCopy(type: string, translate: Translate): string {
    if (type === 'SKILL') return translate('components.shared.bddaf3a9')
    if (type === 'AGENT') return translate('components.studio.composer.studio.runtime.panel.aee8663e')
    return type
}

function runtimeRunLabel(run: CanvasRuntimeRun, translate: Translate): string {
    const title =
        run.memberCode ||
        runtimeMemberTypeCopy(run.memberType ?? '', translate) ||
        translate('components.studio.composer.studio.runtime.panel.79630067')
    const id = run.runId == null || String(run.runId).trim() === '' ? '' : String(run.runId)
    return [title, runtimeStatusCopy(run.status, translate), id].filter(Boolean).join(' · ')
}

function runError(run: CanvasRuntimeRun, translate: Translate): string {
    const details = run.errorDetails
    return (
        [
            run.errorMessage,
            details?.reason,
            details?.field
                ? translate('components.studio.composer.studio.runtime.panel.f5b640b8', {p0: details.field})
                : '',
            details?.allowedValues?.length
                ? translate('components.studio.composer.studio.runtime.panel.073ceb70', {
                      p0: details.allowedValues.join(translate('components.shared.bac0ba03'))
                  })
                : ''
        ]
            .filter(Boolean)
            .join(translate('components.shared.9b091a81')) ||
        translate('components.studio.composer.studio.runtime.panel.9f3e7d33')
    )
}

export function StudioRuntimePanel({node, runtime}: {node: StudioCanvasNode; runtime: CanvasProjectWorkspaceRuntime}) {
    const i18n = useI18n()
    const translate = useTranslation()
    const skillWorkspace = useStudioSkillWorkspace()
    const workspaceId = String(runtime.project?.workspace.workspaceId || '')
    const [open, setOpen] = useState(false)
    const [view, setView] = useState<StudioRuntimeWorkspaceView>('run')
    const [loading, setLoading] = useState(false)
    const [groups, setGroups] = useState<CanvasRuntimeGroup[]>([])
    const [groupCode, setGroupCode] = useState('')
    const [members, setMembers] = useState<CanvasRuntimeMember[]>([])
    const [groupModelCount, setGroupModelCount] = useState<number | null>(null)
    const [memberCode, setMemberCode] = useState('')
    const [modelSelection, setModelSelection] = useState<{memberCode: string; modelCode: string} | null>(null)
    const [prompt, setPrompt] = useState(node.data.prompt || '')
    const [runSelection, setRunSelection] = useState<{
        workspaceId: string
        nodeId: string
        value: CanvasRuntimeRun
    } | null>(null)
    const [answer, setAnswer] = useState('')
    const [historySelection, setHistorySelection] = useState<{
        workspaceId: string
        nodeId: string
        items: CanvasRuntimeRun[]
    } | null>(null)
    const invokingRef = useRef(false)
    const run = runSelection?.workspaceId === workspaceId && runSelection.nodeId === node.id ? runSelection.value : null
    const history =
        historySelection?.workspaceId === workspaceId && historySelection.nodeId === node.id
            ? historySelection.items
            : []
    const setRun = useCallback(
        (value: CanvasRuntimeRun | null) => {
            setRunSelection(value ? {workspaceId, nodeId: node.id, value} : null)
        },
        [workspaceId, node.id]
    )
    const setHistory = useCallback(
        (items: CanvasRuntimeRun[]) => {
            setHistorySelection({workspaceId, nodeId: node.id, items})
        },
        [workspaceId, node.id]
    )
    const prependHistory = useCallback(
        (value: CanvasRuntimeRun) => {
            setHistorySelection((current) => {
                const items = current?.workspaceId === workspaceId && current.nodeId === node.id ? current.items : []
                return {
                    workspaceId,
                    nodeId: node.id,
                    items: [value, ...items.filter((item) => String(item.runId) !== String(value.runId))]
                }
            })
        },
        [workspaceId, node.id]
    )
    const selectedRunId = String(run?.runId || '')
    const selectedRunStatus = run?.status
    const observeRun = runtime.observeRun
    const member = members.find((item) => item.memberCode === memberCode)
    const modelCode =
        modelSelection?.memberCode === memberCode &&
        member?.models.some((item) => item.modelCode === modelSelection.modelCode)
            ? modelSelection.modelCode
            : member?.defaultModelCode || member?.models[0]?.modelCode || ''
    const model = member?.models.find((item) => item.modelCode === modelCode)
    const expectedKind = studioRuntimeOutputKind(node.data.kind) ?? 'VIDEO'
    const [catalogSelection, setCatalogSelection] = useState<{key: string; item: UserModelListItem | null}>({
        key: '',
        item: null
    })
    const catalogKey = `${expectedKind}:${modelCode}`
    useEffect(() => {
        if (!open || !modelCode) return
        let active = true
        const modelType = expectedKind.toLowerCase() as 'text' | 'image' | 'video'
        void canvasUserModelList({
            modelType,
            ...(modelType === 'text' ? {} : {generateMode: canvasGenerationCapability(modelType, false)})
        })
            .then((items) => {
                if (active)
                    setCatalogSelection({
                        key: catalogKey,
                        item: items.find((item) => item.modelCode === modelCode) ?? null
                    })
            })
            .catch(() => {
                if (active) setCatalogSelection({key: catalogKey, item: null})
            })
        return () => {
            active = false
        }
    }, [open, catalogKey, expectedKind, modelCode])
    const projection = catalogSelection.key === catalogKey ? catalogSelection.item : null
    const billingRequest: BillingQuoteRequest | null =
        !open || !member || !model || !projection || !prompt.trim()
            ? null
            : expectedKind === 'TEXT'
              ? {quoteType: 'MEDIA_TEXT', payload: {modelName: model.modelCode, prompt: prompt.trim()}}
              : expectedKind === 'IMAGE'
                ? {
                      quoteType: 'MEDIA_IMAGE_PRICING',
                      payload: {
                          modelCode: model.modelCode,
                          generateMode: 'TEXT_TO_IMAGE',
                          imageCount: 1,
                          expectedImageCount: 1,
                          ...(model.capability?.defaultSize
                              ? {
                                    size: model.capability.defaultSize,
                                    resolution: model.capability.defaultSize
                                }
                              : {})
                      }
                  }
                : {
                      quoteType: 'MEDIA_VIDEO',
                      payload: {
                          modelName: model.modelCode,
                          capabilityCode: projection.capabilityCode,
                          prompt: prompt.trim(),
                          ...(model.capability?.defaultDurationSeconds
                              ? {durationSeconds: model.capability.defaultDurationSeconds}
                              : {}),
                          ...(model.capability?.defaultAspectRatio
                              ? {aspectRatio: model.capability.defaultAspectRatio}
                              : {})
                      }
                  }
    const billing = useCanvasBillingQuote(billingRequest)
    const quotedCredits = studioCanvasQuoteCredits(billing.quote)
    const quoteError =
        billing.error ||
        (billing.quote?.matched === false ? translate('components.studio.composer.studio.runtime.panel.33e56812') : '')
    const nodeLabel = runtimeNodeKindLabel(node.data.kind, translate)
    const invokeDisabled =
        loading || !runtime.canEdit || !member || !model || runtime.isNodeBusy(node.id) || quotedCredits == null
    const invokeReason = loading
        ? translate('components.studio.composer.studio.runtime.panel.fe504bc6')
        : !runtime.canEdit
          ? translate('components.studio.composer.studio.runtime.panel.1ec4b019')
          : runtime.isNodeBusy(node.id)
            ? translate('components.studio.composer.studio.runtime.panel.0111368f')
            : !member
              ? translate('components.studio.composer.studio.runtime.panel.f835b05c')
              : !model
                ? translate('components.studio.composer.studio.runtime.panel.1664c5ff')
                : ''

    useEffect(() => {
        if (!open) return
        let active = true
        canvasRuntimeGroups({pageSize: 100})
            .then((result) => {
                if (!active) return
                setGroups(result.data)
                if (!groupCode && result.data.length) setGroupCode(result.data[0].groupCode)
            })
            .catch((error) =>
                message.error(
                    canvasErrorMessage(error, translate('components.studio.composer.studio.runtime.panel.12f570da'))
                )
            )
        return () => {
            active = false
        }
    }, [open, groupCode, translate])

    useEffect(() => {
        if (!open || !groupCode) return
        let active = true
        canvasRuntimeMembers({groupCode, pageSize: 100})
            .then((result) => {
                if (!active) return
                const compatible = compatibleCanvasRuntimeMembers(result.data, expectedKind)
                setMembers(compatible)
                setMemberCode((current) =>
                    compatible.some((item) => item.memberCode === current) ? current : compatible[0]?.memberCode || ''
                )
            })
            .catch((error) =>
                message.error(
                    canvasErrorMessage(error, translate('components.studio.composer.studio.runtime.panel.eb027e99'))
                )
            )
        void canvasRuntimeModels({groupCode, pageSize: 100})
            .then((result) => {
                if (active) setGroupModelCount(result.total)
            })
            .catch(() => {
                if (active) setGroupModelCount(null)
            })
        return () => {
            active = false
        }
    }, [open, groupCode, expectedKind, translate])

    useEffect(() => {
        if (!open || !workspaceId) return
        let active = true
        void canvasRuntimeRunHistory({workspaceId, nodeObjectId: node.id, pageSize: 20})
            .then((result) => {
                if (active) setHistory(result.items)
            })
            .catch((error) => {
                if (active)
                    message.error(
                        canvasErrorMessage(error, translate('components.studio.composer.studio.runtime.panel.8b0b9378'))
                    )
            })
        return () => {
            active = false
        }
    }, [open, node.id, workspaceId, setHistory, translate])

    useEffect(() => {
        if (!open || !workspaceId || !selectedRunId || !selectedRunStatus || FINAL.has(selectedRunStatus)) return
        let active = true
        let inFlight = false
        let trailing = false
        let errorShown = false
        const refresh = () => {
            if (inFlight) {
                trailing = true
                return
            }
            inFlight = true
            void (async () => {
                do {
                    trailing = false
                    try {
                        const detail = await canvasRuntimeRunDetail(selectedRunId)
                        if (
                            active &&
                            String(detail.runId) === selectedRunId &&
                            (detail.workspaceId == null || String(detail.workspaceId) === workspaceId) &&
                            (detail.nodeObjectId == null || detail.nodeObjectId === node.id)
                        ) {
                            errorShown = false
                            setRun(detail)
                        }
                    } catch (error) {
                        if (active && !errorShown) {
                            errorShown = true
                            message.error(
                                canvasErrorMessage(
                                    error,
                                    translate('components.studio.composer.studio.runtime.panel.c653a604')
                                )
                            )
                        }
                    }
                } while (active && trailing)
                inFlight = false
            })()
        }
        const unsubscribe = observeRun(selectedRunId, node.id, refresh)
        refresh()
        return () => {
            active = false
            unsubscribe()
        }
    }, [open, workspaceId, selectedRunId, selectedRunStatus, node.id, observeRun, setRun, translate])

    const invoke = async () => {
        if (invokingRef.current || !member || !model) return
        invokingRef.current = true
        setLoading(true)
        try {
            if (quotedCredits == null)
                throw new Error(translate('components.studio.composer.studio.runtime.panel.fc88a364'))
            if (!projection?.capabilityCode)
                throw new Error(translate('components.studio.composer.studio.runtime.panel.82222ef9'))
            const result = await runtime.invokeMember(node.id, {
                memberType: member.memberType,
                memberCode: member.memberCode,
                prompt,
                modelCode: model.modelCode,
                capabilityCode: projection.capabilityCode,
                ...(expectedKind === 'IMAGE' && model.capability?.defaultSize
                    ? {size: model.capability.defaultSize}
                    : {}),
                ...(expectedKind === 'IMAGE' ? {expectedImageCount: 1} : {}),
                ...(expectedKind === 'VIDEO' && model.capability?.defaultDurationSeconds
                    ? {durationSeconds: model.capability.defaultDurationSeconds}
                    : {}),
                ...(expectedKind === 'VIDEO' && model.capability?.defaultAspectRatio
                    ? {aspectRatio: model.capability.defaultAspectRatio}
                    : {})
            })
            setRun(result)
            prependHistory(result)
            if (result.status === 'FAILED') message.error(runError(result, translate))
        } catch (error) {
            message.error(
                canvasErrorMessage(error, translate('components.studio.composer.studio.runtime.panel.6a534644'))
            )
        } finally {
            invokingRef.current = false
            setLoading(false)
        }
    }

    const workspace = (
        <div
            className="studio-runtime-workspace"
            role="dialog"
            aria-label={translate('components.studio.composer.studio.runtime.panel.cc394141')}
            aria-busy={loading}
        >
            <header className="studio-runtime-workspace__header">
                <div
                    className="studio-runtime-workspace__tabs"
                    role="tablist"
                    aria-label={translate('components.studio.composer.studio.runtime.panel.3da18b30')}
                >
                    <button
                        type="button"
                        role="tab"
                        aria-label={translate('components.studio.composer.studio.runtime.panel.e7f21a8d')}
                        aria-selected={view === 'run'}
                        className={view === 'run' ? 'is-active' : ''}
                        onClick={() => setView('run')}
                    >
                        {translate('components.studio.composer.studio.runtime.panel.121814bc')}
                    </button>
                    <button
                        type="button"
                        role="tab"
                        aria-label={translate('components.studio.composer.studio.runtime.panel.644b4dcd')}
                        aria-selected={view === 'library'}
                        className={view === 'library' ? 'is-active' : ''}
                        onClick={() => {
                            if (skillWorkspace) {
                                setOpen(false)
                                skillWorkspace.openManager()
                            } else setView('library')
                        }}
                    >
                        {translate('components.studio.composer.studio.runtime.panel.52d9e723')}
                    </button>
                </div>
                <p className="studio-runtime-workspace__binding">
                    {translate('components.studio.composer.studio.runtime.panel.3c56ec5e', {p0: nodeLabel ?? ''})}
                </p>
                <button
                    type="button"
                    className="studio-runtime-workspace__close"
                    aria-label={translate('components.studio.composer.studio.runtime.panel.1a20a6ba')}
                    onClick={() => setOpen(false)}
                >
                    <CloseOutlined />
                </button>
            </header>
            {view === 'library' && !skillWorkspace ? (
                <StudioCreatorPanel />
            ) : (
                <div className="studio-runtime-workspace__body">
                    <aside
                        className="studio-runtime-workspace__rail"
                        aria-label={translate('components.studio.composer.studio.runtime.panel.82864002')}
                    >
                        {groups.length ? (
                            groups.map((item) => (
                                <button
                                    key={item.groupCode}
                                    type="button"
                                    className={groupCode === item.groupCode ? 'is-active' : ''}
                                    onClick={() => {
                                        setGroupCode(item.groupCode)
                                        setMemberCode('')
                                        setRun(null)
                                    }}
                                >
                                    <strong>{item.name}</strong>
                                    {item.description ? <small>{item.description}</small> : null}
                                </button>
                            ))
                        ) : (
                            <p className="studio-runtime-workspace__empty">
                                {translate('components.studio.composer.studio.runtime.panel.65a5460d')}
                            </p>
                        )}
                    </aside>
                    <section
                        className="studio-runtime-workspace__catalog"
                        aria-label={translate('components.shared.94395087')}
                    >
                        <header>
                            <strong>{translate('components.studio.composer.studio.runtime.panel.e966cbf6')}</strong>
                            <span>
                                {translate('components.studio.composer.studio.runtime.panel.2fb7d828', {
                                    p0: nodeLabel ?? ''
                                })}
                            </span>
                        </header>
                        <div className="studio-runtime-workspace__cards">
                            {members.length ? (
                                members.map((item) => (
                                    <button
                                        key={item.memberCode}
                                        type="button"
                                        className={`studio-runtime-workspace__card${memberCode === item.memberCode ? ' is-active' : ''}`}
                                        onClick={() => {
                                            setMemberCode(item.memberCode)
                                            setRun(null)
                                        }}
                                    >
                                        <span className="studio-runtime-workspace__card-kicker">
                                            {runtimeMemberTypeCopy(item.memberType, translate)}
                                        </span>
                                        <strong>{item.name}</strong>
                                        <small>{item.description || item.memberCode}</small>
                                    </button>
                                ))
                            ) : (
                                <p className="studio-runtime-workspace__empty">
                                    {translate('components.studio.composer.studio.runtime.panel.ffab65ad')}
                                </p>
                            )}
                        </div>
                    </section>
                    <section
                        className="studio-runtime-workspace__bench"
                        aria-label={translate('components.studio.composer.studio.runtime.panel.56bbc7b6')}
                    >
                        <header>
                            <strong>
                                {member?.name || translate('components.studio.composer.studio.runtime.panel.56bbc7b6')}
                            </strong>
                            {groupModelCount !== null ? (
                                <span>
                                    {translate('components.studio.composer.studio.runtime.panel.e5d246c5', {
                                        p0: groupModelCount ?? ''
                                    })}
                                </span>
                            ) : (
                                <span>{translate('components.studio.composer.studio.runtime.panel.18a5ec8c')}</span>
                            )}
                        </header>
                        <div
                            className="studio-runtime-workspace__models"
                            role="list"
                            aria-label={translate('components.studio.composer.studio.runtime.panel.17775bee')}
                        >
                            {(member?.models || []).map((item) => (
                                <button
                                    key={item.modelCode}
                                    type="button"
                                    role="listitem"
                                    className={modelCode === item.modelCode ? 'is-active' : ''}
                                    onClick={() => setModelSelection({memberCode, modelCode: item.modelCode})}
                                >
                                    {item.modelName || item.modelCode}
                                </button>
                            ))}
                            {!member?.models.length ? (
                                <p className="studio-runtime-workspace__empty">
                                    {translate('components.studio.composer.studio.runtime.panel.1b1a4572')}
                                </p>
                            ) : null}
                        </div>
                        <label className="studio-runtime-workspace__prompt">
                            {translate('components.studio.composer.studio.runtime.panel.58538800')}
                            <textarea
                                value={prompt}
                                onChange={(event) => setPrompt(event.target.value)}
                                rows={5}
                                maxLength={100000}
                                placeholder={translate('components.studio.composer.studio.runtime.panel.5d933f1c')}
                            />
                        </label>
                        {member && model ? (
                            <p className="studio-runtime-workspace__quote" role="status">
                                {quotedCredits != null && !quoteError
                                    ? billing.quote?.isFree
                                        ? translate(
                                              member.memberType === 'AGENT'
                                                  ? 'components.studio.composer.studio.runtime.panel.ecd04537'
                                                  : 'components.studio.composer.studio.runtime.panel.106f6d90'
                                          )
                                        : translate(
                                              member.memberType === 'AGENT'
                                                  ? 'components.studio.composer.studio.runtime.panel.5e1b1520'
                                                  : 'components.studio.composer.studio.runtime.panel.286a6668',
                                              {
                                                  p0: i18n.formatNumber(quotedCredits)
                                              }
                                          )
                                    : '\u00a0'}
                            </p>
                        ) : null}
                        <button
                            type="button"
                            className="studio-runtime-workspace__primary"
                            disabled={invokeDisabled}
                            title={invokeReason || undefined}
                            onClick={() => void invoke()}
                        >
                            {translate('components.studio.composer.studio.runtime.panel.e611b901')}
                        </button>
                        {run ? (
                            <section className="studio-runtime-workspace__result" aria-live="polite">
                                <div className="studio-runtime-workspace__result-head">
                                    <strong>
                                        {translate('components.studio.composer.studio.runtime.panel.28102bf9')}
                                    </strong>
                                    <span className={`studio-runtime-workspace__status is-${run.status.toLowerCase()}`}>
                                        {runtimeStatusCopy(run.status, translate)}
                                    </span>
                                </div>
                                {run.status === 'FAILED' ? (
                                    <p className="studio-runtime-workspace__error" role="alert">
                                        {runError(run, translate)}
                                    </p>
                                ) : null}
                                {run.resultPreview?.textContent ? <pre>{run.resultPreview.textContent}</pre> : null}
                                {run.resultPreview?.resultUrl ? (
                                    <a href={run.resultPreview.resultUrl} target="_blank" rel="noreferrer">
                                        {translate('components.studio.composer.studio.runtime.panel.9412c923')}
                                    </a>
                                ) : null}
                                {run.status === 'SUCCEEDED' && expectedKind === 'TEXT' ? (
                                    <div className="studio-runtime-workspace__actions">
                                        <button
                                            type="button"
                                            onClick={() =>
                                                void runtime
                                                    .adoptRun(node.id, String(run.runId), 'REPLACE')
                                                    .then(() =>
                                                        message.success(
                                                            translate(
                                                                'components.studio.composer.studio.runtime.panel.5de7385f'
                                                            )
                                                        )
                                                    )
                                                    .catch((error) =>
                                                        message.error(
                                                            canvasErrorMessage(
                                                                error,
                                                                translate(
                                                                    'components.studio.composer.studio.runtime.panel.89fbcd64'
                                                                )
                                                            )
                                                        )
                                                    )
                                            }
                                        >
                                            {translate('components.studio.composer.studio.runtime.panel.7cfab174')}
                                        </button>
                                        <button
                                            type="button"
                                            onClick={() =>
                                                void runtime
                                                    .adoptRun(node.id, String(run.runId), 'APPEND')
                                                    .then(() =>
                                                        message.success(
                                                            translate(
                                                                'components.studio.composer.studio.runtime.panel.851219ed'
                                                            )
                                                        )
                                                    )
                                                    .catch((error) =>
                                                        message.error(
                                                            canvasErrorMessage(
                                                                error,
                                                                translate(
                                                                    'components.studio.composer.studio.runtime.panel.89fbcd64'
                                                                )
                                                            )
                                                        )
                                                    )
                                            }
                                        >
                                            {translate('components.studio.composer.studio.runtime.panel.6e429416')}
                                        </button>
                                        <button
                                            type="button"
                                            onClick={() =>
                                                void runtime
                                                    .adoptRun(node.id, String(run.runId), 'CREATE_NODE')
                                                    .then(() =>
                                                        message.success(
                                                            translate(
                                                                'components.studio.composer.studio.runtime.panel.47313d42'
                                                            )
                                                        )
                                                    )
                                                    .catch((error) =>
                                                        message.error(
                                                            canvasErrorMessage(
                                                                error,
                                                                translate(
                                                                    'components.studio.composer.studio.runtime.panel.89fbcd64'
                                                                )
                                                            )
                                                        )
                                                    )
                                            }
                                        >
                                            {translate('components.studio.composer.studio.runtime.panel.afc192b6')}
                                        </button>
                                    </div>
                                ) : null}
                                {run.status === 'WAITING_INPUT' ? (
                                    <div className="studio-runtime-workspace__reply">
                                        <input
                                            value={answer}
                                            onChange={(event) => setAnswer(event.target.value)}
                                            placeholder={translate(
                                                'components.studio.composer.studio.runtime.panel.ecd71c0e'
                                            )}
                                            aria-label={translate(
                                                'components.studio.composer.studio.runtime.panel.1c49bd36'
                                            )}
                                        />
                                        <button
                                            type="button"
                                            className="studio-runtime-workspace__primary"
                                            disabled={!answer.trim()}
                                            onClick={() =>
                                                void canvasRuntimeRespond(
                                                    run.runId,
                                                    answer,
                                                    canvasOperationId('runtime_answer')
                                                )
                                                    .then((next) => {
                                                        setRun(next)
                                                        setAnswer('')
                                                    })
                                                    .catch((error) =>
                                                        message.error(
                                                            canvasErrorMessage(
                                                                error,
                                                                translate(
                                                                    'components.studio.composer.studio.runtime.panel.b1fc302a'
                                                                )
                                                            )
                                                        )
                                                    )
                                            }
                                        >
                                            {translate('components.studio.composer.studio.runtime.panel.3c1d6ce7')}
                                        </button>
                                    </div>
                                ) : null}
                                {!FINAL.has(run.status) ? (
                                    <button
                                        type="button"
                                        className="studio-runtime-workspace__danger"
                                        onClick={() =>
                                            void canvasRuntimeCancel(run.runId)
                                                .then(setRun)
                                                .catch((error) =>
                                                    message.error(
                                                        canvasErrorMessage(
                                                            error,
                                                            translate(
                                                                'components.studio.composer.studio.runtime.panel.c7bb17b6'
                                                            )
                                                        )
                                                    )
                                                )
                                        }
                                    >
                                        {translate('components.studio.composer.studio.runtime.panel.50d5cb72')}
                                    </button>
                                ) : null}
                            </section>
                        ) : null}
                        {history.length ? (
                            <section className="studio-runtime-workspace__history">
                                <strong>{translate('components.studio.composer.studio.runtime.panel.a27abde4')}</strong>
                                {history.map((item) => (
                                    <button
                                        key={String(item.runId)}
                                        type="button"
                                        onClick={() =>
                                            void canvasRuntimeRunDetail(item.runId)
                                                .then(setRun)
                                                .catch((error) =>
                                                    message.error(
                                                        canvasErrorMessage(
                                                            error,
                                                            translate(
                                                                'components.studio.composer.studio.runtime.panel.b2e35408'
                                                            )
                                                        )
                                                    )
                                                )
                                        }
                                    >
                                        {runtimeRunLabel(item, translate)}
                                    </button>
                                ))}
                            </section>
                        ) : null}
                    </section>
                </div>
            )}
        </div>
    )

    return (
        <StudioCanvasPopover
            trigger="click"
            arrow={false}
            open={open}
            onOpenChange={(next) => {
                setOpen(next)
                if (next) {
                    setPrompt(node.data.prompt || '')
                    setView('run')
                }
            }}
            nodePlacement
            getPopupContainer={getStudioComposerPopupContainer}
            classNames={{
                root: 'studio-composer-popover studio-composer-popover--canvas studio-runtime-workspace-popover'
            }}
            styles={{container: {padding: 0, background: 'transparent'}, content: {padding: 0}}}
            content={workspace}
        >
            <StudioComposerChip
                icon={<AppstoreOutlined />}
                label={translate('components.studio.composer.studio.runtime.panel.e7f38898')}
                arrow
                active={open}
            />
        </StudioCanvasPopover>
    )
}
