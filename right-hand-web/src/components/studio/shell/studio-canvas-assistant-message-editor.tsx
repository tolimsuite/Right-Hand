'use client'

import {useTranslation} from '@/locales'
import {useEffect, useId, useMemo, useRef, useState} from 'react'
import {DownOutlined, FileTextOutlined, PictureOutlined, SoundOutlined, VideoCameraOutlined} from '@ant-design/icons'
import type {CanvasNode as StudioCanvasNode} from '@/types'
import {CanvasPopover as StudioCanvasPopover} from '@/components/canvas/chrome/canvas-popover'
import {
    type CanvasDropdownItem as StudioCanvasDropdownItem,
    CanvasDropdownMenu as StudioCanvasDropdownMenu
} from '@/components/canvas/chrome/canvas-dropdown-menu'
import {CanvasCollapse as StudioCanvasCollapse} from '@/components/canvas/chrome/canvas-collapse'
import {useCanvasAssistantModels} from '@/hooks/studio/use-canvas-assistant-models'
import {getComposerPopupContainer as getStudioComposerPopupContainer} from '@/utils/studio/composer-popup-container'
import type {StudioMentionState} from '@/utils/studio/mention'
import {detectStudioMention, removeStudioMentionToken} from '@/utils/studio/mention'
import type {AssistantMode, AssistantModelSelection, AssistantModule} from '@/types/assistant-api'
import {shouldPlayCanvasAgentTypewriter} from '@/utils/studio/canvas-agent-typewriter'
import {useCanvasAgentTypewriter} from './use-canvas-agent-typewriter'
import {type CanvasSkillItem, studioSkillSlashQuery} from '@/utils/studio/canvas-skill-catalog'
import {StudioIconGlyph} from '@/components/studio/theme/studio-icon-glyph'
import {CanvasTooltip as StudioCanvasTooltip} from '@/components/canvas/chrome/canvas-tooltip'

type InlineCommand = StudioMentionState & {kind: 'node' | 'skill'; source: string}
export type CanvasAssistantSkillCommands = {
    items: CanvasSkillItem[]
    favorites: string[]
    loading: boolean
    error: string
    reload: () => Promise<void>
    onSelect: (code: string) => void
    search: (keyword: string, scope?: 'OFFICIAL' | 'OWNED' | 'FAVORITES') => Promise<void>
    hasMore: boolean
    loadMore: () => Promise<void>
    locked: boolean
}
type ReferenceGroup = 'nodes' | 'models' | 'skills'
const COLLAPSE_THRESHOLD = 6

const PROMPT_KEYS = {
    UNIVERSAL: [
        'components.studio.shell.studio.canvas.assistant.message.editor.4e506545',
        'components.studio.shell.studio.canvas.assistant.message.editor.e3552b84',
        'components.studio.shell.studio.canvas.assistant.message.editor.e4ef8510'
    ],
    CRAFT: [
        'components.studio.shell.studio.canvas.assistant.message.editor.45135358',
        'components.studio.shell.studio.canvas.assistant.message.editor.75a131e8',
        'components.studio.shell.studio.canvas.assistant.message.editor.27086a70'
    ],
    ADAPT: [
        'components.studio.shell.studio.canvas.assistant.message.editor.1116ff1b',
        'components.studio.shell.studio.canvas.assistant.message.editor.986e5a01',
        'components.studio.shell.studio.canvas.assistant.message.editor.412810fb'
    ]
} as const

