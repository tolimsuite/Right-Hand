'use client'

import {useTranslation} from '@/locales'
import {useState} from 'react'
import {StudioIconGlyph} from '@/components/studio/theme/studio-icon-glyph'
import {StudioModelTypeTabs} from '@/components/studio/composer/studio-model-type-tabs'
import {CloseOutlined, PictureOutlined, ToolOutlined, VideoCameraOutlined} from '@ant-design/icons'
import type {AssistantModelSelection} from '@/types/assistant-api'
import {useCanvasAssistantModels} from '@/hooks/studio/use-canvas-assistant-models'
import {CanvasPopover as StudioCanvasPopover} from '@/components/canvas/chrome/canvas-popover'
import {CANVAS_DROPDOWN_POPOVER_CLASS as STUDIO_CANVAS_DROPDOWN_POPOVER_CLASS} from '@/components/canvas/chrome/canvas-dropdown-menu'
import {StudioModelMenuOption} from '@/components/studio/composer/studio-model-menu-option'
import {StudioModelMenuState} from '@/components/studio/composer/studio-model-menu-state'
import {StudioComposerChip} from '@/components/studio/composer/studio-composer-chip'
import {getComposerPopupContainer as getStudioComposerPopupContainer} from '@/utils/studio/composer-popup-container'

const MODEL_TYPE_KEYS = [
    {value: 'image', labelKey: 'components.studio.shell.studio.canvas.assistant.models.1f7ddfb7'},
    {value: 'video', labelKey: 'components.studio.shell.studio.canvas.assistant.models.f0387568'}
] as const

export function StudioCanvasAssistantModels({
    selected,
    disabled,
    onChange
}: {
    selected: AssistantModelSelection[]
    disabled: boolean
    onChange: (models: AssistantModelSelection[]) => void
}) {
    const translate = useTranslation()
    const [open, setOpen] = useState(false)
    const [kind, setKind] = useState<'image' | 'video'>('image')
    const [search, setSearch] = useState('')
    const imageCatalog = useCanvasAssistantModels('image', true)
    const videoCatalog = useCanvasAssistantModels('video', true)
    const catalog = kind === 'image' ? imageCatalog : videoCatalog
    const query = search.trim().toLocaleLowerCase()
    const options = catalog.data.filter((item) =>
        [item.modelName, item.modelCode, item.providerName].some((value) => value?.toLocaleLowerCase().includes(query))
    )
    const active = selected.find((model) => model.modelType === kind)?.modelCode
    const modelTypes = MODEL_TYPE_KEYS.map((item) => ({value: item.value, label: translate(item.labelKey)}))
    return (
        <StudioCanvasPopover
            open={open && !disabled}
            onOpenChange={(value) => {
                if (!disabled) setOpen(value)
            }}
            trigger="click"
            placement="topLeft"
            arrow={false}
            autoAdjustOverflow
            align={{
                htmlRegion: 'visible',
                overflow: {adjustX: true, adjustY: true, shiftX: true, shiftY: true}
            }}
            classNames={{root: STUDIO_CANVAS_DROPDOWN_POPOVER_CLASS}}
            getPopupContainer={getStudioComposerPopupContainer}
            content={
                <div
                    className="studio-model-menu studio-model-menu--tabbed"
                    role="dialog"
                    aria-label={translate('components.studio.shell.studio.canvas.assistant.models.bc314793')}
                >
                    <StudioModelTypeTabs
                        options={modelTypes}
                        value={kind}
                        onChange={(type) => {
                            setKind(type)
                            setSearch('')
                        }}
                    />
                    <div className="studio-model-menu__filters">
                        <input
                            aria-label={translate('components.studio.shell.studio.canvas.assistant.models.672ccb3f')}
                            placeholder={translate('components.studio.shell.studio.canvas.assistant.models.672ccb3f')}
                            value={search}
                            onChange={(event) => setSearch(event.target.value)}
                        />
                        <button type="button" disabled={catalog.loading} onClick={catalog.reload}>
                            {translate('components.studio.shell.studio.canvas.assistant.models.6da6187b')}
                        </button>
                    </div>
                    <StudioModelMenuState
                        loading={catalog.loading}
                        error={catalog.error}
                        hasModels={Boolean(catalog.data.length)}
                        hasMatches={Boolean(options.length)}
                    />
                    <div
                        className="studio-model-menu__list canvas-popover-scroll"
                        role="listbox"
                        aria-busy={catalog.loading}
                        aria-label={
                            kind === 'image'
                                ? translate('components.studio.shell.studio.canvas.assistant.models.6f921b54')
                                : translate('components.studio.shell.studio.canvas.assistant.models.6ddfa2af')
                        }
                    >
                        {options.map((item) => (
                            <StudioModelMenuOption
                                key={item.modelCode}
                                item={item}
                                selected={active === item.modelCode}
                                onSelect={() => {
                                    onChange([
                                        ...selected.filter((model) => model.modelType !== kind),
                                        {
                                            modelType: kind,
                                            modelCode: item.modelCode,
                                            modelName: item.modelName,
                                            providerName: item.providerName || undefined
                                        }
                                    ])
                                    setOpen(false)
                                }}
                            />
                        ))}
                    </div>
                </div>
            }
        >
            <StudioComposerChip
                label={translate('components.studio.shell.studio.canvas.assistant.models.17775bee')}
                icon={<StudioIconGlyph name="model" />}
                className="canvas-agent-tool-select is-icon-only"
                arrow={false}
                disabled={disabled}
                active={open}
                aria-label={translate('components.studio.shell.studio.canvas.assistant.models.bc314793')}
                aria-haspopup="dialog"
                aria-expanded={open && !disabled}
            />
        </StudioCanvasPopover>
    )
}

