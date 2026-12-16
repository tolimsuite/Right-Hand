'use client'

import {useTranslation} from '@/locales'
import {type ReactNode, useState} from 'react'
import {StudioIconGlyph} from '@/components/studio/theme/studio-icon-glyph'
import type {AssistantMode, AssistantModule} from '@/types/assistant-api'
import {CanvasDropdownPopover as StudioCanvasDropdownPopover} from '@/components/canvas/chrome/canvas-dropdown-menu'
import {CanvasTooltip as StudioCanvasTooltip} from '@/components/canvas/chrome/canvas-tooltip'
import {StudioComposerChip} from '@/components/studio/composer/studio-composer-chip'
import {getComposerPopupContainer as getStudioComposerPopupContainer} from '@/utils/studio/composer-popup-container'
import {StudioCanvasSkillPicker} from './studio-canvas-skill-picker'
import type {useCanvasSkillCatalog} from '@/hooks/studio/use-canvas-skill-catalog'
import '../composer/studio-composer-styles'

export function StudioCanvasAssistantComposerTools({
    moduleCode,
    mode,
    onModuleChange,
    executionPreference,
    onExecutionChange,
    selectedSkillCode,
    onSkillChange,
    skillCatalog,
    defaultModelCode,
    disabled = false,
    skillLocked = false,
    skillPickerOpen,
    onSkillPickerOpenChange,
    modelControl,
    modePending = false,
    modeError = '',
    onModeRetry
}: {
    modelControl?: ReactNode
    modePending?: boolean
    modeError?: string
    onModeRetry?: () => void
    moduleCode: AssistantModule
    mode: AssistantMode
    onModuleChange: (moduleCode: Extract<AssistantModule, 'UNIVERSAL' | 'SCREENWRITER'>, mode: AssistantMode) => void
    executionPreference: 'MANUAL' | 'AUTO'
    onExecutionChange: (value: 'MANUAL' | 'AUTO') => void
    selectedSkillCode: string
    onSkillChange: (code: string) => void
    skillCatalog: ReturnType<typeof useCanvasSkillCatalog>
    defaultModelCode: string
    disabled?: boolean
    skillLocked?: boolean
    skillPickerOpen?: boolean
    onSkillPickerOpenChange?: (open: boolean) => void
}) {
    const translate = useTranslation()
    const [moduleOpen, setModuleOpen] = useState(false)
    const [executionOpen, setExecutionOpen] = useState(false)
    const moduleKey = moduleCode === 'UNIVERSAL' ? 'UNIVERSAL' : mode
    const moduleLabel =
        moduleCode === 'UNIVERSAL'
            ? translate('components.studio.shell.studio.canvas.assistant.composer.tools.b146c368')
            : mode === 'CRAFT'
              ? translate('components.studio.shell.studio.canvas.assistant.composer.tools.6a21431d')
              : translate('components.studio.shell.studio.canvas.assistant.composer.tools.6314686f')
    const auto = executionPreference === 'AUTO'
    return (
        <div className="canvas-agent-composer__tools">
            <StudioCanvasDropdownPopover
                items={[
                    {
                        key: 'UNIVERSAL',
                        label: translate('components.studio.shell.studio.canvas.assistant.composer.tools.b146c368'),
                        icon: <StudioIconGlyph name="assistantUniversal" />
                    },
                    {
                        key: 'CRAFT',
                        label: translate('components.studio.shell.studio.canvas.assistant.composer.tools.6a21431d'),
                        icon: <StudioIconGlyph name="assistantCraft" />
                    },
                    {
                        key: 'ADAPT',
                        label: translate('components.studio.shell.studio.canvas.assistant.composer.tools.6314686f'),
                        icon: <StudioIconGlyph name="assistantAdapt" />
                    }
                ]}
                activeKey={moduleKey}
                onSelect={(key) => {
                    if (!disabled)
                        onModuleChange(
                            key === 'UNIVERSAL' ? 'UNIVERSAL' : 'SCREENWRITER',
                            key === 'ADAPT' ? 'ADAPT' : 'CRAFT'
                        )
                }}
                open={moduleOpen}
                onOpenChange={setModuleOpen}
                placement="topLeft"
                ariaLabel={translate('components.studio.shell.studio.canvas.assistant.composer.tools.eae47e64')}
                getPopupContainer={getStudioComposerPopupContainer}
                trigger={
                    <StudioCanvasTooltip
                        open={moduleOpen ? false : undefined}
                        title={
                            disabled
                                ? translate('components.studio.shell.studio.canvas.assistant.composer.tools.c108da88')
                                : moduleLabel
                        }
                    >
                        <StudioComposerChip
                            disabled={disabled}
                            label={moduleLabel}
                            icon={
                                <StudioIconGlyph
                                    name={
                                        moduleKey === 'UNIVERSAL'
                                            ? 'assistantUniversal'
                                            : moduleKey === 'CRAFT'
                                              ? 'assistantCraft'
                                              : 'assistantAdapt'
                                    }
                                />
                            }
                            className="canvas-agent-tool-select"
                            active={moduleOpen}
                            aria-label={translate(
                                'components.studio.shell.studio.canvas.assistant.composer.tools.00989651',
                                {p0: moduleLabel}
                            )}
                            aria-haspopup="menu"
                            aria-expanded={moduleOpen}
                        />
                    </StudioCanvasTooltip>
                }
            />
            {modelControl}
            {moduleCode === 'UNIVERSAL' ? (
                <StudioCanvasSkillPicker
                    executionReady
                    open={skillPickerOpen}
                    onOpenChange={onSkillPickerOpenChange}
                    disabled={disabled || skillLocked}
                    selectedCode={selectedSkillCode}
                    defaultModelCode={defaultModelCode}
                    catalog={skillCatalog}
                    onSelect={onSkillChange}
                />
            ) : null}
            <StudioCanvasDropdownPopover
                items={[
                    {
                        key: 'MANUAL',
                        label: translate('components.studio.shell.studio.canvas.assistant.composer.tools.5feb4028'),
                        description: translate(
                            'components.studio.shell.studio.canvas.assistant.composer.tools.a6a467eb'
                        ),
                        icon: <StudioIconGlyph name="manual" />
                    },
                    {
                        key: 'AUTO',
                        label: translate('components.studio.shell.studio.canvas.assistant.composer.tools.2e5bbca1'),
                        description: translate(
                            'components.studio.shell.studio.canvas.assistant.composer.tools.f1f1322b'
                        ),
                        icon: <StudioIconGlyph name="auto" />
                    }
                ]}
                activeKey={executionPreference}
                onSelect={(value) => {
                    if (!disabled) onExecutionChange(value as 'MANUAL' | 'AUTO')
                }}
                open={executionOpen && !modePending && !modeError}
                onOpenChange={(value) => {
                    if (modeError) {
                        onModeRetry?.()
                        return
                    }
                    if (!modePending) setExecutionOpen(value)
                }}
                placement="topLeft"
                ariaLabel={translate('components.studio.shell.studio.canvas.assistant.composer.tools.eb64d1b3')}
                getPopupContainer={getStudioComposerPopupContainer}
                trigger={
                    <StudioCanvasTooltip
                        open={executionOpen ? false : undefined}
                        title={
                            modePending
                                ? translate('components.studio.shell.studio.canvas.assistant.composer.tools.80c146dc')
                                : modeError ||
                                  (auto
                                      ? translate(
                                            'components.studio.shell.studio.canvas.assistant.composer.tools.2e5bbca1'
                                        )
                                      : translate(
                                            'components.studio.shell.studio.canvas.assistant.composer.tools.5feb4028'
                                        ))
                        }
                    >
                        <StudioComposerChip
                            disabled={disabled || modePending}
                            label={
                                modePending
                                    ? translate(
                                          'components.studio.shell.studio.canvas.assistant.composer.tools.a8947ae9'
                                      )
                                    : modeError
                                      ? translate(
                                            'components.studio.shell.studio.canvas.assistant.composer.tools.85395d7b'
                                        )
                                      : auto
                                        ? translate(
                                              'components.studio.shell.studio.canvas.assistant.composer.tools.2e5bbca1'
                                          )
                                        : translate(
                                              'components.studio.shell.studio.canvas.assistant.composer.tools.5feb4028'
                                          )
                            }
                            icon={auto ? <StudioIconGlyph name="auto" /> : <StudioIconGlyph name="manual" />}
                            arrow={false}
                            className="canvas-agent-tool-select is-icon-only"
                            active={executionOpen}
                            aria-label={
                                modePending
                                    ? translate(
                                          'components.studio.shell.studio.canvas.assistant.composer.tools.80c146dc'
                                      )
                                    : modeError
                                      ? translate(
                                            'components.studio.shell.studio.canvas.assistant.composer.tools.6f0331d3'
                                        )
                                      : translate(
                                            'components.studio.shell.studio.canvas.assistant.composer.tools.7ddd30da',
                                            {
                                                p0: auto
                                                    ? translate(
                                                          'components.studio.shell.studio.canvas.assistant.composer.tools.2e5bbca1'
                                                      )
                                                    : translate(
                                                          'components.studio.shell.studio.canvas.assistant.composer.tools.5feb4028'
                                                      )
                                            }
                                        )
                            }
                            aria-haspopup="menu"
                            aria-expanded={executionOpen && !modePending && !modeError}
                        />
                    </StudioCanvasTooltip>
                }
            />
        </div>
    )
}