export function StudioCanvasAssistantMessageEditor({
    id,
    value,
    disabled,
    active = false,
    idle = false,
    placeholder,
    onChange,
    onSubmit,
    nodes,
    onReference,
    unavailable,
    introDone = true,
    reducedMotion = true,
    moduleCode = 'UNIVERSAL',
    mode = 'CRAFT',
    skillCommands,
    modelCommands
}: {
    id: string
    value: string
    disabled: boolean
    placeholder: string
    onChange: (value: string) => void
    onSubmit: () => void
    active?: boolean
    idle?: boolean
    introDone?: boolean
    reducedMotion?: boolean
    moduleCode?: AssistantModule
    mode?: AssistantMode
    nodes: StudioCanvasNode[]
    onReference: (id: string) => boolean
    unavailable: (node: StudioCanvasNode) => string | undefined
    skillCommands?: CanvasAssistantSkillCommands
    modelCommands?: {enabled: boolean; locked: boolean; onSelect: (model: AssistantModelSelection) => void}
}) {
    const translate = useTranslation()
    const input = useRef<HTMLTextAreaElement>(null),
        menu = useRef<HTMLDivElement>(null)
    const menuId = useId(),
        dismissed = useRef<{value: string; caret: number} | null>(null)
    const [command, setCommand] = useState<InlineCommand | null>(null)
    const [activeIndex, setActiveIndex] = useState(0)
    const [focused, setFocused] = useState(false)
    const [expanded, setExpanded] = useState<Partial<Record<ReferenceGroup, boolean>>>({})
    const [skillScope, setSkillScope] = useState<'OFFICIAL' | 'OWNED'>('OFFICIAL')
    const typewriterActive = shouldPlayCanvasAgentTypewriter({
        introDone,
        value,
        focused,
        enabled: idle && !disabled && !active,
        reducedMotion
    })
    const prompts = useMemo(
        () => PROMPT_KEYS[moduleCode === 'UNIVERSAL' ? 'UNIVERSAL' : mode].map((key) => translate(key)),
        [moduleCode, mode, translate]
    )
    const typewriterText = useCanvasAgentTypewriter(typewriterActive, prompts)
    const detectCommand = (text: string, caret: number): InlineCommand | null => {
        const mention = detectStudioMention(text, caret)
        if (mention) return {...mention, kind: 'node', source: text}
        const slash = moduleCode === 'UNIVERSAL' && skillCommands ? studioSkillSlashQuery(text, caret) : null
        return slash ? {...slash, kind: 'skill', source: text} : null
    }
    const updateCommand = (target: HTMLTextAreaElement) => {
        if (dismissed.current?.value === target.value && dismissed.current.caret === target.selectionStart) return
        dismissed.current = null
        const next =
            target.selectionStart === target.selectionEnd ? detectCommand(target.value, target.selectionStart) : null
        if (next && (!command || next.kind !== command.kind || next.start !== command.start)) {
            setExpanded({})
            setSkillScope('OFFICIAL')
        }
        if (next?.kind !== command?.kind || next?.start !== command?.start || next?.query !== command?.query)
            setActiveIndex(0)
        setCommand(next)
    }
    const dismiss = (restoreFocus = false) => {
        const target = input.current
        if (target) dismissed.current = {value: target.value, caret: target.selectionStart}
        setCommand(null)
        if (restoreFocus && target) target.focus({preventScroll: true})
    }
    const currentCommand =
        command?.source === value && (command.kind === 'node' || (moduleCode === 'UNIVERSAL' && skillCommands))
            ? command
            : null
    const [lastCommand, setLastCommand] = useState<InlineCommand | null>(null)
    if (currentCommand && currentCommand !== lastCommand) setLastCommand(currentCommand)
    const popupCommand = currentCommand || lastCommand
    const query = popupCommand?.query.toLocaleLowerCase() || ''
    const commandOpen = !disabled && Boolean(currentCommand)
    const mentionsOpen = commandOpen && currentCommand?.kind === 'node'
    const imageModels = useCanvasAssistantModels('image', Boolean(mentionsOpen && modelCommands?.enabled))
    const videoModels = useCanvasAssistantModels('video', Boolean(mentionsOpen && modelCommands?.enabled))
    const searchSkills = skillCommands?.search
    useEffect(() => {
        if (!commandOpen || !searchSkills || moduleCode !== 'UNIVERSAL') return
        const timer = window.setTimeout(
            () => {
                void searchSkills(query, skillScope)
            },
            query ? 200 : 0
        )
        return () => window.clearTimeout(timer)
    }, [commandOpen, query, searchSkills, skillScope, moduleCode])
    const items: StudioCanvasDropdownItem[] = nodes
        .filter(
            (node) =>
                !query ||
                String(node.data.title || node.data.label || '')
                    .toLocaleLowerCase()
                    .includes(query)
        )
        .map((node) => {
            const reason = unavailable(node)
            const image =
                node.data.kind === 'image' &&
                typeof node.data.mediaUrl === 'string' &&
                /^https?:\/\//.test(node.data.mediaUrl)
                    ? node.data.mediaUrl
                    : undefined
            return {
                key: `node:${node.id}`,
                label: String(
                    node.data.title ||
                        node.data.label ||
                        translate('components.studio.shell.studio.canvas.assistant.message.editor.be96c6a3')
                ),
                disabled: Boolean(reason),
                disabledHint: reason,
                icon: image ? (
                    <img src={image} alt="" loading="lazy" referrerPolicy="no-referrer" />
                ) : node.data.kind === 'image' ? (
                    <PictureOutlined />
                ) : node.data.kind === 'video' ? (
                    <VideoCameraOutlined />
                ) : ['voice', 'audio', 'music'].includes(node.data.kind || '') ? (
                    <SoundOutlined />
                ) : (
                    <FileTextOutlined />
                )
            }
        })
    const skillItems =
        moduleCode === 'UNIVERSAL'
            ? (skillCommands?.items || []).filter(
                  (item) =>
                      item.available &&
                      (popupCommand?.kind === 'skill' || item.code) &&
                      (!query || `${item.name} ${item.code} ${item.description}`.toLocaleLowerCase().includes(query))
              )
            : []
    const skillChoices: StudioCanvasDropdownItem[] = skillItems.map((item) => ({
        key: `skill:${item.code}`,
        label: item.name,
        icon: <StudioIconGlyph name="skill" />,
        disabled: skillCommands?.locked,
        disabledHint: translate('components.studio.shell.studio.canvas.assistant.message.editor.f17ddfa3')
    }))
    const modelSelections = [
        ...imageModels.data.map((model) => ({
            modelType: 'image' as const,
            modelCode: model.modelCode,
            modelName: model.modelName,
            providerName: model.providerName || undefined
        })),
        ...videoModels.data.map((model) => ({
            modelType: 'video' as const,
            modelCode: model.modelCode,
            modelName: model.modelName,
            providerName: model.providerName || undefined
        }))
    ]
    const modelChoices: StudioCanvasDropdownItem[] = modelSelections
        .filter(
            (model) =>
                !query ||
                `${model.modelName} ${model.modelCode} ${model.providerName || ''}`.toLocaleLowerCase().includes(query)
        )
        .map((model) => ({
            key: `model:${model.modelType}:${model.modelCode}`,
            label: model.modelName,
            description: translate('components.studio.shell.studio.canvas.assistant.message.editor.475e8654', {
                p0:
                    model.modelType === 'image'
                        ? translate('components.studio.shell.studio.canvas.assistant.message.editor.1f7ddfb7')
                        : translate('components.studio.shell.studio.canvas.assistant.message.editor.f0387568'),
                p1: model.providerName || model.modelCode
            }),
            icon: model.modelType === 'image' ? <PictureOutlined /> : <VideoCameraOutlined />,
            disabled: modelCommands?.locked,
            disabledHint: translate('components.studio.shell.studio.canvas.assistant.message.editor.b95b2266')
        }))
    const groups: {
        key: ReferenceGroup
        label: string
        items: StudioCanvasDropdownItem[]
        empty: string
        loading?: boolean
    }[] = [
        {
            key: 'nodes',
            label: translate('components.studio.shell.studio.canvas.assistant.message.editor.89061bf1'),
            items,
            empty: translate('components.studio.shell.studio.canvas.assistant.message.editor.58c3036f')
        },
        {
            key: 'models',
            label: translate('components.studio.shell.studio.canvas.assistant.message.editor.17775bee'),
            items: modelChoices,
            loading: imageModels.loading || videoModels.loading,
            empty: !modelCommands?.enabled
                ? translate('components.studio.shell.studio.canvas.assistant.message.editor.7f2a54f1')
                : imageModels.loading || videoModels.loading
                  ? translate('components.studio.shell.studio.canvas.assistant.message.editor.38c69365')
                  : translate('components.studio.shell.studio.canvas.assistant.message.editor.87770d8b')
        },
        {
            key: 'skills',
            label: translate('components.shared.bddaf3a9'),
            items: skillChoices,
            loading: skillCommands?.loading,
            empty:
                moduleCode !== 'UNIVERSAL'
                    ? translate('components.studio.shell.studio.canvas.assistant.message.editor.2896e760')
                    : skillCommands?.loading
                      ? translate('components.studio.shell.studio.canvas.assistant.message.editor.73a5b33b')
                      : translate('components.studio.shell.studio.canvas.assistant.message.editor.ade192bf')
        }
    ]
    const groupOpen = (group: (typeof groups)[number]) =>
        expanded[group.key] ?? (Boolean(query) || (!group.loading && group.items.length <= COLLAPSE_THRESHOLD))
    const choices =
        popupCommand?.kind === 'skill' ? skillChoices : groups.flatMap((group) => (groupOpen(group) ? group.items : []))
    const usable = choices.filter((item) => !item.disabled)
    const activeChoice = usable[Math.min(activeIndex, Math.max(0, usable.length - 1))]
    const select = (key: string) => {
        const target = input.current
        if (disabled || !target || target.selectionStart !== target.selectionEnd || !currentCommand) return
        const current = detectCommand(target.value, target.selectionStart)
        if (
            !current ||
            current.kind !== currentCommand.kind ||
            current.start !== currentCommand.start ||
            current.query !== currentCommand.query
        )
            return
        if (!usable.some((item) => item.key === key)) return
        if (key.startsWith('node:')) {
            if (!onReference(key.slice(5))) return
        } else if (key.startsWith('model:')) {
            const selected = modelSelections.find((model) => `model:${model.modelType}:${model.modelCode}` === key)
            if (!selected || !modelCommands?.enabled || modelCommands.locked) return
            modelCommands.onSelect(selected)
        } else {
            const selected = skillItems.find((item) => `skill:${item.code}` === key)
            if (!selected || !skillCommands || skillCommands.locked) return
            skillCommands.onSelect(selected.code)
        }
        const next = removeStudioMentionToken(target.value, current)
        onChange(next)
        dismiss()
        requestAnimationFrame(() => {
            if (input.current === target && !target.disabled) {
                target.focus({preventScroll: true})
                target.setSelectionRange(current.start, current.start)
            }
        })
    }
    useEffect(() => {
        if (!commandOpen) return
        menu.current?.querySelector('.is-active')?.scrollIntoView?.({block: 'nearest'})
    }, [commandOpen, activeChoice?.key])
    return (
        <div className={`canvas-assistant-message-editor${typewriterActive ? ' is-typewriting' : ''}`}>
            <StudioCanvasPopover
                fresh
                open={!disabled && Boolean(currentCommand)}
                onOpenChange={(open) => {
                    if (!open) dismiss()
                }}
                placement="topLeft"
                arrow={false}
                trigger="click"
                getPopupContainer={getStudioComposerPopupContainer}
                align={{overflow: {adjustX: true, adjustY: true, shiftX: true, shiftY: true}}}
                classNames={{
                    root: 'studio-composer-popover studio-composer-popover--canvas studio-canvas-dropdown-popover'
                }}
                content={
                    <div
                        ref={menu}
                        id={menuId}
                        inert={!commandOpen}
                        aria-hidden={!commandOpen}
                        className={`canvas-assistant-mention-picker${popupCommand?.kind === 'skill' ? ' canvas-assistant-skill-command' : ''}`}
                        onKeyDown={(event) => {
                            if (event.key === 'Escape') {
                                event.preventDefault()
                                event.stopPropagation()
                                dismiss(true)
                                return
                            }
                            if (!['ArrowDown', 'ArrowUp', 'Home', 'End'].includes(event.key)) return
                            const buttons = Array.from(
                                menu.current?.querySelectorAll<HTMLButtonElement>('button:not(:disabled)') || []
                            ).filter((button) => !button.closest('[inert]'))
                            if (!buttons.length) return
                            event.preventDefault()
                            const current = buttons.indexOf(document.activeElement as HTMLButtonElement)
                            buttons[
                                event.key === 'Home'
                                    ? 0
                                    : event.key === 'End'
                                      ? buttons.length - 1
                                      : (current + (event.key === 'ArrowUp' ? -1 : 1) + buttons.length) % buttons.length
                            ]?.focus()
                        }}
                        onMouseDown={(event) => event.preventDefault()}
                    >
                        {popupCommand?.kind === 'skill' ? (
                            <>
                                <div className="canvas-assistant-mention-picker__heading">
                                    <span>{translate('components.shared.bddaf3a9')}</span>
                                    <small>
                                        {query
                                            ? `/${query}`
                                            : translate(
                                                  'components.studio.shell.studio.canvas.assistant.message.editor.41153851'
                                              )}
                                    </small>
                                </div>
                                <StudioCanvasDropdownMenu
                                    items={skillChoices}
                                    activeKey={activeChoice?.key}
                                    onSelect={select}
                                    ariaLabel={translate(
                                        'components.studio.shell.studio.canvas.assistant.message.editor.34dfcd2e'
                                    )}
                                />
                                {!skillChoices.length ? (
                                    <p role="status">
                                        {skillCommands?.loading
                                            ? translate(
                                                  'components.studio.shell.studio.canvas.assistant.message.editor.73a5b33b'
                                              )
                                            : translate(
                                                  'components.studio.shell.studio.canvas.assistant.message.editor.ade192bf'
                                              )}
                                    </p>
                                ) : null}
                            </>
                        ) : (
                            groups.map((group) => (
                                <section key={group.key}>
                                    <button
                                        type="button"
                                        className="canvas-assistant-reference-heading"
                                        aria-expanded={groupOpen(group)}
                                        aria-controls={`${menuId}-${group.key}`}
                                        onClick={() => {
                                            setExpanded((previous) => ({
                                                ...previous,
                                                [group.key]: !groupOpen(group)
                                            }))
                                            setActiveIndex(0)
                                        }}
                                    >
                                        <span>
                                            {group.label}
                                            <small>{group.loading ? '…' : group.items.length}</small>
                                        </span>
                                        <DownOutlined className={groupOpen(group) ? 'is-expanded' : ''} />
                                    </button>
                                    <StudioCanvasCollapse id={`${menuId}-${group.key}`} open={groupOpen(group)}>
                                        {group.items.length ? (
                                            <StudioCanvasDropdownMenu
                                                items={group.items}
                                                activeKey={activeChoice?.key}
                                                onSelect={select}
                                                ariaLabel={translate(
                                                    'components.studio.shell.studio.canvas.assistant.message.editor.5dec48f9',
                                                    {p0: group.label ?? ''}
                                                )}
                                            />
                                        ) : (
                                            <p role="status">{group.empty}</p>
                                        )}
                                        {group.key === 'models' && (imageModels.error || videoModels.error) ? (
                                            <button
                                                type="button"
                                                className="canvas-assistant-skill-command__retry"
                                                onClick={() => {
                                                    imageModels.reload()
                                                    videoModels.reload()
                                                }}
                                            >
                                                {translate(
                                                    'components.studio.shell.studio.canvas.assistant.message.editor.0449f4fb'
                                                )}
                                            </button>
                                        ) : null}
                                    </StudioCanvasCollapse>
                                </section>
                            ))
                        )}
                        {moduleCode === 'UNIVERSAL' ? (
                            <div className="canvas-assistant-reference-skills">
                                <div
                                    role="group"
                                    aria-label={translate(
                                        'components.studio.shell.studio.canvas.assistant.message.editor.a760b1b8'
                                    )}
                                >
                                    {(['OFFICIAL', 'OWNED'] as const).map((scope) => (
                                        <button
                                            key={scope}
                                            type="button"
                                            aria-pressed={skillScope === scope}
                                            onClick={() => {
                                                setSkillScope(scope)
                                                setExpanded((previous) => ({...previous, skills: true}))
                                                setActiveIndex(0)
                                            }}
                                        >
                                            {scope === 'OFFICIAL'
                                                ? translate(
                                                      'components.studio.shell.studio.canvas.assistant.message.editor.b25d58ff'
                                                  )
                                                : translate(
                                                      'components.studio.shell.studio.canvas.assistant.message.editor.30eb2844'
                                                  )}
                                        </button>
                                    ))}
                                </div>
                                {skillCommands?.hasMore ? (
                                    <button
                                        type="button"
                                        disabled={skillCommands.loading}
                                        onClick={() => {
                                            setExpanded((previous) => ({...previous, skills: true}))
                                            void skillCommands.loadMore()
                                        }}
                                    >
                                        {skillCommands.loading
                                            ? translate(
                                                  'components.studio.shell.studio.canvas.assistant.message.editor.0b2de7b9'
                                              )
                                            : translate(
                                                  'components.studio.shell.studio.canvas.assistant.message.editor.38e2d066'
                                              )}
                                    </button>
                                ) : null}
                                {skillCommands?.error ? (
                                    <StudioCanvasTooltip title={skillCommands.error}>
                                        <button
                                            type="button"
                                            onClick={() => {
                                                void skillCommands.reload()
                                            }}
                                        >
                                            {translate(
                                                'components.studio.shell.studio.canvas.assistant.message.editor.751cbe85'
                                            )}
                                        </button>
                                    </StudioCanvasTooltip>
                                ) : null}
                            </div>
                        ) : null}
                    </div>
                }
            >
                <span className="canvas-assistant-mention-anchor" aria-hidden />
            </StudioCanvasPopover>
            <textarea
                ref={input}
                id={id}
                value={value}
                disabled={disabled}
                placeholder={placeholder}
                maxLength={100000}
                rows={2}
                className="assistant-field"
                aria-haspopup="menu"
                aria-controls={commandOpen ? menuId : undefined}
                onFocus={(event) => {
                    setFocused(true)
                    updateCommand(event.target)
                }}
                onBlur={() => setFocused(false)}
                onChange={(event) => {
                    onChange(event.target.value)
                    updateCommand(event.target)
                }}
                onSelect={(event) => {
                    if (document.activeElement === event.currentTarget) updateCommand(event.currentTarget)
                }}
                onKeyDown={(event) => {
                    if (event.nativeEvent.isComposing) return
                    if (currentCommand && event.key === 'Escape') {
                        event.preventDefault()
                        event.stopPropagation()
                        dismiss()
                        return
                    }
                    if (currentCommand && ['ArrowDown', 'ArrowUp'].includes(event.key)) {
                        event.preventDefault()
                        if (usable.length)
                            setActiveIndex(
                                (index) => (index + (event.key === 'ArrowUp' ? -1 : 1) + usable.length) % usable.length
                            )
                        else
                            menu.current
                                ?.querySelector<HTMLButtonElement>('.canvas-assistant-reference-heading')
                                ?.focus()
                        return
                    }
                    if (currentCommand && event.key === 'Tab') {
                        dismiss()
                        return
                    }
                    if (event.key === 'Enter' && !event.shiftKey) {
                        event.preventDefault()
                        if (!currentCommand) onSubmit()
                        else if (activeChoice) select(activeChoice.key)
                    }
                }}
            />
            {typewriterActive ? (
                <span className="canvas-agent-composer__typewriter" aria-hidden="true">
                    {typewriterText}
                    <i />
                </span>
            ) : null}
        </div>
    )
}
