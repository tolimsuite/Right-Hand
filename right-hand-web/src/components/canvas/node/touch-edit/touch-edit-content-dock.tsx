'use client'

import {useTranslation} from '@/locales'
import {UnorderedListOutlined} from '@ant-design/icons'
import {useUiStore} from '@/stores/canvas/ui'
import {canSubmitTouchEdit} from '@/utils/studio/touch-edit-session-model'
import {regionThumbStyle} from '@/utils/studio/region-thumb-style'
import {useTouchEditActions} from '@/hooks/studio/use-touch-edit-actions'
import {StudioCreditSendButton} from '@/components/studio/composer/studio-credit-send-button'
import {StudioComposerChip} from '@/components/studio/composer/studio-composer-chip'
import {CanvasDropdownPopover} from '../../chrome/canvas-dropdown-menu'
import {useCanvasImageEdit} from '@/hooks/studio/use-canvas-image-edit'
import {useCanvasImageQuote} from '@/hooks/studio/use-canvas-image-quote'
import {useCanvasProjectRuntime} from '@/components/studio/free/canvas-project-runtime-context'
import type {CanvasNode, TouchEditRegion} from '@/types'
import {useEffect, useState} from 'react'
import {message} from 'antd'
import {canvasQuoteCredits} from '@/utils/studio/canvas-quote-display'

export function TouchEditContentDock({nodeId}: {nodeId: string}) {
    const translate = useTranslation()
    const session = useUiStore((state) => state.touchEditSession)
    const patchTouchEditSession = useUiStore((state) => state.patchTouchEditSession)
    const closeTouchEditSession = useUiStore((state) => state.closeTouchEditSession)
    const mediaUrl = useUiStore((state) => state.nodes.find((item) => item.id === nodeId)?.data.mediaUrl || '')
    const node = useUiStore((state) => state.nodes.find((item) => item.id === nodeId))
    const {generate, busy} = useTouchEditActions(nodeId)

    if (!session || session.nodeId !== nodeId) return null

    const edits = session.edits
    const canSubmit = canSubmitTouchEdit(edits) && !busy

    return (
        <div
            className="touch-edit-content"
            role="region"
            aria-label={translate('components.canvas.node.touch.edit.touch.edit.content.dock.e4a86379')}
        >
            <div className="touch-edit-content__head">
                <span>
                    <UnorderedListOutlined style={{marginRight: 6}} />
                    {translate('components.canvas.node.touch.edit.touch.edit.content.dock.e4a86379')}
                </span>
                <span>
                    {edits.length > 0
                        ? translate('components.canvas.node.touch.edit.touch.edit.content.dock.0aa8ee92', {
                              p0: edits.length ?? ''
                          })
                        : translate('components.canvas.node.touch.edit.touch.edit.content.dock.a4f8c7a2')}
                </span>
            </div>
            {edits.length > 0 ? (
                <div className="touch-edit-content__list">
                    {edits.map((item) => (
                        <button
                            key={item.id}
                            type="button"
                            className={`touch-edit-content__row${session.activeRegionId === item.id ? ' is-active' : ''}`}
                            onClick={() => patchTouchEditSession({activeRegionId: item.id})}
                        >
                            <div
                                className="touch-edit-region-menu__thumb"
                                style={regionThumbStyle(mediaUrl, item.rect, 28)}
                            />
                            <span className="touch-edit-content__tag">
                                {item.detectLabel?.trim() ||
                                    translate('components.canvas.node.touch.edit.touch.edit.content.dock.acc9a9cd')}
                            </span>
                            <span className="touch-edit-content__text">{item.instruction}</span>
                        </button>
                    ))}
                </div>
            ) : null}
            <div className="touch-edit-content__actions">
                <button type="button" className="touch-edit-content__cancel" onClick={() => closeTouchEditSession()}>
                    {translate('components.canvas.node.touch.edit.touch.edit.content.dock.000894d0')}
                </button>
                {node ? (
                    <TouchEditGenerate
                        node={node}
                        edits={edits}
                        canSubmit={canSubmit}
                        busy={busy}
                        onDemoGenerate={generate}
                    />
                ) : null}
            </div>
        </div>
    )
}

