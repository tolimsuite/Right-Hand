'use client'

import {useTranslation} from '@/locales'
import {LoadingOutlined, PaperClipOutlined} from '@ant-design/icons'
import {useRef} from 'react'
import type {AudioClientContract} from '@/types/audio-model'
import {CanvasTooltip as StudioCanvasTooltip} from '@/components/canvas/chrome/canvas-tooltip'
import {CanvasDropdownPopover as StudioCanvasDropdownPopover} from '@/components/canvas/chrome/canvas-dropdown-menu'
import {
    type StudioAudioUploadTarget,
    studioAudioUploadTargets,
    validateStudioAudioAttachment
} from '@/utils/studio/audio-input'

export function StudioAudioAttachmentButton({
    contract,
    value,
    disabledReason,
    uploading,
    onUpload,
    onError
}: {
    contract?: AudioClientContract | null
    value: Record<string, unknown>
    disabledReason?: string
    uploading: boolean
    onUpload: (path: string, file: File) => Promise<void>
    onError: (error: string) => void
}) {
    const translate = useTranslation()
    const input = useRef<HTMLInputElement>(null),
        selected = useRef<StudioAudioUploadTarget | null>(null)
    const targets = contract ? studioAudioUploadTargets(contract, value) : []
    const reason = uploading
        ? translate('components.studio.composer.studio.audio.attachment.button.e2331178')
        : disabledReason ||
          (!targets.length ? translate('components.studio.composer.studio.audio.attachment.button.9c43e4dd') : '')
    const menu = targets.length > 1 || targets.some((target) => target.rule.mediaType !== 'AUDIO')
    const choose = (target: StudioAudioUploadTarget) => {
        selected.current = target
        if (input.current) {
            input.current.accept =
                target.rule.formats?.map((format) => `.${format.replace(/^\./, '')}`).join(',') ||
                (target.rule.mediaType === 'IMAGE'
                    ? 'image/*'
                    : target.rule.mediaType === 'VIDEO'
                      ? 'video/*'
                      : 'audio/*')
            input.current.click()
        }
    }
    const trigger = (
        <StudioCanvasTooltip
            title={
                reason ||
                (menu
                    ? translate('components.studio.composer.studio.audio.attachment.button.e98ca377')
                    : translate('components.studio.composer.studio.audio.attachment.button.5f075d0e'))
            }
        >
            <button
                type="button"
                className="studio-composer__expand studio-audio-attachment-button"
                aria-label={translate('components.studio.composer.studio.audio.attachment.button.7b7d02fe')}
                disabled={!!reason}
                onClick={!menu && targets.length === 1 ? () => choose(targets[0]) : undefined}
            >
                {uploading ? <LoadingOutlined spin /> : <PaperClipOutlined />}
            </button>
        </StudioCanvasTooltip>
    )
    return (
        <>
            {menu && !reason ? (
                <StudioCanvasDropdownPopover
                    nodePlacement
                    ariaLabel={translate('components.studio.composer.studio.audio.attachment.button.20597e58')}
                    items={targets.map((target) => ({
                        key: target.path,
                        label: target.label
                    }))}
                    onSelect={(path) => {
                        const target = targets.find((item) => item.path === path)
                        if (target) choose(target)
                    }}
                    trigger={trigger}
                />
            ) : (
                trigger
            )}
            <input
                ref={input}
                type="file"
                hidden
                onChange={(event) => {
                    const file = event.target.files?.[0],
                        target = selected.current
                    event.target.value = ''
                    if (!file || !target || reason) return
                    onError('')
                    try {
                        validateStudioAudioAttachment(file, target.rule)
                        void onUpload(target.path, file).catch((cause) =>
                            onError(
                                cause instanceof Error
                                    ? cause.message
                                    : translate('components.studio.composer.studio.audio.attachment.button.2f7c980b')
                            )
                        )
                    } catch (cause) {
                        onError(
                            cause instanceof Error
                                ? cause.message
                                : translate('components.studio.composer.studio.audio.attachment.button.c6de9b07')
                        )
                    }
                }}
            />
        </>
    )
}
