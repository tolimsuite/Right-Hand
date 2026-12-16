'use client'

import {useTranslation} from '@/locales'
import {ArrowRightOutlined} from '@ant-design/icons'
import {StudioIconGlyph} from '@/components/studio/theme/studio-icon-glyph'
import type {ReactNode} from 'react'
import type {AssistantMode, AssistantModule} from '@/types/assistant-api'
import {CanvasTooltip as StudioCanvasTooltip} from '@/components/canvas/chrome/canvas-tooltip'
import {StudioCanvasEmptyOrbAnchor} from './studio-canvas-empty-orb'
import './studio-canvas-assistant-start-styles'

type StartAction = {
    id: string
    title: string
    description: string
    icon: ReactNode
} & ({kind: 'prompt'; prompt: string} | {kind: 'skill' | 'upload' | 'library'})

type StartActionDefinition =
    | {id: string; kind: 'prompt'; titleKey: string; descriptionKey: string; icon: ReactNode; promptKey: string}
    | {id: string; kind: 'skill' | 'upload' | 'library'; titleKey: string; descriptionKey: string; icon: ReactNode}

type StartDefinition = {
    labelKey: string
    titleKey: string
    descriptionKey: string
    actions: StartActionDefinition[]
}

const START_DEFINITIONS: Record<'UNIVERSAL' | AssistantMode, StartDefinition> = {
    UNIVERSAL: {
        labelKey: 'components.studio.shell.studio.canvas.assistant.start.b146c368',
        titleKey: 'components.studio.shell.studio.canvas.assistant.start.02cef845',
        descriptionKey: 'components.studio.shell.studio.canvas.assistant.start.7650b5af',
        actions: [
            {
                id: 'skill',
                kind: 'skill',
                titleKey: 'components.studio.shell.studio.canvas.assistant.start.686d6de4',
                descriptionKey: 'components.studio.shell.studio.canvas.assistant.start.0219650c',
                icon: <StudioIconGlyph name="skill" />
            },
            {
                id: 'idea',
                kind: 'prompt',
                titleKey: 'components.studio.shell.studio.canvas.assistant.start.f4e33f02',
                descriptionKey: 'components.studio.shell.studio.canvas.assistant.start.6ef2fe25',
                icon: <StudioIconGlyph name="idea" />,
                promptKey: 'components.studio.shell.studio.canvas.assistant.start.db0d1fc1'
            },
            {
                id: 'upload',
                kind: 'upload',
                titleKey: 'components.studio.shell.studio.canvas.assistant.start.9f98f49b',
                descriptionKey: 'components.studio.shell.studio.canvas.assistant.start.841b3f34',
                icon: <StudioIconGlyph name="upload" />
            },
            {
                id: 'summary',
                kind: 'prompt',
                titleKey: 'components.studio.shell.studio.canvas.assistant.start.2269cc33',
                descriptionKey: 'components.studio.shell.studio.canvas.assistant.start.22c43333',
                icon: <StudioIconGlyph name="summary" />,
                promptKey: 'components.studio.shell.studio.canvas.assistant.start.158b2590'
            }
        ]
    },
    CRAFT: {
        labelKey: 'components.studio.shell.studio.canvas.assistant.start.6a21431d',
        titleKey: 'components.studio.shell.studio.canvas.assistant.start.b2a86297',
        descriptionKey: 'components.studio.shell.studio.canvas.assistant.start.eeb8d721',
        actions: [
            {
                id: 'idea',
                kind: 'prompt',
                titleKey: 'components.studio.shell.studio.canvas.assistant.start.c0ecf2c9',
                descriptionKey: 'components.studio.shell.studio.canvas.assistant.start.cdc7f1e7',
                icon: <StudioIconGlyph name="idea" />,
                promptKey: 'components.studio.shell.studio.canvas.assistant.start.43b75b28'
            },
            {
                id: 'outline',
                kind: 'prompt',
                titleKey: 'components.studio.shell.studio.canvas.assistant.start.225a3cec',
                descriptionKey: 'components.studio.shell.studio.canvas.assistant.start.23e0f8b1',
                icon: <StudioIconGlyph name="outline" />,
                promptKey: 'components.studio.shell.studio.canvas.assistant.start.86b3e02f'
            },
            {
                id: 'characters',
                kind: 'prompt',
                titleKey: 'components.studio.shell.studio.canvas.assistant.start.4fda61af',
                descriptionKey: 'components.studio.shell.studio.canvas.assistant.start.dbae3207',
                icon: <StudioIconGlyph name="characters" />,
                promptKey: 'components.studio.shell.studio.canvas.assistant.start.c6a6cffc'
            },
            {
                id: 'scene',
                kind: 'prompt',
                titleKey: 'components.studio.shell.studio.canvas.assistant.start.b914c18e',
                descriptionKey: 'components.studio.shell.studio.canvas.assistant.start.56155efe',
                icon: <StudioIconGlyph name="scene" />,
                promptKey: 'components.studio.shell.studio.canvas.assistant.start.c380c52b'
            }
        ]
    },
    ADAPT: {
        labelKey: 'components.studio.shell.studio.canvas.assistant.start.6314686f',
        titleKey: 'components.studio.shell.studio.canvas.assistant.start.a79576e1',
        descriptionKey: 'components.studio.shell.studio.canvas.assistant.start.de2cb4c3',
        actions: [
            {
                id: 'upload',
                kind: 'upload',
                titleKey: 'components.studio.shell.studio.canvas.assistant.start.9dc941c2',
                descriptionKey: 'components.studio.shell.studio.canvas.assistant.start.b5f4d3ea',
                icon: <StudioIconGlyph name="upload" />
            },
            {
                id: 'library',
                kind: 'library',
                titleKey: 'components.studio.shell.studio.canvas.assistant.start.7b5ab8d1',
                descriptionKey: 'components.studio.shell.studio.canvas.assistant.start.12516ce1',
                icon: <StudioIconGlyph name="library" />
            },
            {
                id: 'polish',
                kind: 'prompt',
                titleKey: 'components.studio.shell.studio.canvas.assistant.start.c4d9697d',
                descriptionKey: 'components.studio.shell.studio.canvas.assistant.start.f124e851',
                icon: <StudioIconGlyph name="polish" />,
                promptKey: 'components.studio.shell.studio.canvas.assistant.start.39b9c3f0'
            },
            {
                id: 'rewrite',
                kind: 'prompt',
                titleKey: 'components.studio.shell.studio.canvas.assistant.start.d26e1807',
                descriptionKey: 'components.studio.shell.studio.canvas.assistant.start.4a943e07',
                icon: <StudioIconGlyph name="rewrite" />,
                promptKey: 'components.studio.shell.studio.canvas.assistant.start.26202f99'
            }
        ]
    }
}