function TouchEditGenerate({
    node,
    edits,
    canSubmit,
    busy,
    onDemoGenerate
}: {
    node: CanvasNode
    edits: TouchEditRegion[]
    canSubmit: boolean
    busy: boolean
    onDemoGenerate: () => Promise<boolean>
}) {
    const translate = useTranslation()
    const canvasEdit = useCanvasImageEdit(node)
    const ensureSourceResource = canvasEdit.ensureSourceResource
    const runtime = useCanvasProjectRuntime()
    const [modelCode, setModelCode] = useState('')
    const [modelOpen, setModelOpen] = useState(false)
    const [sourceResource, setSourceResource] = useState<{url: string; id: string} | null>(null)
    const [submitting, setSubmitting] = useState(false)
    const selection = canvasEdit.select('canvas.image.touch_edit', 'image_edit', modelCode)
    const model = selection.model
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
    const selections = edits.slice(0, 8).map((item) => ({
        x: item.rect.x,
        y: item.rect.y,
        width: item.rect.w,
        height: item.rect.h,
        instruction: item.instruction.trim()
    }))
    const quoteRequest =
        canvasEdit.active &&
        canvasEdit.project &&
        model &&
        sourceResourceId &&
        sourceVersion &&
        canSubmit &&
        edits.length <= 8 &&
        !edits.some((item) => item.kind === 'move')
            ? {
                  modelName: model.modelCode,
                  funcCode: 'canvas.image.touch_edit',
                  capabilityCode: 'image_edit',
                  projectId: String(canvasEdit.project.projectId),
                  workspaceId: String(canvasEdit.project.workspace.workspaceId),
                  clientRequestId: 'touch-edit-quote',
                  prompt: '',
                  expectedImageCount: 1,
                  imageEdit: {
                      operation: 'TOUCH_EDIT' as const,
                      sourceResourceId,
                      sourceObjectId: node.id,
                      sourceExpectedVersion: sourceVersion,
                      selections
                  }
              }
            : null
    const quote = useCanvasImageQuote(quoteRequest)
    const quotedCredits = canvasQuoteCredits(quote.quote)
    const reason = canvasEdit.active
        ? canvasEdit.disabledReason ||
          (edits.some((item) => item.kind === 'move')
              ? translate('components.canvas.node.touch.edit.touch.edit.content.dock.a2f2739d')
              : edits.length > 8
                ? translate('components.canvas.node.touch.edit.touch.edit.content.dock.bcb93d9e')
                : !model
                  ? canvasEdit.error || translate('components.canvas.node.touch.edit.touch.edit.content.dock.bca08862')
                  : !sourceResourceId || !sourceVersion
                    ? translate('components.canvas.node.touch.edit.touch.edit.content.dock.cb6fe575')
                    : !edits.length
                      ? translate('components.canvas.node.touch.edit.touch.edit.content.dock.8afb1e5c')
                      : quote.error ||
                        (quote.quote?.matched === false
                            ? translate('components.canvas.node.touch.edit.touch.edit.content.dock.33e56812')
                            : !quote.quote
                              ? translate('components.canvas.node.touch.edit.touch.edit.content.dock.2df3a1a3')
                              : ''))
        : ''
    const submit = async () => {
        if (!canSubmit || submitting || reason) return
        const submittedSession = useUiStore.getState().touchEditSession
        setSubmitting(true)
        try {
            const ok =
                canvasEdit.active && model
                    ? await canvasEdit.submit({
                          modelCode: model.modelCode,
                          funcCode: 'canvas.image.touch_edit',
                          capabilityCode: 'image_edit',
                          imageEdit: {
                              operation: 'TOUCH_EDIT',
                              sourceObjectId: node.id,
                              sourceExpectedVersion: sourceVersion,
                              selections
                          },
                          expectedImageCount: 1,
                          label: translate('components.canvas.node.touch.edit.touch.edit.content.dock.629e5cac'),
                          purpose: node.data.imagePurpose ?? 'generic',
                          prompt: ''
                      })
                    : await onDemoGenerate()
            if (ok && canvasEdit.active) useUiStore.getState().closeTouchEditSession(submittedSession)
        } catch (error: unknown) {
            message.error(
                error instanceof Error
                    ? error.message
                    : translate('components.canvas.node.touch.edit.touch.edit.content.dock.8fbc08e8')
            )
        } finally {
            setSubmitting(false)
        }
    }
    return (
        <>
            {canvasEdit.active && (
                <CanvasDropdownPopover
                    open={modelOpen}
                    onOpenChange={setModelOpen}
                    placement="top"
                    ariaLabel={translate('components.canvas.node.touch.edit.touch.edit.content.dock.6c282879')}
                    activeKey={model?.modelCode || ''}
                    items={selection.models.map((item) => ({
                        key: item.modelCode,
                        label: item.modelName
                    }))}
                    onSelect={setModelCode}
                    trigger={
                        <StudioComposerChip
                            label={
                                model?.modelName ||
                                translate('components.canvas.node.touch.edit.touch.edit.content.dock.47eb1006')
                            }
                            active={modelOpen}
                        />
                    }
                />
            )}
            <StudioCreditSendButton
                credits={canvasEdit.active ? (quotedCredits ?? 0) : 16}
                isFree={canvasEdit.active && quote.quote?.isFree === true}
                authoritative={canvasEdit.active && quotedCredits != null}
                pendingQuote={canvasEdit.active && quotedCredits == null}
                estimateLoading={canvasEdit.active && quote.loading}
                estimateError={
                    quote.error ||
                    (canvasEdit.active && quote.quote?.matched === false
                        ? translate('components.canvas.node.touch.edit.touch.edit.content.dock.33e56812')
                        : '')
                }
                quoteStatus={canvasEdit.active ? quote.status : undefined}

                hasContent={canSubmit}
                mode="agent"
                loading={busy || submitting}
                disabled={!canSubmit || busy || submitting || Boolean(reason)}
                disabledReason={reason || ''}
                className="touch-edit-content__generate"
                onSend={() => {
                    void submit()
                }}
            />
        </>
    )
}
