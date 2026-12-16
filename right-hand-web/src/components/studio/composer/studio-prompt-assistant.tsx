'use client'

import {useTranslation} from '@/locales'
import {useEffect, useLayoutEffect, useRef, useState} from 'react'
import {Button, message, Modal} from 'antd'
import {BulbOutlined, CheckOutlined, CopyOutlined, LoadingOutlined} from '@ant-design/icons'
import {StudioChromeIcon} from '@/components/studio/theme/studio-chrome-icon'
import {CanvasTooltip as StudioCanvasTooltip} from '@/components/canvas/chrome/canvas-tooltip'
import {useModels as useStudioModels} from '@/hooks/studio/use-catalog'
import {useCanvasQuote} from '@/hooks/studio/use-canvas-quote'
import {useCanvasGatewayIdentity} from '@/hooks/studio/use-canvas-gateway-identity'
import {useUiStore as useStudioUiStore} from '@/stores/canvas/ui'
import {userGenerationQuote} from '@/utils/business/generation'
import {promptOptimizationRequest, streamPromptOptimization} from '@/utils/studio/prompt-optimization'
import {pickComposerDefaultModel as pickStudioComposerDefaultModel} from '@/utils/studio/composer-default-model'
import {billingQuoteCreditsForDisplay} from '@/utils/billing-quote-display'
import {StudioModelPicker} from './studio-model-picker'
import {StudioCreditSendButton} from './studio-credit-send-button'
import './studio-prompt-assistant-styles'

type Props = {
    prompt: string
    nodeId?: string
    mediaKind?: 'image' | 'video' | 'text'
    onApply: (value: string) => void
}

export function StudioPromptAssistant(props: Props) {
    const scope = useStudioUiStore((state) => state.scopeKey)
    const {identity} = useCanvasGatewayIdentity()
    return <PromptAssistantEntry key={JSON.stringify([scope, identity, props.nodeId])} {...props} />
}

function PromptAssistantEntry(props: Props) {
    const translate = useTranslation()
    const [open, setOpen] = useState(false)
    return (
        <>
            <StudioCanvasTooltip title={translate('components.studio.composer.studio.prompt.assistant.5ae9dbdc')}>
                <button
                    type="button"
                    className="studio-composer__assistant"
                    aria-label={translate('components.studio.composer.studio.prompt.assistant.e2482d89')}
                    onClick={() => setOpen(true)}
                >
                    <StudioChromeIcon name="idea" fallback={<BulbOutlined />} />
                </button>
            </StudioCanvasTooltip>
            {open ? <PromptAssistantDialog {...props} onClose={() => setOpen(false)} /> : null}
        </>
    )
}