export function StudioCanvasAssistantChoices({
    models,
    skill,
    disabled,
    onRemoveModel,
    onRemoveSkill
}: {
    models: AssistantModelSelection[]
    skill?: {code: string; name: string}
    disabled: boolean
    onRemoveModel: (type: 'image' | 'video') => void
    onRemoveSkill: () => void
}) {
    const translate = useTranslation()
    if (!models.length && !skill) return null
    return (
        <ul
            className="canvas-assistant-choice-chips"
            aria-label={translate('components.studio.shell.studio.canvas.assistant.models.c76f8a89')}
        >
            {models.map((model) => (
                <li
                    key={model.modelType}
                    title={[model.modelName, model.providerName]
                        .filter(Boolean)
                        .join(translate('components.shared.bac0ba03'))}
                >
                    {model.modelType === 'image' ? (
                        <PictureOutlined aria-hidden />
                    ) : (
                        <VideoCameraOutlined aria-hidden />
                    )}
                    <span>{model.modelName}</span>
                    <button
                        type="button"
                        disabled={disabled}
                        aria-label={translate('components.studio.shell.studio.canvas.assistant.models.400314f0', {
                            p0:
                                (model.modelType === 'image'
                                    ? translate('components.studio.shell.studio.canvas.assistant.models.1f7ddfb7')
                                    : translate('components.studio.shell.studio.canvas.assistant.models.f0387568')) ??
                                '',
                            p1: model.modelName ?? ''
                        })}
                        onClick={() => onRemoveModel(model.modelType)}
                    >
                        <CloseOutlined aria-hidden />
                    </button>
                </li>
            ))}
            {skill ? (
                <li title={skill.name}>
                    <ToolOutlined aria-hidden />
                    <span>{skill.name}</span>
                    <button
                        type="button"
                        disabled={disabled}
                        aria-label={translate('components.studio.shell.studio.canvas.assistant.models.8cd59fa9', {
                            p0: skill.name ?? ''
                        })}
                        onClick={onRemoveSkill}
                    >
                        <CloseOutlined aria-hidden />
                    </button>
                </li>
            ) : null}
        </ul>
    )
}
