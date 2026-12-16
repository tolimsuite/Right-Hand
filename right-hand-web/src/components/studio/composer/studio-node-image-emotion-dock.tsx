'use client'

import {useTranslation} from '@/locales'
import {useEffect, useRef, useState} from 'react'
import {CloseOutlined, PlusOutlined, SmileOutlined} from '@ant-design/icons'
import {message} from 'antd'
import {useImageActions as useStudioImageActions} from '@/hooks/studio/use-image-actions'
import {useBillingQuote} from '@/hooks/use-billing-quote'
import {useCanvasImageEdit} from '@/hooks/studio/use-canvas-image-edit'
import {useCanvasImageQuote} from '@/hooks/studio/use-canvas-image-quote'
import {useCanvasProjectRuntime} from '@/components/studio/free/canvas-project-runtime-context'
import {useUiStore as useStudioUiStore} from '@/stores/canvas/ui'
import type {CanvasNode as StudioCanvasNode, EmotionSession as StudioEmotionSession} from '@/types'
import {resolveComposerModelFromNode as resolveStudioComposerModelFromNode} from '@/utils/studio/composer-default-model'
import {resolveParamsPanelOptions as resolveStudioParamsPanelOptions} from '@/utils/studio/generation-options'
import {buildStoryboardEditImageSubmission as buildStudioStoryboardEditImageSubmission} from '@/utils/studio/composer-submission'
import {pickMatchedOption} from '@/utils/model-capability'
import {billingQuoteCreditsForDisplay} from '@/utils/billing-quote-display'
import {canvasQuoteCredits as studioCanvasQuoteCredits} from '@/utils/studio/canvas-quote-display'
import {estimateCredits as estimateStudioCredits} from '@/utils/studio/credit-estimate'
import {buildEmotionPrompt as buildStudioEmotionPrompt, emotionGridPoint} from '@/utils/studio/emotion-grid'
import {StudioCreditSendButton} from './studio-credit-send-button'
import {StudioComposerChip} from './studio-composer-chip'
import {CanvasDropdownPopover as StudioCanvasDropdownPopover} from '@/components/canvas/chrome/canvas-dropdown-menu'
import {StudioEmotionControls} from './emotion/studio-emotion-controls'
import './studio-image-emotion-panel-styles'