function PromptAssistantDialog({prompt, mediaKind = 'image', onApply, onClose}: Props & {onClose: () => void}) {
    const translate = useTranslation()
    const [input, setInput] = useState(prompt)
    const [submitted, setSubmitted] = useState('')
    const [modelCode, setModelCode] = useState('')
    const [preview, setPreview] = useState('')
    const [result, setResult] = useState('')
    const [error, setError] = useState('')
    const [loading, setLoading] = useState(false)
    const [sourcePrompt] = useState(prompt)
    const active = useRef<AbortController | null>(null)
    const alive = useRef(true)
    const inputRef = useRef<HTMLTextAreaElement>(null)
    const models = useStudioModels('text', {enabled: true, canvas: true})
    const selectedModel = modelCode
        ? models.data.find((item) => item.modelCode === modelCode)
        : pickStudioComposerDefaultModel(models.data, [models.defaultModelCode])
    const request =
        selectedModel && input.trim() ? promptOptimizationRequest(selectedModel.modelCode, input, mediaKind) : null
    const quote = useCanvasQuote('prompt-optimization', request, (body, signal) =>
        userGenerationQuote('text', body, signal)
    )
    const disabledReason = loading
        ? translate('components.studio.composer.studio.prompt.assistant.4cfa1b3c')
        : models.loading
          ? translate('components.studio.composer.studio.prompt.assistant.dbe68c82')
          : models.error ||
            (!selectedModel
                ? translate('components.studio.composer.studio.prompt.assistant.5348e1c3')
                : !input.trim()
                  ? translate('components.studio.composer.studio.prompt.assistant.a32dc906')
                  : quote.status !== 'READY'
                    ? quote.error || translate('components.studio.composer.studio.prompt.assistant.2ad7d4fe')
                    : '')

    useEffect(() => {
        alive.current = true
        return () => {
            alive.current = false
            active.current?.abort()
        }
    }, [])

    useLayoutEffect(() => {
        const textarea = inputRef.current
        if (!textarea) return
        textarea.style.height = 'auto'
        textarea.style.height = `${textarea.scrollHeight}px`
    }, [input])

    const close = () => {
        alive.current = false
        active.current?.abort()
        onClose()
    }
    const optimize = async () => {
        if (active.current || disabledReason || !request) return
        const controller = new AbortController()
        active.current = controller
        const submittedInput = input
        setSubmitted(submittedInput)
        setInput('')
        setLoading(true)
        setError('')
        setPreview('')
        setResult('')
        try {
            const output = await streamPromptOptimization(
                {
                    ...request,
                    clientRequestId:
                        globalThis.crypto?.randomUUID?.() ??
                        `prompt-${Date.now()}-${Math.random().toString(16).slice(2)}`
                },
                controller.signal,
                (text) => {
                    if (alive.current && !controller.signal.aborted) setPreview(text)
                }
            )
            if (alive.current && !controller.signal.aborted) {
                setPreview(output)
                setResult(output)
            }
        } catch (reason) {
            if (alive.current && !controller.signal.aborted) {
                setInput(submittedInput)
                setError(
                    reason instanceof Error
                        ? reason.message
                        : translate('components.studio.composer.studio.prompt.assistant.d89f90af')
                )
            }
        } finally {
            if (active.current === controller) active.current = null
            if (alive.current) setLoading(false)
        }
    }
    const apply = () => {
        if (!result || loading || error) return
        if (prompt !== sourcePrompt) {
            message.warning(translate('components.studio.composer.studio.prompt.assistant.a8fbdab5'))
            return
        }
        onApply(result)
        close()
    }
    const copy = async () => {
        try {
            await navigator.clipboard.writeText(result)
            message.success(translate('components.studio.composer.studio.prompt.assistant.104ff867'))
        } catch {
            message.error(translate('components.studio.composer.studio.prompt.assistant.48ea5e54'))
        }
    }

    return (
        <Modal
            open
            title={
                <span className="studio-prompt-assistant__title">
                    <StudioChromeIcon name="idea" fallback={<BulbOutlined />} />{' '}
                    {translate('components.studio.composer.studio.prompt.assistant.5ae9dbdc')}
                </span>
            }
            footer={null}
            width="min(820px, calc(100vw - 32px))"
            centered
            onCancel={close}
            className="studio-prompt-assistant-modal studio-prompt-assistant-modal--canvas"
        >
            <div className="studio-prompt-assistant">
                <div className="studio-prompt-assistant__dialog">
                    {submitted ? (
                        <article className="studio-prompt-message studio-prompt-message--user">
                            <p>{submitted}</p>
                        </article>
                    ) : null}
                    {!submitted ? (
                        <div className="studio-prompt-assistant__empty">
                            <StudioChromeIcon name="idea" fallback={<BulbOutlined />} />
                            <strong>{translate('components.studio.composer.studio.prompt.assistant.de4cdd9d')}</strong>
                            <p>{translate('components.studio.composer.studio.prompt.assistant.71afafd4')}</p>
                        </div>
                    ) : null}
                    {loading && !preview ? (
                        <div className="studio-prompt-assistant__pending" role="status">
                            <LoadingOutlined aria-hidden="true" />{' '}
                            {translate('components.studio.composer.studio.prompt.assistant.e10c71cc')}
                        </div>
                    ) : null}
                    {preview ? (
                        <article className="studio-prompt-message studio-prompt-message--assistant" aria-busy={loading}>
                            <div className="studio-prompt-message__result">{preview}</div>
                            {result && !loading && !error ? (
                                <div className="studio-prompt-message__actions">
                                    <Button icon={<CheckOutlined />} onClick={apply}>
                                        {translate('components.studio.composer.studio.prompt.assistant.428fbdeb')}
                                    </Button>
                                    <Button icon={<CopyOutlined />} onClick={() => void copy()}>
                                        {translate('components.studio.composer.studio.prompt.assistant.16fafb4f')}
                                    </Button>
                                </div>
                            ) : null}
                        </article>
                    ) : null}
                    {error ? <p role="alert">{error}</p> : null}
                </div>
                <div className="studio-prompt-assistant__request">
                    <textarea
                        ref={inputRef}
                        value={input}
                        rows={5}
                        aria-label={translate('components.studio.composer.studio.prompt.assistant.8d1481f3')}
                        placeholder={translate('components.studio.composer.studio.prompt.assistant.99b50889')}
                        disabled={loading}
                        onChange={(event) => {
                            setInput(event.target.value)
                            setResult('')
                            setPreview('')
                            setError('')
                        }}
                        onKeyDown={(event) => {
                            if (!event.nativeEvent.isComposing && event.key === 'Enter' && !event.shiftKey) {
                                event.preventDefault()
                                void optimize()
                            }
                        }}
                    />
                    <div className="studio-prompt-assistant__toolbar">
                        <StudioModelPicker
                            value={selectedModel?.modelCode}
                            mediaKind="text"
                            popupPlacement="topRight"
                            options={models.data}
                            disabled={loading}
                            optionsLoading={models.loading}
                            optionsError={models.error}
                            syncDefaults={false}
                            preserveInvalidSelection
                            ariaLabel={translate('components.studio.composer.studio.prompt.assistant.8bb9eca0')}
                            onChange={(value) => {
                                if (active.current) return
                                setModelCode(value)
                                setError('')
                                setResult('')
                                setPreview('')
                            }}
                        />
                        <StudioCreditSendButton
                            credits={billingQuoteCreditsForDisplay(quote.quote) ?? 0}
                            isFree={quote.quote?.isFree === true}
                            authoritative={quote.status === 'READY'}
                            estimateLoading={quote.loading}
                            estimateError={quote.error}
                            quoteStatus={quote.status}
                            hasContent={Boolean(input.trim())}
                            mode="agent"
                            loading={loading}
                            disabled={Boolean(disabledReason)}
                            disabledReason={disabledReason}
                            className="studio-prompt-assistant__send"
                            onSend={() => void optimize()}
                        />
                    </div>
                </div>
            </div>
        </Modal>
    )
}
