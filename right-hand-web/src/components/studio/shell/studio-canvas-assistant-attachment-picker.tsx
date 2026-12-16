'use client'

import {useTranslation} from '@/locales'
import {type ComponentProps, type Ref, useImperativeHandle, useRef, useState} from 'react'
import {message} from 'antd'
import {PlusOutlined} from '@ant-design/icons'
import {StudioIconGlyph} from '@/components/studio/theme/studio-icon-glyph'
import {ImportScriptModal} from '@/components/steps/import-script-modal'
import {CanvasDropdownPopover as StudioCanvasDropdownPopover} from '@/components/canvas/chrome/canvas-dropdown-menu'
import {CanvasTooltip as StudioCanvasTooltip} from '@/components/canvas/chrome/canvas-tooltip'
import {getComposerPopupContainer as getStudioComposerPopupContainer} from '@/utils/studio/composer-popup-container'
import {apiErrorMessage} from '@/utils/api-error'
import type {CanvasAssistantAttachment} from '@/utils/canvas/canvas-assistant-attachment'

export interface StudioCanvasAssistantAttachmentPickerHandle {
    openLocal: () => void
    openLibrary: () => void
    openDocuments: () => void
}

export function StudioCanvasAssistantAttachmentPicker({
    disabled,
    onAdd,
    currentAssets,
    onOpenDocuments,
    ref
}: {
    disabled: boolean
    onAdd: (items: CanvasAssistantAttachment[]) => boolean | Promise<boolean>
    currentAssets: NonNullable<ComponentProps<typeof ImportScriptModal>['currentProjectAssets']>
    onOpenDocuments?: () => void
    ref?: Ref<StudioCanvasAssistantAttachmentPickerHandle>
}) {
    const translate = useTranslation()
    const input = useRef<HTMLInputElement>(null)
    const [menuOpen, setMenuOpen] = useState(false)
    const [libraryOpen, setLibraryOpen] = useState(false)
    const local = () => {
        if (!disabled) {
            setLibraryOpen(false)
            input.current?.click()
        }
    }
    const library = () => {
        if (!disabled) setLibraryOpen(true)
    }
    const documents = () => {
        if (disabled) return
        if (!onOpenDocuments) {
            void message.warning(
                translate('components.studio.shell.studio.canvas.assistant.attachment.picker.c86f4ee8')
            )
            return
        }
        setMenuOpen(false)
        setLibraryOpen(false)
        onOpenDocuments()
    }
    const add = async (items: CanvasAssistantAttachment[]) => {
        if (disabled || !items.length) return false
        try {
            return await onAdd(items)
        } catch (cause) {
            void message.error(
                apiErrorMessage(
                    cause,
                    translate('components.studio.shell.studio.canvas.assistant.attachment.picker.9cbd4efa')
                )
            )
            return false
        }
    }
    useImperativeHandle(ref, () => ({openLocal: local, openLibrary: library, openDocuments: documents}))
    return (
        <>
            <input
                ref={input}
                type="file"
                multiple
                accept=".txt,.md,.docx,.pdf,image/*,video/*"
                className="sr-only"
                aria-label={translate('components.studio.shell.studio.canvas.assistant.attachment.picker.010e5e1a')}
                disabled={disabled}
                onChange={(event) => {
                    const files = Array.from(event.target.files || [])
                    event.target.value = ''
                    void add(files)
                }}
            />
            <StudioCanvasDropdownPopover
                open={menuOpen}
                onOpenChange={setMenuOpen}
                placement="topLeft"
                ariaLabel={translate('components.studio.shell.studio.canvas.assistant.attachment.picker.c9ce48de')}
                getPopupContainer={getStudioComposerPopupContainer}
                items={[
                    {
                        key: 'local',
                        label: translate('components.studio.shell.studio.canvas.assistant.attachment.picker.d4c70a95'),
                        icon: <StudioIconGlyph name="upload" />
                    },
                    {
                        key: 'library',
                        label: translate('components.studio.shell.studio.canvas.assistant.attachment.picker.75f89ad6'),
                        icon: <StudioIconGlyph name="library" />
                    },
                    ...(onOpenDocuments
                        ? [
                              {
                                  key: 'document',
                                  label: translate(
                                      'components.studio.shell.studio.canvas.assistant.attachment.picker.fdab75b3'
                                  ),
                                  icon: <StudioIconGlyph name="outline" />
                              }
                          ]
                        : [])
                ]}
                onSelect={(key) => {
                    if (key === 'local') local()
                    else if (key === 'document') documents()
                    else if (key === 'library') library()
                }}
                trigger={
                    <StudioCanvasTooltip
                        title={
                            disabled
                                ? translate(
                                      'components.studio.shell.studio.canvas.assistant.attachment.picker.411b556b'
                                  )
                                : translate(
                                      'components.studio.shell.studio.canvas.assistant.attachment.picker.c9ce48de'
                                  )
                        }
                    >
                        <button
                            type="button"
                            className="canvas-agent-attachment-trigger"
                            aria-label={translate(
                                'components.studio.shell.studio.canvas.assistant.attachment.picker.c9ce48de'
                            )}
                            aria-haspopup="menu"
                            aria-expanded={menuOpen}
                            disabled={disabled}
                        >
                            <PlusOutlined />
                        </button>
                    </StudioCanvasTooltip>
                }
            />
            <ImportScriptModal
                key={currentAssets.projectId}
                open={libraryOpen}
                title={translate('components.studio.shell.studio.canvas.assistant.attachment.picker.c9ce48de')}
                multiple
                acceptAssetType="mixed"
                currentProjectAssets={currentAssets}
                onOpenChange={setLibraryOpen}
                onLocalFileSelect={local}
                onImportMultiple={add}
            />
        </>
    )
}
