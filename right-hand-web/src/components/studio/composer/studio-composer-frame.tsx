'use client'

import {useI18n, useTranslation} from '@/locales'
import {type ReactNode, useCallback, useEffect, useId, useLayoutEffect, useMemo, useRef, useState} from 'react'
import {CompressOutlined, ExpandAltOutlined, SettingOutlined} from '@ant-design/icons'
import {message, Tooltip} from 'antd'
import {useBillingQuote} from '@/hooks/use-billing-quote'
import {useCanvasBillingQuote} from '@/hooks/studio/use-canvas-billing-quote'
import {useCanvasGenerationQuote} from '@/hooks/studio/use-canvas-generation-quote'
import {useCanvasQuoteReferencePreparation} from '@/hooks/studio/use-canvas-quote-reference-preparation'
import {CanvasQuoteReferenceNotReadyError} from '@/utils/studio/canvas-generation-quote'
import {canvasModelPromptPolicy} from '@/utils/studio/canvas-model-input-validation'
import {canvasComposerInputFeedback} from '@/utils/studio/canvas-composer-input-feedback'
import type {CanvasQuoteState} from '@/hooks/studio/use-canvas-quote'
import {requestCanvasImageQuote, useCanvasImageQuote} from '@/hooks/studio/use-canvas-image-quote'
import type {UserImageGenerationRequest} from '@/types/generation-api'
import {useUiStore as useStudioUiStore} from '@/stores/canvas/ui'
import {markQuoteReferences as markStudioQuoteReferences} from '@/stores/canvas/quote-reference-issues'
import type {BillingQuoteRequest, BillingQuoteVO, UserModelListItem} from '@/types/business-api'
import type {CanvasNode as StudioCanvasNode, ComposerRef as StudioComposerRef} from '@/types'
import {billingQuoteCreditsForDisplay} from '@/utils/billing-quote-display'
import {canvasQuoteCredits as studioCanvasQuoteCredits} from '@/utils/studio/canvas-quote-display'
import {
    applyStudioNumberedImageMentions,
    findStudioImageOrdinals,
    studioComposerAttachmentOrder,
    studioComposerOrderedImages
} from '@/utils/studio/composer-image-order'
import {applyStudioAutoLink, collectStudioAutoLinkCandidates, isStudioAutoLinkEnabled} from '@/utils/studio/auto-link'
import {buildStudioCanvasLiveQuote} from '@/utils/studio/canvas-live-quote'
import {
    hasMentionableContent as hasStudioMentionableContent,
    nodeToComposerRef as studioNodeToComposerRef
} from '@/utils/studio/reference-picker'
import {withPromptMentionOffsets as withStudioPromptMentionOffsets} from '@/utils/studio/composer-prompt-doc'
import {estimateCredits as estimateStudioCredits} from '@/utils/studio/credit-estimate'
import {
    appendComposerRefInstance,
    isComposerRefFrameEligible,
    replaceVideoReference as replaceStudioVideoReference,
    revokeComposerRefPreview as revokeStudioComposerRefPreview,
    sourceKeyOfRef
} from '@/utils/studio/composer-refs'
import {listStudioComposerUpstreamThumbs, studioComposerUpstreamSignature} from '@/utils/studio/composer-upstream'
import {StudioComposerAdvancedSettings} from './studio-composer-advanced-settings'
import {CanvasTooltip as StudioCanvasTooltip} from '@/components/canvas/chrome/canvas-tooltip'
import {StudioIconGlyph} from '@/components/studio/theme/studio-icon-glyph'
import {StudioChromeIcon} from '@/components/studio/theme/studio-chrome-icon'
import {useStudioComposerPresentation} from './studio-composer-presentation-context'
import {StudioComposerPromptEditor, type StudioComposerPromptEditorHandle} from './studio-composer-prompt-editor'
import {StudioComposerAttachmentStrip} from './studio-composer-attachment-strip'
import {StudioVideoReferenceErrors, type VideoReferenceIssueGroup} from './studio-video-reference-errors'
import {StudioCreditSendButton} from './studio-credit-send-button'
import {StudioComposerVoiceInput} from './studio-composer-voice-input'
import {useStudioSpeechInput} from '@/hooks/studio/use-speech-input'
import {StudioComposerUploadButton} from './studio-composer-upload-button'
import {StudioMentionPanel} from './studio-mention-panel'
import {usePanelPresence as useStudioPanelPresence} from '@/hooks/studio/use-panel-presence'
import {StudioCameraLibraryProvider, type StudioCameraLibraryRequest} from './studio-camera-library-context'
import {
    type CameraMarkDraft as StudioCameraMarkDraft,
    createCameraMarkId as createStudioCameraMarkId
} from '@/utils/studio/camera-mark'
import {useCanvasProjectRuntime} from '@/components/studio/free/canvas-project-runtime-context'
import {apiErrorMessage} from '@/utils/api-error'
import {canvasErrorMessage} from '@/utils/canvas/canvas-error-message'
import {canvasResourceMatchesNodeMedia} from '@/utils/canvas/canvas-current-result-resource'
import {fullCropRect} from '@/utils/studio/image-ai-tools'
import {
    canApplyStudioComposerPromptChange,
    resolveStudioComposerPromptCharacterLimit
} from '@/utils/studio/prompt-character-limit'

type MentionPanelState = {
    mode: 'trigger' | 'chip'
    query: string
    rect: DOMRect
}

const EMPTY_COMPOSER_REFS: StudioComposerRef[] = []