export function StudioCanvasAssistantStart({
    moduleCode,
    mode,
    onPrompt,
    onSkill,
    onUpload,
    onLibrary,
    disabledReason,
    attachmentDisabledReason,
    skillDisabledReason
}: {
    moduleCode: AssistantModule
    mode: AssistantMode
    onPrompt: (prompt: string) => void
    onSkill: () => void
    onUpload: () => void
    onLibrary: () => void
    disabledReason?: string
    attachmentDisabledReason?: string
    skillDisabledReason?: string
}) {
    const translate = useTranslation()
    const key = moduleCode === 'UNIVERSAL' ? moduleCode : mode
    const definition = START_DEFINITIONS[key]
    const label = translate(definition.labelKey)
    const title = translate(definition.titleKey)
    const description = translate(definition.descriptionKey)
    const actions: StartAction[] = definition.actions.map((action) =>
        action.kind === 'prompt'
            ? {
                  id: action.id,
                  kind: action.kind,
                  title: translate(action.titleKey),
                  description: translate(action.descriptionKey),
                  icon: action.icon,
                  prompt: translate(action.promptKey)
              }
            : {
                  id: action.id,
                  kind: action.kind,
                  title: translate(action.titleKey),
                  description: translate(action.descriptionKey),
                  icon: action.icon
              }
    )
    return (
        <section
            className="canvas-assistant-start"
            aria-label={translate('components.studio.shell.studio.canvas.assistant.start.3f93f66b', {p0: label ?? ''})}
        >
            <div className="canvas-assistant-start__intro">
                <StudioCanvasEmptyOrbAnchor />
                <span className="canvas-assistant-start__mode">{label}</span>
                <h2>{title}</h2>
                <p>{description}</p>
            </div>
            <div
                className="canvas-assistant-start__actions"
                aria-label={translate('components.studio.shell.studio.canvas.assistant.start.5f4d30bf')}
            >
                {actions.map((action) => {
                    const reason =
                        disabledReason ||
                        (action.kind === 'skill'
                            ? skillDisabledReason
                            : action.kind === 'upload' || action.kind === 'library'
                              ? attachmentDisabledReason
                              : undefined)
                    const activate = () => {
                        if (reason) return
                        if (action.kind === 'prompt') onPrompt(action.prompt)
                        else if (action.kind === 'skill') onSkill()
                        else if (action.kind === 'upload') onUpload()
                        else onLibrary()
                    }
                    return (
                        <StudioCanvasTooltip
                            key={action.id}
                            title={
                                reason ||
                                (action.kind === 'prompt'
                                    ? translate('components.studio.shell.studio.canvas.assistant.start.8a55af3b', {
                                          p0: action.description
                                      })
                                    : action.description)
                            }
                        >
                            <button
                                type="button"
                                className="canvas-assistant-start__action"
                                disabled={Boolean(reason)}
                                onClick={activate}
                            >
                                <span className="canvas-assistant-start__icon" aria-hidden>
                                    {action.icon}
                                </span>
                                <span className="canvas-assistant-start__copy">{action.title}</span>
                                <ArrowRightOutlined className="canvas-assistant-start__arrow" aria-hidden />
                            </button>
                        </StudioCanvasTooltip>
                    )
                })}
            </div>
        </section>
    )
}