export function StudioNodeImageEmotionDock({node, session}: {node: StudioCanvasNode; session: StudioEmotionSession}) {
    const translate = useTranslation()
    const actions = useStudioImageActions(node)
    const runtime = useCanvasProjectRuntime()
    const canvasEdit = useCanvasImageEdit(node)
    const ensureSourceResource = canvasEdit.ensureSourceResource
    const [sourceResource, setSourceResource] = useState<{url: string; id: string} | null>(null)
    const [canvasModelCode, setCanvasModelCode] = useState('')
    const [modelOpen, setModelOpen] = useState(false)
    const [qualityOpen, setQualityOpen] = useState(false)
    const [countOpen, setCountOpen] = useState(false)
    const patch = useStudioUiStore((s) => s.patchEmotionSession)
    const close = useStudioUiStore((s) => s.closeEmotionSession)
    const qualityDraft = session.quality || node.data.generationOptions?.quality || ''
    const countDraft = session.count
    const [busy, setBusy] = useState(false)
    const submitting = useRef(false)
    const canvasSelection = canvasEdit.select('canvas.image.emotion', 'image_edit', canvasModelCode)
    const model = canvasEdit.active
        ? canvasSelection.model
        : (resolveStudioComposerModelFromNode(actions.pools.edit, node) ?? actions.pools.edit[0])
    const sourceResourceId = sourceResource && sourceResource.url === node.data.mediaUrl ? sourceResource.id : ''
    const sourceVersion = runtime?.getNodeVersion(node.id) ?? undefined
    useEffect(() => {
        if (!canvasEdit.active || !node.data.mediaUrl) return
        let active = true
        void ensureSourceResource()
            .then((resource) => {
                if (active) setSourceResource({url: node.data.mediaUrl!, id: String(resource.resourceId)})
            })
            .catch(() => {
                if (active) setSourceResource(null)
            })
        return () => {
            active = false
        }
    }, [canvasEdit.active, ensureSourceResource, node.data.mediaUrl])
    const params = resolveStudioParamsPanelOptions('image', model)
    const quality = pickMatchedOption(
        qualityDraft,
        params.qualityOptions.map((o) => o.value),
        params.snapshot.defaultSize
    )
    const countOptions = params.countOptions.filter((o) => o.value <= 4)
    const count = countOptions.some((o) => o.value === countDraft) ? countDraft : (countOptions[0]?.value ?? 1)
    const aspectRatio = pickMatchedOption(
        node.data.generationOptions?.aspectRatio,
        params.ratioOptions.map((o) => o.value),
        params.snapshot.defaultAspectRatio
    )
    const face = session.faces.find((item) => item.id === session.selectedFaceId)
    const prompt = face ? buildStudioEmotionPrompt(face) : ''
    const reason = canvasEdit.active
        ? canvasEdit.disabledReason ||
          (canvasEdit.loading
              ? translate('components.studio.composer.studio.node.image.emotion.dock.086ecff1')
              : !model
                ? canvasEdit.error || translate('components.studio.composer.studio.node.image.emotion.dock.6dd01a93')
                : !sourceResourceId || !sourceVersion
                  ? translate('components.studio.composer.studio.node.image.emotion.dock.cb6fe575')
                  : !face
                    ? translate('components.studio.composer.studio.node.image.emotion.dock.4b14a0eb')
                    : null)
        : (actions.modelsLoading
              ? translate('components.studio.composer.studio.node.image.emotion.dock.82e97a46')
              : actions.reasonFor('edit')) ||
          (!face ? translate('components.studio.composer.studio.node.image.emotion.dock.4b14a0eb') : null)
    const generationOptions = {...node.data.generationOptions, quality, count, aspectRatio}
    const quoteRequest =
        !canvasEdit.active && !reason && model && actions.binding.storyboardId
            ? (buildStudioStoryboardEditImageSubmission({
                  node: {...node, data: {...node.data, generationOptions}},
                  model,
                  storyboardId: actions.binding.storyboardId,
                  prompt
              })?.billingRequest ?? null)
            : null
    const quote = useBillingQuote(quoteRequest)
    const faceInput = face
        ? {
              region: {x: face.rect.x, y: face.rect.y, width: face.rect.w, height: face.rect.h},
              expression: emotionGridPoint(face.affinity, face.arousal).label
          }
        : null
    const canvasQuoteRequest =
        canvasEdit.active && canvasEdit.project && model && sourceResourceId && sourceVersion && faceInput
            ? {
                  modelName: model.modelCode,
                  funcCode: 'canvas.image.emotion',
                  capabilityCode: 'image_edit',
                  projectId: String(canvasEdit.project.projectId),
                  workspaceId: String(canvasEdit.project.workspace.workspaceId),
                  clientRequestId: 'emotion-quote',
                  prompt,
                  size: quality,
                  expectedImageCount: count,
                  imageEdit: {
                      operation: 'EMOTION' as const,
                      sourceResourceId,
                      sourceObjectId: node.id,
                      sourceExpectedVersion: sourceVersion,
                      faces: [faceInput]
                  }
              }
            : null
    const canvasQuote = useCanvasImageQuote(canvasQuoteRequest)
    const activeQuote = canvasEdit.active ? canvasQuote : quote
    const quotedCredits = canvasEdit.active
        ? studioCanvasQuoteCredits(activeQuote.quote)
        : billingQuoteCreditsForDisplay(activeQuote.quote)
    const credits = canvasEdit.active
        ? (quotedCredits ?? 0)
        : (quotedCredits ?? estimateStudioCredits({costCredits: model?.costCredits, count, mediaKind: 'image'}))
    const activeReason =
        reason ||
        (canvasEdit.active
            ? canvasQuote.error ||
              (canvasQuote.quote?.matched === false
                  ? translate('components.studio.composer.studio.node.image.emotion.dock.33e56812')
                  : !canvasQuote.quote
                    ? translate('components.studio.composer.studio.node.image.emotion.dock.2df3a1a3')
                    : '')
            : '')
    const submit = async () => {
        if (submitting.current || activeReason || !model) return
        submitting.current = true
        setBusy(true)
        try {
            const ok =
                canvasEdit.active && faceInput
                    ? await canvasEdit.submit({
                          modelCode: model.modelCode,
                          funcCode: 'canvas.image.emotion',
                          capabilityCode: 'image_edit',
                          imageEdit: {
                              operation: 'EMOTION',
                              sourceObjectId: node.id,
                              sourceExpectedVersion: sourceVersion,
                              faces: [faceInput]
                          },
                          expectedImageCount: count,
                          size: quality,
                          label: translate('components.studio.composer.studio.node.image.emotion.dock.2010ca6f'),
                          purpose: node.data.imagePurpose ?? 'generic',
                          prompt
                      })
                    : await actions.edit(
                          prompt,
                          translate('components.studio.composer.studio.node.image.emotion.dock.2010ca6f'),
                          node.data.imagePurpose,
                          {
                              generationOptions,
                              modelCode: model.modelCode,
                              expectedSourceUrl: session.sourceUrl,
                              isCurrent: () => useStudioUiStore.getState().emotionSession?.id === session.id
                          }
                      )
            if (ok) close(session.id)
        } catch {
            message.error(translate('components.studio.composer.studio.node.image.emotion.dock.cf12f542'))
        } finally {
            submitting.current = false
            setBusy(false)
        }
    }
    if (!face) return null
    const change = (affinity: number, arousal: number) =>
        patch(session.id, {
            faces: session.faces.map((f) => (f.id === face.id ? {...f, affinity, arousal} : f))
        })
    return (
        <section
            className="studio-emotion-panel"
            aria-label={translate('components.studio.composer.studio.node.image.emotion.dock.2010ca6f')}
            onKeyDown={(e) => {
                if (e.key === 'Escape') close(session.id)
            }}
        >
            <header>
                <span>{translate('components.studio.composer.studio.node.image.emotion.dock.96c371fa')}</span>
                <strong aria-live="polite">{emotionGridPoint(face.affinity, face.arousal).label}</strong>
                <span className="studio-emotion-panel__hint">
                    {translate('components.studio.composer.studio.node.image.emotion.dock.ce8805a1')}
                </span>
            </header>
            <StudioEmotionControls key={face.id} affinity={face.affinity} arousal={face.arousal} onChange={change} />
            <div
                className="studio-emotion-roles"
                aria-label={translate('components.studio.composer.studio.node.image.emotion.dock.2095feda')}
            >
                {session.faces.map((f) => (
                    <button
                        type="button"
                        key={f.id}
                        aria-pressed={face.id === f.id}
                        onClick={() => patch(session.id, {selectedFaceId: f.id})}
                    >
                        <span
                            className="studio-emotion-avatar"
                            style={{
                                backgroundImage: `url(${JSON.stringify(session.sourceUrl)})`,
                                backgroundSize: `${100 / f.rect.w}% ${100 / f.rect.h}%`,
                                backgroundPosition: `${(f.rect.x / (1 - f.rect.w || 1)) * 100}% ${(f.rect.y / (1 - f.rect.h || 1)) * 100}%`
                            }}
                        />
                        {f.label}
                    </button>
                ))}
                <button type="button" onClick={() => patch(session.id, {phase: 'picking', manualMode: true})}>
                    <PlusOutlined aria-hidden />
                    {translate('components.studio.composer.studio.node.image.emotion.dock.706c992f')}
                </button>
            </div>
            <footer>
                <button
                    type="button"
                    className="studio-emotion-close"
                    aria-label={translate('components.studio.composer.studio.node.image.emotion.dock.f2dd82f6')}
                    onClick={() => close(session.id)}
                >
                    <CloseOutlined />
                </button>
                <span className="studio-emotion-title">
                    <SmileOutlined aria-hidden />
                    {translate('components.studio.composer.studio.node.image.emotion.dock.2010ca6f')}
                </span>
                {canvasEdit.active && (
                    <StudioCanvasDropdownPopover
                        open={modelOpen}
                        onOpenChange={setModelOpen}
                        placement="top"
                        ariaLabel={translate('components.studio.composer.studio.node.image.emotion.dock.55932f7c')}
                        activeKey={model?.modelCode || ''}
                        items={canvasSelection.models.map((item) => ({
                            key: item.modelCode,
                            label: item.modelName
                        }))}
                        onSelect={setCanvasModelCode}
                        trigger={
                            <StudioComposerChip
                                label={
                                    model?.modelName ||
                                    translate('components.studio.composer.studio.node.image.emotion.dock.47eb1006')
                                }
                                active={modelOpen}
                            />
                        }
                    />
                )}
                <StudioCanvasDropdownPopover
                    open={qualityOpen}
                    onOpenChange={setQualityOpen}
                    placement="top"
                    ariaLabel={translate('components.studio.composer.studio.node.image.emotion.dock.fc11012b')}
                    activeKey={quality}
                    items={params.qualityOptions.map((item) => ({
                        key: item.value,
                        label: item.label
                    }))}
                    onSelect={(value) => patch(session.id, {quality: value})}
                    trigger={<StudioComposerChip label={quality} active={qualityOpen} />}
                />
                <StudioCanvasDropdownPopover
                    open={countOpen}
                    onOpenChange={setCountOpen}
                    placement="top"
                    ariaLabel={translate('components.studio.composer.studio.node.image.emotion.dock.69dee77b')}
                    activeKey={String(count)}
                    items={countOptions.map((item) => ({
                        key: String(item.value),
                        label: translate('components.studio.composer.studio.node.image.emotion.dock.b74d2b6a', {
                            p0: item.value ?? ''
                        })
                    }))}
                    onSelect={(value) => patch(session.id, {count: Number(value)})}
                    trigger={
                        <StudioComposerChip
                            label={translate('components.studio.composer.studio.node.image.emotion.dock.b74d2b6a', {
                                p0: count ?? ''
                            })}
                            active={countOpen}
                        />
                    }
                />
                <StudioCreditSendButton
                    credits={credits}
                    isFree={canvasEdit.active ? canvasQuote.quote?.isFree === true : quotedCredits === 0}
                    hasContent={Boolean(prompt)}
                    mode="agent"
                    loading={busy}
                    authoritative={quotedCredits != null}
                    pendingQuote={Boolean(canvasEdit.active && quotedCredits == null)}
                    estimateLoading={Boolean(activeQuote.loading)}
                    estimateError={activeQuote.error}
                    quoteStatus={canvasEdit.active ? canvasQuote.status : undefined}

                    disabled={Boolean(activeReason) || busy}
                    disabledReason={activeReason ?? ''}
                    onSend={() => {
                        void submit()
                    }}
                />
            </footer>
        </section>
    )
}