export function StudioComposerFrame({
    node,
    topLeft,
    topRight,
    headerTools,
    bottomLeft,
    promptLeading,
    promptTrailing,
    placeholder,
    showCredits,
    pricingModel,
    pricingLoading = false,
    showSend = true,
    readOnly = false,
    allowEmptySubmit = false,
    onSubmit,
    submitDisabledReason,
    resolveBillingRequest,
    resolveCanvasQuoteRequest,
    quoteOverride,
    onPromptDraftChange,
    cameraLibrary = false,
    attachmentControl
}: {
    node: StudioCanvasNode
    topLeft?: ReactNode
    topRight?: ReactNode
    headerTools?: ReactNode
    bottomLeft?: ReactNode
    promptLeading?: ReactNode
    promptTrailing?: ReactNode
    placeholder?: string
    showCredits?: boolean
    pricingModel?: UserModelListItem
    pricingLoading?: boolean
    showSend?: boolean
    readOnly?: boolean
    allowEmptySubmit?: boolean
    onSubmit?: (prompt: string) => unknown | Promise<unknown>
    submitDisabledReason?: string | null
    resolveBillingRequest?: (prompt: string) => BillingQuoteRequest | null
    resolveCanvasQuoteRequest?: (prompt: string) => UserImageGenerationRequest | null
    quoteOverride?: {
        quote: BillingQuoteVO | null
        loading: boolean
        error: string
        preparingReferences?: boolean
    } & Partial<Pick<CanvasQuoteState, 'status' | 'refresh'>>
    onPromptDraftChange?: (prompt: string) => void
    cameraLibrary?: boolean
    attachmentControl?: ReactNode
}) {
    const i18n = useI18n()
    const translate = useTranslation()
    const resolvedPlaceholder = placeholder ?? translate('components.studio.composer.studio.composer.frame.5c1b587f')
    const canvasRuntime = useCanvasProjectRuntime()
    const presentation = useStudioComposerPresentation()
    const [rejectedInput, setRejectedInput] = useState<{
        node: string
        model?: string
        capability?: string | null
        prompt: string
        message: string
    } | null>(null)
    const [draft, setDraft] = useState(() => ({nodeId: node.id, source: node.data.prompt, value: node.data.prompt}))
    const [submitting, setSubmitting] = useState(false)
    const [expanded, setExpanded] = useState(false)
    const [advancedOpen, setAdvancedOpen] = useState(false)
    const [mentionPanel, setMentionPanel] = useState<MentionPanelState | null>(null)
    const mentionVisible = Boolean(mentionPanel && !presentation?.expandOnly)
    const mentionPresence = useStudioPanelPresence(mentionVisible)
    const [lastMentionPanel, setLastMentionPanel] = useState(mentionPanel)
    if (mentionPanel && mentionPanel !== lastMentionPanel) setLastMentionPanel(mentionPanel)
    const displayedMentionPanel = mentionPanel || lastMentionPanel
    const [cameraRequest, setCameraRequest] = useState<StudioCameraLibraryRequest | null>(null)
    const frameRef = useRef<HTMLDivElement>(null)
    const advancedPanelRef = useRef<HTMLDivElement>(null)
    const advancedPanelId = useId()
    const cameraRequestSerial = useRef(0)
    const submittingRef = useRef(false)
    const promptEditorRef = useRef<StudioComposerPromptEditorHandle>(null)
    const expandOnly = Boolean(presentation?.expandOnly)
    const [viewportTransition, setViewportTransition] = useState({expandOnly, restoreMentionFocus: false})
    if (viewportTransition.expandOnly !== expandOnly) {
        setViewportTransition({expandOnly, restoreMentionFocus: expandOnly && mentionPanel !== null})
        if (expandOnly) {
            setMentionPanel(null)
            setCameraRequest(null)
            setAdvancedOpen(false)
        }
    }
    useLayoutEffect(() => {
        if (!expandOnly || !viewportTransition.restoreMentionFocus) return
        frameRef.current?.querySelector<HTMLButtonElement>('[data-composer-expand]')?.focus({preventScroll: true})
    }, [expandOnly, viewportTransition.restoreMentionFocus])
    useLayoutEffect(() => {
        const panel = advancedPanelRef.current
        if (!advancedOpen || !panel || presentation?.expandOnly) return
        panel.scrollIntoView({block: 'nearest'})
        panel.querySelector<HTMLButtonElement>('[role="switch"]')?.focus({preventScroll: true})
    }, [advancedOpen, presentation?.expandOnly])
    const updateNodeData = useStudioUiStore((state) => state.updateNodeData)
    const removeComposerReference = useStudioUiStore((state) => state.removeComposerReference)
    const studioMode = useStudioUiStore((state) => state.canvasMode)
    const scopeKey = useStudioUiStore((state) => state.scopeKey)
    const voiceDraftRef = useRef<{
        nodeId: string
        scopeKey: string
        base: string
        expected: string
        value: string
        previous: string
        refs: StudioComposerRef[]
    } | null>(null)
    const upstreamSignature = useStudioUiStore((state) =>
        studioComposerUpstreamSignature(node.id, state.nodes, state.edges)
    )
    const task = useStudioUiStore((state) =>
        state.tasks.find((item) => item.nodeId === node.id && (item.status === 'running' || item.status === 'queued'))
    )
    const generationBusy = Boolean(
        task ||
        (studioMode === 'free' &&
            (node.data.status === 'queued' || node.data.status === 'generating' || canvasRuntime?.isNodeBusy(node.id)))
    )
    const options = node.data.generationOptions ?? {}
    const autoLinkEnabled = isStudioAutoLinkEnabled(options, studioMode !== 'free')
    const richPrompt = !readOnly && (node.data.kind === 'image' || node.data.kind === 'video')
    const showAdvanced = richPrompt
    const useCatalogPricing = Boolean(canvasRuntime && ['text', 'image', 'video'].includes(node.data.kind))
    const localIsFree = useCatalogPricing ? Boolean(pricingModel?.isFree) : Boolean(node.data.modelIsFree)
    const modelCostCredits = useCatalogPricing ? pricingModel?.costCredits : node.data.modelCostCredits
    const modelPricingPending = Boolean(
        useCatalogPricing && (!pricingModel || (!localIsFree && modelCostCredits == null))
    )
    const localCredits = localIsFree
        ? 0
        : modelPricingPending
          ? 0
          : estimateStudioCredits({
                costCredits: modelCostCredits,
                mediaKind: node.data.mediaKind,
                count: options.count,
                durationSeconds: options.duration
            })
    const promptDraft = draft.nodeId === node.id && draft.source === node.data.prompt ? draft.value : node.data.prompt
    const promptDraftRef = useRef(promptDraft)
    promptDraftRef.current = promptDraft
    const canRemoveReference = !readOnly && (!canvasRuntime || (canvasRuntime.canEdit && canvasRuntime.canMutate))
    const selectedCapability = node.data.generationOptions?.videoCapability || pricingModel?.capabilityCode
    const resolvePromptMaxLength = useCallback(
        (prompt: string) => resolveStudioComposerPromptCharacterLimit(pricingModel, prompt, selectedCapability),
        [pricingModel, selectedCapability]
    )
    const promptLimit = resolvePromptMaxLength(promptDraft)
    const promptPolicy = canvasModelPromptPolicy(pricingModel, selectedCapability)
    const ordinaryMedia = Boolean(
        canvasRuntime &&
        !resolveCanvasQuoteRequest &&
        !quoteOverride &&
        (node.data.kind === 'image' || node.data.kind === 'video')
    )
    const canSendEmpty = allowEmptySubmit || (ordinaryMedia && promptPolicy.optional)
    const promptError =
        ordinaryMedia && !promptPolicy.acceptsText && promptDraft.trim()
            ? translate('components.studio.composer.studio.composer.frame.28488c89')
            : canvasRuntime && promptDraft.length > promptLimit
              ? translate('components.studio.composer.studio.composer.frame.0dc18bed', {
                    p0: i18n.formatNumber(promptLimit),
                    p1: i18n.formatNumber(promptDraft.length)
                })
              : ''
    const quoteReferenceSignature = useStudioUiStore((state) =>
        JSON.stringify(
            [
                ...new Set([
                    ...(node.data.composerRefs ?? []).flatMap((ref) => (ref.nodeId ? [ref.nodeId] : [])),
                    ...(node.data.imageDescribe ? [node.data.imageDescribe.sourceNodeId] : [])
                ])
            ].map((id) => {
                const source = state.nodes.find((item) => item.id === id)
                return [
                    id,
                    source?.data.mediaUrl,
                    source?.data.canvasPrimaryResourceId,
                    source?.data.canvasResourceIds,
                    source?.data.documentContent,
                    source?.data.prompt
                ]
            })
        )
    )
    const ordinaryKind =
        node.data.kind === 'text' || node.data.kind === 'image' || node.data.kind === 'video' ? node.data.kind : null
    const usesGenerationQuote = Boolean(canvasRuntime && ordinaryKind && !resolveCanvasQuoteRequest && !quoteOverride)
    const ordinaryQuote = (() => {
        void quoteReferenceSignature
        if (
            showCredits === false ||
            !usesGenerationQuote ||
            !canvasRuntime ||
            !ordinaryKind ||
            !pricingModel ||
            pricingLoading ||
            (ordinaryKind === 'text' && !promptDraft.trim())
        )
            return {
                input: null,
                error: '',
                requiresPreparation: false
            }
        if (promptError) return {input: null, error: promptError, requiresPreparation: false}
        try {
            return {
                input: {
                    kind: ordinaryKind,
                    request: canvasRuntime.prepareGenerationQuote(ordinaryKind, node, pricingModel, promptDraft)
                },
                error: '',
                requiresPreparation: false
            }
        } catch (error) {
            return {
                input: null,
                error: canvasErrorMessage(
                    error,
                    translate('components.studio.composer.studio.composer.frame.da658229')
                ),
                requiresPreparation: error instanceof CanvasQuoteReferenceNotReadyError
            }
        }
    })()
    const referencePreparation = useCanvasQuoteReferencePreparation(node, canvasRuntime, {
        auto: Boolean(!task && !readOnly && ordinaryQuote.requiresPreparation)
    })
    const ordinaryCanvasQuote = useCanvasGenerationQuote(ordinaryQuote.input, ordinaryQuote.error)
    const canvasLiveQuote =
        showCredits === false ||
        !canvasRuntime ||
        pricingLoading ||
        resolveCanvasQuoteRequest ||
        quoteOverride ||
        usesGenerationQuote ||
        ((node.data.kind === 'image' || node.data.kind === 'video') && !pricingModel)
            ? null
            : buildStudioCanvasLiveQuote({
                  node,
                  modelCode: String(pricingModel?.modelCode || node.data.model || ''),
                  model: pricingModel,
                  prompt: promptDraft,
                  promptOptional: pricingModel?.capability?.promptOptional === true
              })
    const creditsVisible =
        showCredits ?? Boolean(resolveBillingRequest || resolveCanvasQuoteRequest || canvasRuntime || canvasLiveQuote)
    const parentBillingRequest =
        creditsVisible && resolveBillingRequest && promptDraft.trim() ? resolveBillingRequest(promptDraft.trim()) : null
    const billingRequest = parentBillingRequest ?? (creditsVisible ? canvasLiveQuote : null)
    const billingQuote = useBillingQuote(canvasRuntime ? null : billingRequest)
    const canvasBillingQuote = useCanvasBillingQuote(
        canvasRuntime && !quoteOverride && !resolveCanvasQuoteRequest && !usesGenerationQuote ? billingRequest : null
    )
    const canvasQuoteRequest =
        creditsVisible && resolveCanvasQuoteRequest ? resolveCanvasQuoteRequest(promptDraft.trim()) : null
    const canvasQuote = useCanvasImageQuote(canvasQuoteRequest)
    const activeQuote =
        quoteOverride ??
        (resolveCanvasQuoteRequest
            ? canvasQuote
            : usesGenerationQuote
              ? ordinaryCanvasQuote
              : canvasRuntime
                ? canvasBillingQuote
                : billingQuote)
    const activeCanvasQuote =
        quoteOverride ??
        (resolveCanvasQuoteRequest ? canvasQuote : usesGenerationQuote ? ordinaryCanvasQuote : canvasBillingQuote)
    const quotedCredits = canvasRuntime
        ? studioCanvasQuoteCredits(activeQuote.quote)
        : billingQuoteCreditsForDisplay(activeQuote.quote)
    const referencePreparationBlocked = Boolean(
        referencePreparation.busy || referencePreparation.error || quoteOverride?.preparingReferences
    )
    const authoritativeQuote = quotedCredits != null && !referencePreparationBlocked
    const serverQuoteExpected = Boolean(canvasRuntime && creditsVisible)
    const quoteInputReason =
        serverQuoteExpected && !pricingLoading && activeCanvasQuote.status === 'IDLE'
            ? ordinaryQuote.error ||
              submitDisabledReason ||
              (node.data.kind === 'text' && !promptDraft.trim()
                  ? translate('components.studio.composer.studio.composer.frame.bbd15f6a')
                  : !pricingModel && (node.data.kind === 'image' || node.data.kind === 'video')
                    ? translate('components.studio.composer.studio.composer.frame.601d76b4')
                    : translate('components.studio.composer.studio.composer.frame.7a51f8c4'))
            : ''
    const isFree = authoritativeQuote
        ? Boolean(activeQuote.quote?.isFree || (!canvasRuntime && quotedCredits === 0))
        : !serverQuoteExpected && localIsFree
    const credits = authoritativeQuote ? quotedCredits : serverQuoteExpected ? 0 : localCredits
    const setPromptDraft = useCallback(
        (value: string, source = node.data.prompt) => {
            setRejectedInput(null)
            setDraft({nodeId: node.id, source, value})
            onPromptDraftChange?.(value)
        },
        [node.data.prompt, node.id, onPromptDraftChange]
    )

    useEffect(() => {
        const timer = window.setTimeout(() => {
            setMentionPanel(null)
            setExpanded(false)
            setAdvancedOpen(false)
        }, 0)
        return () => window.clearTimeout(timer)
    }, [node.id])

    const commitPrompt = useCallback(
        (value = promptDraft) => {
            const state = useStudioUiStore.getState()
            const current = state.scopeKey === scopeKey ? state.nodes.find((item) => item.id === node.id) : undefined
            if (!current) return
            const offsets = state.canvasMode === 'free' ? promptEditorRef.current?.getMentionOffsets() : undefined
            const composerRefs = offsets
                ? withStudioPromptMentionOffsets(current.data.composerRefs, value, offsets)
                : current.data.composerRefs
            if (value !== current.data.prompt || composerRefs !== current.data.composerRefs) {
                updateNodeData(node.id, {prompt: value, composerRefs})
            }
        },
        [node.id, promptDraft, scopeKey, updateNodeData]
    )

    const resolvePastedMentions = useCallback(() => {
        const state = useStudioUiStore.getState()
        if (state.scopeKey !== scopeKey || !state.nodes.some((item) => item.id === node.id)) return []
        return state.nodes
            .filter((item) => item.id !== node.id && hasStudioMentionableContent(item))
            .map(studioNodeToComposerRef)
    }, [node.id, scopeKey])

    const resolveNumberedImages = useCallback(() => {
        const state = useStudioUiStore.getState()
        const current = state.scopeKey === scopeKey ? state.nodes.find((item) => item.id === node.id) : undefined
        return current ? studioComposerOrderedImages(node.id, state.nodes, state.edges, current.data.composerRefs) : []
    }, [node.id, scopeKey])

    const savePastedMentions = useCallback(
        (prompt: string, added: StudioComposerRef[], offsets: Map<string, number[]>) => {
            const state = useStudioUiStore.getState()
            const current = state.scopeKey === scopeKey ? state.nodes.find((item) => item.id === node.id) : undefined
            if (!current) return
            updateNodeData(node.id, {
                prompt,
                composerRefs: withStudioPromptMentionOffsets(
                    [...(current.data.composerRefs ?? []), ...added],
                    prompt,
                    offsets
                )
            })
            setPromptDraft(prompt, prompt)
            setMentionPanel(null)
        },
        [node.id, scopeKey, setPromptDraft, updateNodeData]
    )

    const dismissMentionPanel = useCallback(
        (mode: MentionPanelState['mode'], restoreFocus = false) => {
            const editor = promptEditorRef.current
            const prompt = mode === 'trigger' ? editor?.discardPendingMention() : null
            if (prompt != null) setPromptDraft(prompt, prompt)
            commitPrompt(prompt ?? editor?.getPrompt())
            setMentionPanel(null)
            if (restoreFocus) editor?.focus()
        },
        [commitPrompt, setPromptDraft]
    )

    const voiceEnabled =
        studioMode === 'free' &&
        !readOnly &&
        (!canvasRuntime || (canvasRuntime.canEdit && canvasRuntime.canMutate)) &&
        !generationBusy &&
        !submitting
    const isVoiceCurrent = () => {
        const snapshot = voiceDraftRef.current
        const state = useStudioUiStore.getState()
        const currentNode = state.nodes.find((item) => item.id === snapshot?.nodeId)
        return Boolean(
            snapshot &&
            state.scopeKey === snapshot.scopeKey &&
            state.canvasMode === 'free' &&
            state.activeNodeId === snapshot.nodeId &&
            currentNode?.data.prompt === snapshot.expected
        )
    }
    const saveVoicePrompt = (value: string) => {
        const snapshot = voiceDraftRef.current
        if (!snapshot || !isVoiceCurrent() || value === snapshot.expected) return
        snapshot.expected = value
        updateNodeData(snapshot.nodeId, {prompt: value})
    }
    const voice = useStudioSpeechInput({
        scopeKey: `${scopeKey}:${node.id}`,
        enabled: voiceEnabled,
        isCurrent: isVoiceCurrent,
        onText: (text, confirmed) => {
            const snapshot = voiceDraftRef.current
            if (!snapshot || !isVoiceCurrent()) return
            const prefix = snapshot.base && !/\s$/.test(snapshot.base) ? `${snapshot.base}\n` : snapshot.base
            const candidate = prefix + text
            const limit = resolvePromptMaxLength(candidate)
            const fit = (suffix: string) => {
                let value = ''
                for (const character of suffix) {
                    if (prefix.length + value.length + character.length > limit) break
                    value += character
                }
                return value ? prefix + value : snapshot.base
            }
            snapshot.value = text ? fit(text) : snapshot.base
            saveVoicePrompt(confirmed ? fit(confirmed) : snapshot.base)
            setPromptDraft(snapshot.value, snapshot.expected)
            promptEditorRef.current?.setFromPrompt(snapshot.value, snapshot.refs)
            promptEditorRef.current?.scrollToEnd()
            if (candidate.length > limit) {
                voice.stop()
                message.warning(
                    translate('components.studio.composer.studio.composer.frame.65edec64', {
                        p0: i18n.formatNumber(limit)
                    })
                )
            }
        },
        onFinish: () => {
            const snapshot = voiceDraftRef.current
            if (!snapshot || !isVoiceCurrent()) return
            if (!snapshot.value) snapshot.value = snapshot.previous
            saveVoicePrompt(snapshot.value)
            setPromptDraft(snapshot.value, snapshot.expected)
            promptEditorRef.current?.setFromPrompt(snapshot.value, snapshot.refs)
        }
    })
    useEffect(() => {
        if (voice.error) message.error(voice.error)
    }, [voice.error])
    const startVoice = () => {
        if (voice.active || !voiceEnabled) return
        if (mentionPanel) dismissMentionPanel(mentionPanel.mode)
        setAdvancedOpen(false)
        const refs = node.data.composerRefs ?? []
        const previous = promptEditorRef.current?.getPrompt() ?? promptDraft
        voiceDraftRef.current = {
            nodeId: node.id,
            scopeKey,
            base: '',
            expected: '',
            value: '',
            previous,
            refs
        }
        updateNodeData(node.id, {prompt: ''})
        setPromptDraft('', '')
        promptEditorRef.current?.setFromPrompt('', refs)
        voice.start()
    }
    useEffect(() => {
        if (!voice.active) return
        return useStudioUiStore.subscribe(() => {
            if (!isVoiceCurrent()) voice.stop()
        })
    }, [voice.active, voice.stop])

    const insertInlineMention = useCallback(
        (base: StudioComposerRef, replaceQuery = false) => {
            const editor = promptEditorRef.current
            if (!editor) return
            const state = useStudioUiStore.getState()
            const current = state.scopeKey === scopeKey ? state.nodes.find((item) => item.id === node.id) : undefined
            if (!current) return
            const appended = appendComposerRefInstance(current.data.composerRefs, {
                kind: base.kind,
                nodeId: base.nodeId,
                assetId: base.assetId,
                title: base.title,
                textContent: base.textContent,
                mediaKind: base.mediaKind,
                previewUrl: base.previewUrl,
                sourceKey: base.sourceKey ?? sourceKeyOfRef(base),
                channel: 'mention'
            })
            if (!editor.insertMention(appended.ref, replaceQuery)) return
            editor.focus()
            const nextPrompt = editor.getPrompt()
            updateNodeData(node.id, {
                prompt: nextPrompt,
                composerRefs:
                    studioMode === 'free'
                        ? withStudioPromptMentionOffsets(appended.refs, nextPrompt, editor.getMentionOffsets())
                        : appended.refs
            })
            setPromptDraft(nextPrompt, nextPrompt)
            setMentionPanel(null)
        },
        [node.id, scopeKey, setPromptDraft, studioMode, updateNodeData]
    )

    const removeReference = useCallback(
        (ref: StudioComposerRef) => {
            if (!canRemoveReference) return
            const editor = promptEditorRef.current
            if (studioMode !== 'free') editor?.removeMentionById(ref.id)
            const prompt = editor?.getPrompt() ?? promptDraftRef.current
            if (!removeComposerReference(node.id, ref, {prompt, offsets: editor?.getMentionOffsets()})) return
            const current = useStudioUiStore.getState().nodes.find((item) => item.id === node.id)
            if (!current) return
            setPromptDraft(current.data.prompt, current.data.prompt)
            editor?.setFromPrompt(current.data.prompt, current.data.composerRefs ?? EMPTY_COMPOSER_REFS)
            if (ref.kind === 'upload') revokeStudioComposerRefPreview(ref)
        },
        [canRemoveReference, node.id, removeComposerReference, setPromptDraft, studioMode]
    )

    const runAutoLink = useCallback(
        (rawPrompt: string): string => {
            const editor = promptEditorRef.current
            if (!showAdvanced || editor?.hasPendingMention() || editor?.hasPastedMentions()) return rawPrompt

            const size = {
                width: node.measured?.width ?? node.width ?? 280,
                height: node.measured?.height ?? node.height ?? 196
            }
            const targetCenter = {
                x: node.position.x + size.width / 2,
                y: node.position.y + size.height / 2
            }
            const state = useStudioUiStore.getState()
            const current = state.scopeKey === scopeKey ? state.nodes.find((item) => item.id === node.id) : undefined
            if (!current) return rawPrompt
            const {nodes, edges} = state
            const editorOffsets = studioMode === 'free' ? promptEditorRef.current?.getMentionOffsets() : undefined
            const savedRefs = current.data.composerRefs
            const boundRefs = editorOffsets
                ? withStudioPromptMentionOffsets(savedRefs, rawPrompt, editorOffsets)
                : savedRefs
            const numbered =
                studioMode === 'free' && findStudioImageOrdinals(rawPrompt).length > 0
                    ? applyStudioNumberedImageMentions(
                          rawPrompt,
                          boundRefs,
                          studioComposerOrderedImages(node.id, nodes, edges, savedRefs)
                      )
                    : {prompt: rawPrompt, refs: boundRefs}
            const liveRefs = numbered.refs
            const candidates = isStudioAutoLinkEnabled(current.data.generationOptions, studioMode !== 'free')
                ? collectStudioAutoLinkCandidates({target: current, nodes})
                : []
            const existingRefIds = new Set((liveRefs ?? []).map((ref) => ref.id))
            const existingSourceKeys = new Set((liveRefs ?? []).map((ref) => sourceKeyOfRef(ref)))
            const result = applyStudioAutoLink({
                prompt: numbered.prompt,
                targetNodeId: node.id,
                targetKind: node.data.kind === 'video' ? 'video' : 'image',
                targetCenter,
                candidates,
                reserveImageOrdinals: studioMode === 'free',
                existingRefIds,
                existingSourceKeys,
                explicitTitles: new Set(
                    (liveRefs ?? [])
                        .filter((ref) => ref.channel === 'mention' || ref.promptMentionOffsets?.length)
                        .map((ref) => ref.title.trim())
                )
            })
            if (!result.changed && numbered.prompt === rawPrompt && liveRefs === boundRefs) return rawPrompt

            const insertions = result.insertions ?? []
            let nextRefs = !insertions.length
                ? liveRefs
                : liveRefs?.map((ref) =>
                      ref.promptMentionOffsets
                          ? {
                                ...ref,
                                promptMentionOffsets: ref.promptMentionOffsets.map(
                                    (offset) =>
                                        offset +
                                        insertions.reduce(
                                            (growth, item) => growth + (item.end <= offset ? item.growth : 0),
                                            0
                                        )
                                )
                            }
                          : ref
                  )
            let nextOptions = current.data.generationOptions ?? {}
            for (const item of result.refs) {
                const appended = appendComposerRefInstance(nextRefs, {
                    kind: 'node',
                    nodeId: item.nodeId,
                    title: item.title,
                    mediaKind: item.mediaKind,
                    previewUrl: item.previewUrl,
                    sourceKey: item.sourceKey,
                    ...(studioMode === 'free'
                        ? {
                              promptMentionOffsets: insertions
                                  .filter((hit) => hit.nodeId === item.nodeId)
                                  .map((hit) => hit.offset)
                          }
                        : {}),
                    channel: 'mention'
                })
                nextRefs = appended.refs
                if (node.data.kind === 'video' && isComposerRefFrameEligible(appended.ref)) {
                    const replacement = replaceStudioVideoReference(nextRefs, nextOptions, appended.ref)
                    nextRefs = replacement.composerRefs
                    nextOptions = replacement.generationOptions
                }
            }
            updateNodeData(node.id, {
                prompt: result.prompt,
                composerRefs: nextRefs,
                generationOptions: nextOptions
            })
            setPromptDraft(result.prompt, result.prompt)
            promptEditorRef.current?.setFromPrompt(result.prompt, nextRefs ?? [])
            return result.prompt
        },
        [node, scopeKey, setPromptDraft, showAdvanced, studioMode, updateNodeData]
    )

    const reportRejectedLength = (length: number, limit: number) => {
        setRejectedInput({
            node: node.id,
            model: node.data.model,
            capability: selectedCapability,
            prompt: promptDraft,
            message: translate('components.studio.composer.studio.composer.frame.ec986347', {
                p0: i18n.formatNumber(length),
                p1: i18n.formatNumber(limit)
            })
        })
    }
    const rejectedMessage =
        rejectedInput?.node === node.id &&
        rejectedInput.model === node.data.model &&
        rejectedInput.capability === selectedCapability &&
        rejectedInput.prompt === promptDraft
            ? rejectedInput.message
            : ''
    const generationBlockReason =
        !generationBusy && canvasRuntime
            ? canvasComposerInputFeedback({
                  ruleError: promptError,
                  referenceError: referencePreparation.error,
                  quoteError: activeQuote.error || ordinaryQuote.error,
                  disabledReason:
                      submitDisabledReason ||
                      (!onSubmit ? translate('components.studio.composer.studio.composer.frame.35c20970') : ''),
                  idleReason: quoteInputReason,
                  missingPrompt: !promptDraft.trim() && !canSendEmpty,
                  unmatched: activeQuote.quote?.matched === false,
                  loading: Boolean(pricingLoading || activeQuote.loading || referencePreparation.busy)
              })
            : ''

    const submit = async () => {
        if (voice.active || (studioMode === 'free' && generationBusy)) return
        const latest = promptEditorRef.current?.getPrompt() ?? promptDraft
        const raw = latest.trim()
        if ((!raw && !canSendEmpty) || submittingRef.current) return
        if (!onSubmit || submitDisabledReason || referencePreparationBlocked) return
        if (serverQuoteExpected && !authoritativeQuote) {
            activeCanvasQuote.refresh?.()
            return
        }
        if (canvasRuntime) {
            const promptMaxLength = resolvePromptMaxLength(latest)
            if (latest.length > promptMaxLength) {
                message.warning(
                    translate('components.studio.composer.studio.composer.frame.37ea26ad', {
                        p0: i18n.formatNumber(promptMaxLength)
                    })
                )
                return
            }
        }
        submittingRef.current = true
        setSubmitting(true)
        try {
            commitPrompt(latest)
            const linked = resolveCanvasQuoteRequest ? latest : runAutoLink(latest)
            const submittedPrompt = canvasRuntime ? linked : linked.trim()
            if (!submittedPrompt.trim() && !canSendEmpty) return
            if (usesGenerationQuote && canvasRuntime && ordinaryKind && pricingModel) {
                const current = useStudioUiStore.getState().nodes.find((item) => item.id === node.id)
                if (!current) throw new Error(translate('components.studio.composer.studio.composer.frame.392d2b9e'))
                const projected =
                    !current.data.model && node.data.model
                        ? {
                              ...current,
                              data: {
                                  ...current.data,
                                  model: node.data.model,
                                  generationOptions: node.data.generationOptions
                              }
                          }
                        : current
                const request = canvasRuntime.prepareGenerationQuote(
                    ordinaryKind,
                    projected,
                    pricingModel,
                    submittedPrompt
                )
                if (JSON.stringify(request) !== JSON.stringify(ordinaryQuote.input?.request)) {
                    activeCanvasQuote.refresh?.()
                    return
                }
            }
            if (resolveCanvasQuoteRequest) {
                const currentRequest = resolveCanvasQuoteRequest(submittedPrompt.trim())
                if (!currentRequest)
                    throw new Error(translate('components.studio.composer.studio.composer.frame.26e63bf1'))
                if (!canvasQuote.quote || JSON.stringify(currentRequest) !== JSON.stringify(canvasQuoteRequest)) {
                    await requestCanvasImageQuote(currentRequest)
                }
            }
            presentation?.restore()
            await onSubmit(submittedPrompt)
        } catch (error: unknown) {
            message.error(
                canvasRuntime
                    ? canvasErrorMessage(error, translate('components.studio.composer.studio.composer.frame.f133f05a'))
                    : apiErrorMessage(error, translate('components.studio.composer.studio.composer.frame.f133f05a'))
            )
        } finally {
            submittingRef.current = false
            setSubmitting(false)
        }
    }

    const openMentionPanelAt = useCallback((mode: MentionPanelState['mode'], query: string, rect: DOMRect | null) => {
        if (!rect) return
        setMentionPanel({mode, query, rect})
    }, [])

    const requestOpenCamera = useCallback((input: Omit<StudioCameraLibraryRequest, 'seq'>) => {
        cameraRequestSerial.current += 1
        setCameraRequest({...input, seq: cameraRequestSerial.current})
    }, [])
    const writeCameraPrompt = useCallback(() => {
        const nextPrompt = promptEditorRef.current?.getPrompt()
        if (nextPrompt == null) return
        setPromptDraft(nextPrompt, nextPrompt)
        if (nextPrompt !== node.data.prompt) updateNodeData(node.id, {prompt: nextPrompt})
    }, [node.data.prompt, node.id, setPromptDraft, updateNodeData])
    const insertCameraMark = useCallback(
        (draft: StudioCameraMarkDraft) => {
            promptEditorRef.current?.insertCameraMark({...draft, id: createStudioCameraMarkId()})
            writeCameraPrompt()
        },
        [writeCameraPrompt]
    )
    const replaceCameraMark = useCallback(
        (id: string, draft: StudioCameraMarkDraft) => {
            promptEditorRef.current?.replaceCameraMark(id, {...draft, id})
            writeCameraPrompt()
        },
        [writeCameraPrompt]
    )
    const cameraLibraryController = useMemo(
        () =>
            cameraLibrary
                ? {
                      request: cameraRequest,
                      requestOpen: requestOpenCamera,
                      insertMark: insertCameraMark,
                      replaceMark: replaceCameraMark
                  }
                : null,
        [cameraLibrary, cameraRequest, insertCameraMark, replaceCameraMark, requestOpenCamera]
    )

    const upstreamThumbs = useMemo(() => {
        if (!richPrompt) return []
        void upstreamSignature
        const {nodes, edges} = useStudioUiStore.getState()
        return studioComposerAttachmentOrder(node.id, nodes, edges, node.data.composerRefs).upstream.map(
            ({key, nodeId, title, mediaKind, previewUrl, removable}) => {
                const ref: StudioComposerRef = {
                    id: `node:${nodeId}`,
                    kind: 'node',
                    nodeId,
                    title,
                    mediaKind,
                    previewUrl
                }
                return {
                    key,
                    nodeId,
                    title,
                    mediaKind,
                    previewUrl,
                    onInsert: () => insertInlineMention(ref),
                    onRemove: studioMode === 'free' && removable ? () => removeReference(ref) : undefined
                }
            }
        )
    }, [
        insertInlineMention,
        node.data.composerRefs,
        node.id,
        removeReference,
        richPrompt,
        studioMode,
        upstreamSignature
    ])

    const quoteFeedbackError = pricingLoading
        ? ''
        : referencePreparation.error ||
          activeQuote.error ||
          quoteInputReason ||
          (activeQuote.quote?.matched === false
              ? translate('components.studio.composer.studio.composer.frame.33e56812')
              : '')
    const quoteFeedbackStatus = serverQuoteExpected
        ? pricingLoading
            ? 'LOADING'
            : activeCanvasQuote.status
        : undefined
    const quoteFeedbackLoading = Boolean(serverQuoteExpected && (pricingLoading || activeQuote.loading))
    const imageIssues = ordinaryCanvasQuote.referenceIssues
    const quoteReferenceIds = ordinaryQuote.input?.request.references?.map((ref) => ref.resourceId).join(',') ?? ''
    const groups = useMemo(() => {
        const result = new Map<string, VideoReferenceIssueGroup>()
        if (!usesGenerationQuote || pricingLoading || !imageIssues?.length) return result
        const allowed = new Set(quoteReferenceIds.split(','))
        for (const issue of imageIssues) {
            if (!allowed.has(issue.resourceId)) continue
            const existing = result.get(issue.resourceId)
            if (existing) existing.issues.push(issue)
            else result.set(issue.resourceId, {resourceId: issue.resourceId, index: issue.index, issues: [issue]})
        }
        return result
    }, [imageIssues, quoteReferenceIds, pricingLoading, usesGenerationQuote])

    const referenceIndex = useMemo(() => {
        const ids = [...new Set(quoteReferenceIds.split(','))].filter(
            (id) => canvasRuntime?.resourceById(id)?.mediaType === 'IMAGE'
        )
        return new Map(ids.map((id, index) => [id, index + 1]))
    }, [canvasRuntime, quoteReferenceIds])

    const issueForRef = useCallback(
        (ref: Pick<StudioComposerRef, 'nodeId' | 'assetId' | 'kind' | 'mediaKind' | 'previewUrl'>) => {
            if (!groups.size || ref.mediaKind !== 'image') return undefined
            const get = (id: string) => {
                const index = groups.get(id)?.index ?? referenceIndex.get(id)
                return index ? {resourceId: id, index, invalid: groups.has(id)} : undefined
            }
            if (ref.kind !== 'asset' && ref.kind !== 'library' && ref.assetId) {
                const direct = get(String(ref.assetId))
                if (direct) return direct
            }
            const source = useStudioUiStore.getState().nodes.find((item) => item.id === ref.nodeId)
            if (!source) return undefined
            const ids = [source.data.canvasPrimaryResourceId, ...(source.data.canvasResourceIds ?? [])]
            for (const id of ids) {
                if (!id) continue
                if (canvasResourceMatchesNodeMedia(canvasRuntime?.resourceById(id), source.data)) {
                    const match = get(id)
                    if (match) return match
                }
            }
            return undefined
        },
        [canvasRuntime, groups, referenceIndex]
    )

    const linkedIssueCount = useMemo(() => {
        if (!groups.size) return 0
        const {nodes, edges} = useStudioUiStore.getState()
        return new Set(
            listStudioComposerUpstreamThumbs(node.id, nodes, edges)
                .map((item) => issueForRef({...item, kind: 'node', mediaKind: item.mediaKind ?? 'image'}))
                .map((item) => (item?.invalid ? item.resourceId : undefined))
                .filter(Boolean)
        ).size
    }, [groups.size, issueForRef, node.id, upstreamSignature])
    useEffect(() => {
        if (linkedIssueCount) return markStudioQuoteReferences(node.id, linkedIssueCount)
    }, [linkedIssueCount, node.id])

    const locateReference = (id: string) => {
        const thumb = frameRef.current?.querySelector<HTMLButtonElement>(
            `[data-invalid-reference="${id}"] .studio-composer-thumbs__hit`
        )
        thumb?.focus()
        thumb?.scrollIntoView({block: 'nearest', inline: 'nearest'})
    }

    const referenceIssueAction = (group: VideoReferenceIssueGroup) => {
        if (readOnly || !canvasRuntime?.canMutate) return null
        const state = useStudioUiStore.getState()
        const ref = node.data.composerRefs?.find((item) => issueForRef(item)?.resourceId === group.resourceId)
        if (ref && !ref.nodeId && ref.kind === 'upload')
            return <StudioComposerUploadButton node={node} replaceRef={ref} />
        const sources = state.edges.filter((edge) => edge.target === node.id).map((edge) => edge.source)
        const source = state.nodes.find(
            (item) =>
                (item.id === ref?.nodeId || sources.includes(item.id)) &&
                issueForRef({kind: 'node', nodeId: item.id, mediaKind: 'image'})?.resourceId === group.resourceId
        )
        if (!source) return null
        const crop = group.issues.some((issue) => issue.kind === 'ASPECT_RATIO')
        return (
            <button
                type="button"
                onClick={() => {
                    state.selectNodes([source.id])
                    if (crop)
                        state.openImageEditSession({
                            mode: 'crop',
                            nodeId: source.id,
                            aspectRatio: 'original',
                            rect: fullCropRect()
                        })
                    window.requestAnimationFrame(() =>
                        window.dispatchEvent(
                            new CustomEvent('studio:focus-node', {
                                detail: {nodeId: source.id}
                            })
                        )
                    )
                }}
            >
                {crop
                    ? translate('components.studio.composer.studio.composer.frame.4ef8bcbe')
                    : translate('components.studio.composer.studio.composer.frame.05278957')}
            </button>
        )
    }

    return (
        <StudioCameraLibraryProvider value={cameraLibraryController}>
            <div
                ref={frameRef}
                className={`studio-composer${expanded ? ' is-expanded' : ''}${presentation?.centered ? ' is-centered' : ''}`}
                onContextMenu={
                    studioMode === 'free' && node.data.status === 'empty' && !node.data.mediaUrl?.trim()
                        ? (event) => {
                              event.preventDefault()
                              event.stopPropagation()
                          }
                        : undefined
                }
            >
                <div
                    className={
                        studioMode === 'free' && node.data.kind === 'image'
                            ? 'studio-composer__top studio-composer__top--single-line'
                            : 'studio-composer__top'
                    }
                >
                    <div>{!presentation?.expandOnly ? topLeft : null}</div>
                    <div className="studio-composer__top-end">
                        {!presentation?.expandOnly ? headerTools : null}
                        {!presentation?.centered && !presentation?.expandOnly ? topRight : null}
                        {presentation?.centered ? (
                            <StudioCanvasTooltip
                                title={translate('components.studio.composer.studio.composer.frame.a9a0d241')}
                            >
                                <button
                                    type="button"
                                    className="studio-composer__expand is-active"
                                    aria-label={translate('components.studio.composer.studio.composer.frame.91a2b0e6')}
                                    onClick={presentation.toggleCentered}
                                >
                                    <StudioIconGlyph name="composerRestore" />
                                </button>
                            </StudioCanvasTooltip>
                        ) : (
                            <>
                                {!presentation?.expandOnly &&
                                    (studioMode === 'free' ? (
                                        <StudioCanvasTooltip
                                            title={
                                                expanded
                                                    ? translate(
                                                          'components.studio.composer.studio.composer.frame.f044ab78'
                                                      )
                                                    : translate(
                                                          'components.studio.composer.studio.composer.frame.f16f4311'
                                                      )
                                            }
                                        >
                                            <button
                                                type="button"
                                                className={`studio-composer__expand${expanded ? ' is-active' : ''}`}
                                                aria-label={
                                                    expanded
                                                        ? translate(
                                                              'components.studio.composer.studio.composer.frame.f044ab78'
                                                          )
                                                        : translate(
                                                              'components.studio.composer.studio.composer.frame.f16f4311'
                                                          )
                                                }
                                                aria-pressed={expanded}
                                                onClick={() => setExpanded((value) => !value)}
                                            >
                                                <StudioIconGlyph name={expanded ? 'composerShorten' : 'composerGrow'} />
                                            </button>
                                        </StudioCanvasTooltip>
                                    ) : (
                                        <Tooltip
                                            title={
                                                expanded
                                                    ? translate(
                                                          'components.studio.composer.studio.composer.frame.c21ee4a5'
                                                      )
                                                    : translate(
                                                          'components.studio.composer.studio.composer.frame.031d9892'
                                                      )
                                            }
                                        >
                                            <button
                                                type="button"
                                                className={`studio-composer__expand${expanded ? ' is-active' : ''}`}
                                                aria-label={
                                                    expanded
                                                        ? translate(
                                                              'components.studio.composer.studio.composer.frame.c21ee4a5'
                                                          )
                                                        : translate(
                                                              'components.studio.composer.studio.composer.frame.031d9892'
                                                          )
                                                }
                                                aria-pressed={expanded}
                                                onClick={() => setExpanded((value) => !value)}
                                            >
                                                {expanded ? <CompressOutlined /> : <ExpandAltOutlined />}
                                            </button>
                                        </Tooltip>
                                    ))}
                                {presentation ? (
                                    <StudioCanvasTooltip
                                        title={translate('components.studio.composer.studio.composer.frame.9c2bec8f')}
                                    >
                                        <button
                                            type="button"
                                            className="studio-composer__expand"
                                            data-composer-expand
                                            aria-label={translate(
                                                'components.studio.composer.studio.composer.frame.d566f8b5'
                                            )}
                                            onClick={presentation.toggleCentered}
                                        >
                                            <StudioIconGlyph name="expand" />
                                        </button>
                                    </StudioCanvasTooltip>
                                ) : null}
                            </>
                        )}
                    </div>
                </div>
                <div className="studio-composer__body">
                    <StudioComposerAttachmentStrip
                        upstream={upstreamThumbs}
                        numberedImages={studioMode === 'free'}
                        refs={node.data.composerRefs}
                        onInsert={insertInlineMention}
                        showMention={richPrompt}
                        onRemove={canRemoveReference ? removeReference : undefined}
                        issueForRef={issueForRef}
                    />
                    {!readOnly ? (
                        <div
                            className={`studio-composer__prompt-wrap${promptLeading ? ' has-leading' : ''}${expanded ? ' is-expanded' : ''}`}
                        >
                            {promptLeading ? (
                                <div className="studio-composer__prompt-leading">{promptLeading}</div>
                            ) : null}
                            {richPrompt ? (
                                <StudioComposerPromptEditor
                                    key={node.id}
                                    ref={promptEditorRef}
                                    placeholder={
                                        voice.active
                                            ? translate('components.studio.composer.studio.composer.frame.d39648c2')
                                            : resolvedPlaceholder
                                    }
                                    readOnly={voice.active}
                                    initialPrompt={voice.active ? promptDraft : node.data.prompt}
                                    initialRefs={node.data.composerRefs ?? EMPTY_COMPOSER_REFS}
                                    resolvePastedMentions={studioMode === 'free' ? resolvePastedMentions : undefined}
                                    resolveNumberedImages={studioMode === 'free' ? resolveNumberedImages : undefined}
                                    onPastedMentionsInserted={studioMode === 'free' ? savePastedMentions : undefined}
                                    onPromptChange={(prompt) => {
                                        setPromptDraft(prompt)
                                    }}
                                    onBlurCommit={(prompt) => {
                                        const state = useStudioUiStore.getState()
                                        if (
                                            voice.active ||
                                            state.scopeKey !== scopeKey ||
                                            !state.nodes.some((item) => item.id === node.id)
                                        )
                                            return
                                        commitPrompt(prompt)
                                        runAutoLink(prompt)
                                    }}
                                    onMentionTrigger={(query, rect) => {
                                        openMentionPanelAt('trigger', query, rect)
                                    }}
                                    onMentionDismiss={() => {
                                        setMentionPanel((current) => (current?.mode === 'trigger' ? null : current))
                                    }}
                                    onMentionChipClick={(_attrs, rect) => {
                                        openMentionPanelAt('chip', '', rect)
                                    }}
                                    onCameraMarkClick={
                                        cameraLibrary
                                            ? (mark) =>
                                                  requestOpenCamera({
                                                      tab: mark.kind,
                                                      replaceId: mark.id,
                                                      optionKey: mark.optionKey
                                                  })
                                            : undefined
                                    }
                                    onSubmit={studioMode === 'free' ? undefined : () => void submit()}
                                    onRejectedLength={reportRejectedLength}
                                    resolveMaxLength={canvasRuntime ? resolvePromptMaxLength : undefined}
                                />
                            ) : (
                                <textarea
                                    value={promptDraft}
                                    readOnly={voice.active}
                                    rows={3}
                                    placeholder={
                                        voice.active
                                            ? translate('components.studio.composer.studio.composer.frame.d39648c2')
                                            : resolvedPlaceholder
                                    }
                                    onChange={(event) => {
                                        const nextPrompt = event.target.value
                                        if (
                                            canvasRuntime &&
                                            !canApplyStudioComposerPromptChange(
                                                promptDraft,
                                                nextPrompt,
                                                resolvePromptMaxLength
                                            )
                                        ) {
                                            reportRejectedLength(nextPrompt.length, resolvePromptMaxLength(nextPrompt))
                                            return
                                        }
                                        setPromptDraft(nextPrompt)
                                    }}
                                    onBlur={() => {
                                        if (!voice.active) commitPrompt()
                                    }}
                                />
                            )}
                            {richPrompt && mentionPresence.rendered && displayedMentionPanel ? (
                                <StudioMentionPanel
                                    target={node}
                                    query={displayedMentionPanel.query}
                                    resolveNumberedImages={studioMode === 'free' ? resolveNumberedImages : undefined}
                                    rect={displayedMentionPanel.rect}
                                    exiting={mentionPresence.exiting}
                                    getEditorElement={() => promptEditorRef.current?.getElement()}
                                    onSelect={(ref) => {
                                        if (mentionPanel) insertInlineMention(ref, mentionPanel.mode === 'trigger')
                                    }}
                                    onDismiss={(restoreFocus) => {
                                        if (mentionPanel) dismissMentionPanel(mentionPanel.mode, restoreFocus)
                                    }}
                                    onQueryChange={(query) => {
                                        setMentionPanel((current) => (current ? {...current, query} : current))
                                    }}
                                />
                            ) : null}
                        </div>
                    ) : null}
                    {promptTrailing}
                    {showAdvanced && advancedOpen && !presentation?.expandOnly ? (
                        <div
                            ref={advancedPanelRef}
                            id={advancedPanelId}
                            role="region"
                            aria-label={translate('components.studio.composer.studio.composer.frame.d5be3403')}
                        >
                            <StudioComposerAdvancedSettings
                                autoLinkEnabled={autoLinkEnabled}
                                onAutoLinkChange={(autoLink) => {
                                    updateNodeData(node.id, {
                                        generationOptions: {...node.data.generationOptions, autoLink}
                                    })
                                }}
                            />
                        </div>
                    ) : null}
                </div>
                {groups.size > 0 ? (
                    <StudioVideoReferenceErrors
                        groups={[...groups.values()]}
                        onLocate={locateReference}
                        renderAction={referenceIssueAction}
                    />
                ) : null}
                <div className="studio-composer__footer">
                    <div className="studio-composer__tools">
                        {attachmentControl === undefined ? (
                            <StudioComposerUploadButton node={node} />
                        ) : (
                            attachmentControl
                        )}
                        {bottomLeft}
                    </div>
                    <div className="studio-composer__actions">
                        <StudioComposerVoiceInput
                            visible={studioMode === 'free' && !readOnly}
                            active={voice.active}
                            state={voice.state}
                            level={voice.level}
                            disabledReason={
                                !voiceEnabled
                                    ? translate('components.studio.composer.studio.composer.frame.1b7e148f')
                                    : voice.unavailable
                            }
                            onStart={startVoice}
                            onStop={voice.stop}
                            leading={
                                showAdvanced ? (
                                    <Tooltip
                                        title={translate('components.studio.composer.studio.composer.frame.d5be3403')}
                                    >
                                        <button
                                            type="button"
                                            className={`studio-composer__advanced-trigger${advancedOpen ? ' is-active' : ''}`}
                                            aria-label={translate(
                                                'components.studio.composer.studio.composer.frame.d5be3403'
                                            )}
                                            aria-pressed={advancedOpen}
                                            aria-expanded={advancedOpen}
                                            aria-controls={advancedOpen ? advancedPanelId : undefined}
                                            onMouseDown={(event) => event.preventDefault()}
                                            onClick={() => {
                                                const latest = promptEditorRef.current?.getPrompt() ?? promptDraft
                                                commitPrompt(latest)
                                                setAdvancedOpen((value) => !value)
                                            }}
                                        >
                                            <StudioChromeIcon name="settings" fallback={<SettingOutlined />} />
                                        </button>
                                    </Tooltip>
                                ) : null
                            }
                            trailing={
                                showSend ? (
                                    <StudioCreditSendButton
                                        credits={credits}
                                        isFree={isFree}
                                        showCredits={creditsVisible}
                                        hasContent={Boolean(promptDraft.trim()) || canSendEmpty}
                                        mode={studioMode === 'free' ? 'generation' : 'agent'}
                                        loading={generationBusy || submitting}
                                        className="composer__send"
                                        onSend={() => void submit()}
                                        authoritative={authoritativeQuote}
                                        pendingQuote={Boolean(serverQuoteExpected && !authoritativeQuote)}
                                        estimateLoading={quoteFeedbackLoading}
                                        estimateLoadingLabel={
                                            pricingLoading
                                                ? translate('components.studio.composer.studio.composer.frame.45ac1be5')
                                                : undefined
                                        }
                                        estimateError={quoteFeedbackError}
                                        quoteStatus={quoteFeedbackStatus}

                                        disabled={Boolean(
                                            promptError ||
                                            submitDisabledReason ||
                                            !onSubmit ||
                                            referencePreparationBlocked ||
                                            (serverQuoteExpected && !authoritativeQuote)
                                        )}
                                        disabledReason={
                                            rejectedMessage ||
                                            generationBlockReason ||
                                            submitDisabledReason ||
                                            (!onSubmit
                                                ? translate('components.studio.composer.studio.composer.frame.35c20970')
                                                : '')
                                        }
                                    />
                                ) : null
                            }
                        />
                    </div>
                </div>
            </div>
        </StudioCameraLibraryProvider>
    )
}
