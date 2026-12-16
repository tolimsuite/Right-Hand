'use client'

import {useTranslation} from '@/locales'
import {Slider} from 'antd'
import {useRef, useState} from 'react'
import type {AudioClientContract, AudioSchema} from '@/types/audio-model'
import {
    audioConstraints,
    audioDefault,
    audioFieldContract,
    audioSchema,
    audioSchemaType,
    audioSet
} from '@/utils/audio-model-contract'
import type {ParameterConstraint} from '@/utils/model-parameter-constraints'
import {
    type AudioSettingGroup,
    audioSettingLabel,
    projectAudioSettingGroups,
    projectAudioSettingSlice
} from '@/utils/studio/audio-setting-groups'
import {CanvasDropdownPopover as StudioCanvasDropdownPopover} from '@/components/canvas/chrome/canvas-dropdown-menu'
import {CanvasTooltip as StudioCanvasTooltip} from '@/components/canvas/chrome/canvas-tooltip'
import './studio-audio-capability-styles'

export function StudioAudioCapabilityFields({
    contract,
    value,
    errors,
    onChange,
    onUpload,
    disabled
}: {
    contract: AudioClientContract
    value: Record<string, unknown>
    errors: Record<string, string>
    onChange: (next: Record<string, unknown>) => void
    onUpload: (path: string, file: File) => Promise<void>
    disabled?: boolean
}) {
    const translate = useTranslation()
    const constraints = audioConstraints(contract, value)
    const groups = projectAudioSettingGroups(contract, value, constraints)
    return (
        <div
            className="studio-audio-capability nodrag nopan"
            role="group"
            aria-label={translate('components.studio.composer.studio.audio.capability.panel.d2c98d0e')}
            onWheel={(event) => event.stopPropagation()}
        >
            {groups.map((group) => (
                <SettingGroup
                    key={group.path}
                    {...{
                        contract,
                        group,
                        value,
                        errors,
                        constraints,
                        onChange,
                        onUpload,
                        disabled
                    }}
                />
            ))}
            {!!contract.minimumBillableSeconds && (
                <p className="studio-audio-capability__hint">
                    {translate('components.studio.composer.studio.audio.capability.panel.b93994b2', {
                        p0: contract.minimumBillableSeconds ?? ''
                    })}
                </p>
            )}
        </div>
    )
}

function SettingGroup({
    contract,
    group,
    value,
    errors,
    constraints,
    onChange,
    onUpload,
    disabled
}: {
    contract: AudioClientContract
    group: AudioSettingGroup
    value: Record<string, unknown>
    errors: Record<string, string>
    constraints: Map<string, ParameterConstraint>
    onChange: (next: Record<string, unknown>) => void
    onUpload: (path: string, file: File) => Promise<void>
    disabled?: boolean
}) {
    const translate = useTranslation()
    const write = (next: unknown) => onChange(audioSet(value, group.path, next))
    const error = errors[group.path]
    const showTitle = !/^\d+$/.test(group.path.split('.').at(-1) ?? '')
    const title = (
        <h4>
            {group.title}
            {group.required ? ' *' : ''}
        </h4>
    )
    if (group.kind === 'segments' || group.kind === 'switch') {
        const options =
            group.kind === 'switch'
                ? [
                      {
                          value: true,
                          label: translate('components.studio.composer.studio.audio.capability.panel.2f4bc44b')
                      },
                      {
                          value: false,
                          label: translate('components.studio.composer.studio.audio.capability.panel.5d549bfd')
                      }
                  ]
                : (group.options ?? [])
        return (
            <section
                className="studio-params-panel__group studio-params-panel__group--segmented"
                data-audio-field={group.path}
            >
                {showTitle ? title : null}
                <div>
                    {options.map((option) => {
                        const selected = group.value === option.value
                        return (
                            <button
                                type="button"
                                key={String(option.value)}
                                aria-pressed={selected}
                                className={selected ? 'is-active' : ''}
                                disabled={disabled}
                                onClick={() => write(option.value)}
                            >
                                {option.label}
                            </button>
                        )
                    })}
                </div>
                {error && (
                    <p role="alert" className="studio-audio-capability__error">
                        {error}
                    </p>
                )}
            </section>
        )
    }
    if (group.kind === 'number' || group.kind === 'text') {
        const name = group.path.split('.').at(-1) ?? group.path
        const range =
            group.schema.minimum != null || group.schema.maximum != null
                ? [group.schema.minimum, group.schema.maximum].filter((item) => item != null).join('–')
                : ''
        return (
            <section
                className="studio-params-panel__group studio-params-panel__group--stack"
                data-audio-field={group.path}
            >
                {showTitle ? title : null}
                <div>
                    {group.kind === 'number' ? (
                        <input
                            type="number"
                            inputMode="decimal"
                            aria-label={group.title}
                            value={group.value == null ? '' : String(group.value)}
                            min={group.schema.minimum}
                            max={group.schema.maximum}
                            step={audioSchemaType(group.schema) === 'integer' ? 1 : 'any'}
                            disabled={disabled}
                            placeholder={range}
                            aria-invalid={!!error}
                            onChange={(event) =>
                                write(event.target.value === '' ? undefined : Number(event.target.value))
                            }
                        />
                    ) : (
                        <textarea
                            aria-label={group.title}
                            rows={['lyrics', 'prompt', 'text'].includes(name) ? 3 : 2}
                            value={group.value == null ? '' : String(group.value)}
                            maxLength={group.schema.maxLength}
                            disabled={disabled}
                            placeholder={
                                group.required
                                    ? translate('components.studio.composer.studio.audio.capability.panel.ee468a13')
                                    : ''
                            }
                            aria-invalid={!!error}
                            onChange={(event) => write(event.target.value || undefined)}
                        />
                    )}
                </div>
                {error && (
                    <p role="alert" className="studio-audio-capability__error">
                        {error}
                    </p>
                )}
            </section>
        )
    }
    if (group.kind === 'slider') {
        const min = group.minimum ?? 0
        const max = group.maximum ?? min
        const neutral = typeof group.schema.default === 'number' ? group.schema.default : min <= 0 && max >= 0 ? 0 : min
        const current = typeof group.value === 'number' ? group.value : neutral
        const semitone = /(?:^|\.)pitch(?:_rate)?$/.test(group.path)
        return (
            <section
                className="studio-params-panel__group studio-params-panel__group--stack"
                data-audio-field={group.path}
            >
                <h4>
                    {group.title} · {current}
                    {semitone ? translate('components.studio.composer.studio.audio.capability.panel.b853a0d1') : ''}
                    {group.required ? ' *' : ''}
                </h4>
                <div>
                    <Slider
                        min={min}
                        max={max}
                        step={audioSchemaType(group.schema) === 'integer' ? 1 : 0.1}
                        value={current}
                        disabled={disabled}
                        onChange={(next) => write(next)}
                    />
                </div>
                {error && (
                    <p role="alert" className="studio-audio-capability__error">
                        {error}
                    </p>
                )}
            </section>
        )
    }
    if (group.kind === 'menu') {
        const current = group.options?.find((option) => option.value === group.value)
        return (
            <section
                className="studio-params-panel__group studio-params-panel__group--stack"
                data-audio-field={group.path}
            >
                {showTitle ? title : null}
                <div>
                    <StudioCanvasDropdownPopover
                        nodePlacement
                        ariaLabel={group.title}
                        activeKey={String(group.value ?? '')}
                        items={(group.options ?? []).map((option) => ({
                            key: String(option.value),
                            label: option.label
                        }))}
                        onSelect={(key) => write(group.options?.find((option) => String(option.value) === key)?.value)}
                        trigger={
                            <button type="button" disabled={disabled}>
                                {current?.label ??
                                    translate('components.studio.composer.studio.audio.capability.panel.fef740f5')}
                            </button>
                        }
                    />
                </div>
                {error && (
                    <p role="alert" className="studio-audio-capability__error">
                        {error}
                    </p>
                )}
            </section>
        )
    }
    if (group.kind === 'list') {
        const items = Array.isArray(group.value) ? group.value : []
        const itemSchema = group.schema.items ?? {type: 'string'}
        return (
            <section
                className="studio-params-panel__group studio-params-panel__group--stack"
                data-audio-field={group.path}
            >
                {showTitle ? title : null}
                <div className="studio-audio-settings__entries">
                    {items.map((_, index) => (
                        <div key={index} className="studio-audio-settings__entry">
                            {projectAudioSettingSlice(
                                contract,
                                value,
                                itemSchema,
                                `${group.path}.${index}`,
                                constraints
                            ).map((child) => (
                                <SettingGroup
                                    key={child.path}
                                    {...{
                                        contract,
                                        value,
                                        errors,
                                        constraints,
                                        onChange,
                                        onUpload,
                                        disabled
                                    }}
                                    group={child}
                                />
                            ))}
                            <button
                                type="button"
                                disabled={disabled}
                                onClick={() =>
                                    write(
                                        items.filter((__, position) => position !== index).length
                                            ? items.filter((__, position) => position !== index)
                                            : undefined
                                    )
                                }
                            >
                                {translate('components.studio.composer.studio.audio.capability.panel.cde7cc12')}
                            </button>
                        </div>
                    ))}
                    <button
                        type="button"
                        disabled={disabled || items.length >= (group.schema.maxItems ?? 100)}
                        onClick={() => write([...items, audioDefault(itemSchema, contract.schema)])}
                    >
                        {translate('components.studio.composer.studio.audio.capability.panel.d6596101')}
                    </button>
                </div>
                {error && (
                    <p role="alert" className="studio-audio-capability__error">
                        {error}
                    </p>
                )}
            </section>
        )
    }
    return (
        <AudioField
            contract={contract}
            schema={group.schema}
            path={group.path}
            value={group.value}
            required={group.required}
            errors={errors}
            constraints={constraints}
            onChange={write}
            onUpload={onUpload}
            disabled={disabled}
        />
    )
}

function AudioField({
    contract,
    schema: raw,
    path,
    value,
    required,
    errors,
    constraints,
    onChange,
    onUpload,
    disabled,
    depth = 0
}: {
    contract: AudioClientContract
    schema: AudioSchema
    path: string
    value: unknown
    required: boolean
    errors: Record<string, string>
    onChange: (value: unknown) => void
    constraints: Map<string, ParameterConstraint>
    onUpload: (path: string, file: File) => Promise<void>
    disabled?: boolean
    depth?: number
}) {
    const translate = useTranslation()
    const [uploading, setUploading] = useState(false)
    const [uploadError, setUploadError] = useState('')
    const [chosenBranch, setChosenBranch] = useState<{value: unknown; index: number} | null>(null)
    const inputRef = useRef<HTMLInputElement>(null)
    const baseSchema = audioSchema(raw, contract.schema)
    const constraint = constraints.get(`options.${path}`)
    const schema = constraint?.choices
        ? {
              ...baseSchema,
              enum: constraint.choices.filter((option) => !baseSchema.enum || baseSchema.enum.includes(option))
          }
        : baseSchema
    if (depth > 12 || contract.managedFields.includes(path) || contract.promptPath === path) return null
    if (constraint?.forbidden && value == null) return null
    required ||= constraint?.required === true
    const name = path.split('.').at(-1) ?? path
    const label = audioSettingLabel(name, schema)
    const file = audioFieldContract(contract, path)
    const referenceChoices = contract.sharedChoices[path.replace(/\.\d+(?=\.|$)/g, '.*')]
    const type = audioSchemaType(schema)
    const options = schema.enum ?? contract.sharedChoices[name]
    const alternative = schema.oneOf ?? schema.anyOf
    const inferredBranch =
        alternative?.findIndex((candidate) => {
            const item = audioSchema(candidate, contract.schema)
            const kind = audioSchemaType(item)
            if (kind === 'object')
                return (
                    value != null &&
                    typeof value === 'object' &&
                    !Array.isArray(value) &&
                    (item.required ?? []).every((key) => Object.hasOwn(value, key)) &&
                    Object.entries(item.properties ?? {}).every(
                        ([key, field]) => field.const == null || (value as Record<string, unknown>)[key] === field.const
                    )
                )
            if (kind === 'array') return Array.isArray(value)
            return typeof value === (kind === 'integer' ? 'number' : kind) && (!item.enum || item.enum.includes(value))
        }) ?? -1
    const branchIndex = chosenBranch && chosenBranch.value === value ? chosenBranch.index : Math.max(0, inferredBranch)
    const id = `audio-param-${path.replaceAll('.', '-')}`
    const error = uploadError || errors[path]
    const update = (next: unknown) => {
        setUploadError('')
        onChange(next)
    }
    const disabledField = disabled || uploading
    const upload = async (selected: File) => {
        setUploading(true)
        setUploadError('')
        try {
            if (!file) throw new Error(translate('components.studio.composer.studio.audio.capability.panel.074b8960'))
            const extension = selected.name.split('.').at(-1)?.toLowerCase()
            if (file.formats?.length && !file.formats.includes(extension ?? ''))
                throw new Error(
                    translate('components.studio.composer.studio.audio.capability.panel.09431f4a', {
                        p0: file.formats.join(translate('components.shared.bac0ba03')) ?? ''
                    })
                )
            if (file.maxFileSizeMb != null && selected.size > file.maxFileSizeMb * 1024 * 1024)
                throw new Error(
                    translate('components.studio.composer.studio.audio.capability.panel.51627c3d', {
                        p0: file.maxFileSizeMb ?? ''
                    })
                )
            await onUpload(path, selected)
        } catch (reason) {
            setUploadError(
                reason instanceof Error
                    ? reason.message
                    : translate('components.studio.composer.studio.audio.capability.panel.2f7c980b')
            )
        } finally {
            setUploading(false)
        }
    }
    if (name.endsWith('_data') || name.endsWith('_base64')) return null
    if (name === 'segments' && type === 'string') {
        let segments: unknown[] = []
        try {
            segments = value ? JSON.parse(String(value)) : []
        } catch {}
        const segmentSchema: AudioSchema = {
            type: 'array',
            maxItems: 30,
            items: {
                type: 'object',
                required: ['start', 'prompt'],
                properties: {
                    start: {type: 'number', minimum: 0},
                    prompt: {type: 'string', minLength: 1, maxLength: 200},
                    label: {
                        type: 'string',
                        enum: ['intro', 'verse', 'pre-chorus', 'chorus', 'bridge', 'break', 'silence', 'outro', 'none']
                    }
                }
            }
        }
        return (
            <AudioField
                {...{contract, path, required, errors, constraints, onUpload, disabled, depth}}
                schema={segmentSchema}
                value={segments}
                onChange={(next) => update(Array.isArray(next) && next.length ? JSON.stringify(next) : undefined)}
            />
        )
    }
    return (
        <section
            className={`studio-audio-capability__field${options?.length || type === 'boolean' || type === 'number' || type === 'integer' ? ' is-inline' : ''}${type === 'object' || type === 'array' ? ' is-structured' : ''}`}
            data-audio-field={path}
        >
            <div className="studio-audio-capability__label">
                <StudioCanvasTooltip title={schema.description || label}>
                    <label htmlFor={id}>
                        {label}
                        {required ? ' *' : ''}
                    </label>
                </StudioCanvasTooltip>
            </div>
            {file ? (
                <div className="studio-audio-capability__file">
                    {file.mediaType === 'AUDIO' && !path.startsWith('reference_audio.') ? (
                        <span id={id} className="studio-audio-capability__attachment-status">
                            {value
                                ? translate('components.studio.composer.studio.audio.capability.panel.08bcd7e9')
                                : translate('components.studio.composer.studio.audio.capability.panel.dfe7461c')}
                        </span>
                    ) : (
                        <>
                            <button
                                type="button"
                                id={id}
                                onClick={() => inputRef.current?.click()}
                                disabled={disabledField}
                            >
                                {uploading
                                    ? translate('components.studio.composer.studio.audio.capability.panel.a70f5169')
                                    : value
                                      ? translate('components.studio.composer.studio.audio.capability.panel.1165b4e9')
                                      : translate('components.studio.composer.studio.audio.capability.panel.7b7d02fe')}
                            </button>
                            <input
                                ref={inputRef}
                                type="file"
                                hidden
                                accept={
                                    file.formats?.map((format) => `.${format}`).join(',') ??
                                    `${file.mediaType.toLowerCase()}/*`
                                }
                                onChange={(event) => {
                                    const selected = event.target.files?.[0]
                                    event.target.value = ''
                                    if (selected) void upload(selected)
                                }}
                            />
                            {value != null && (
                                <span>
                                    {translate('components.studio.composer.studio.audio.capability.panel.ea14c1c1')}
                                </span>
                            )}
                        </>
                    )}
                    {!!referenceChoices?.length && (
                        <StudioCanvasDropdownPopover
                            nodePlacement
                            ariaLabel={translate('components.studio.composer.studio.audio.capability.panel.2a2a54af')}
                            activeKey={String(value ?? '')}
                            items={referenceChoices.map((key) => ({
                                key,
                                label: key.split('://').at(-1) || key
                            }))}
                            onSelect={onChange}
                            trigger={
                                <button type="button" disabled={disabledField}>
                                    {typeof value === 'string' && referenceChoices.includes(value)
                                        ? value.split('://').at(-1)
                                        : translate(
                                              'components.studio.composer.studio.audio.capability.panel.a4c813f1'
                                          )}
                                </button>
                            }
                        />
                    )}
                    <small>
                        {file.formats?.join(' / ')}
                        {file.maxFileSizeMb ? ` · ≤${file.maxFileSizeMb} MB` : ''}
                        {file.minDurationSeconds
                            ? translate('components.studio.composer.studio.audio.capability.panel.283faf55', {
                                  p0: file.minDurationSeconds ?? ''
                              })
                            : ''}
                        {file.maxDurationSeconds
                            ? translate('components.studio.composer.studio.audio.capability.panel.99128da6', {
                                  p0: file.maxDurationSeconds ?? ''
                              })
                            : ''}
                        {file.clipDurationSeconds
                            ? translate('components.studio.composer.studio.audio.capability.panel.c4f33bda', {
                                  p0: file.clipDurationSeconds ?? ''
                              })
                            : ''}
                    </small>
                </div>
            ) : alternative?.length ? (
                <>
                    <StudioCanvasDropdownPopover
                        nodePlacement
                        ariaLabel={label}
                        activeKey={String(branchIndex)}
                        items={alternative.map((option, index) => ({
                            key: String(index),
                            label:
                                option.title ??
                                translate('components.studio.composer.studio.audio.capability.panel.5ea5e7dd', {
                                    p0: label,
                                    p1: index + 1
                                })
                        }))}
                        onSelect={(key) => {
                            const index = Number(key)
                            const next = audioDefault(alternative[index], contract.schema)
                            setChosenBranch({value: next, index})
                            update(next)
                        }}
                        trigger={
                            <button type="button" id={id} disabled={disabledField}>
                                {alternative[branchIndex]?.title ??
                                    translate('components.studio.composer.studio.audio.capability.panel.e95a0894', {
                                        p0: branchIndex + 1
                                    })}
                            </button>
                        }
                    />
                    <AudioField
                        {...{
                            contract,
                            path,
                            value,
                            required,
                            errors,
                            constraints,
                            onChange: update,
                            onUpload,
                            disabled,
                            depth: depth + 1
                        }}
                        schema={alternative[branchIndex] ?? alternative[0]}
                    />
                </>
            ) : type === 'object' ? (
                <div className="studio-audio-capability__nested">
                    {Object.entries(schema.properties ?? {}).map(([key, child]) => (
                        <AudioField
                            key={key}
                            contract={contract}
                            schema={child}
                            path={`${path}.${key}`}
                            value={(value as Record<string, unknown> | undefined)?.[key]}
                            required={schema.required?.includes(key) ?? false}
                            errors={errors}
                            constraints={constraints}
                            onChange={(next) => update(audioSet((value ?? {}) as Record<string, unknown>, key, next))}
                            onUpload={onUpload}
                            disabled={disabledField}
                            depth={depth + 1}
                        />
                    ))}
                </div>
            ) : type === 'array' ? (
                <div className="studio-audio-capability__nested">
                    {(Array.isArray(value) ? value : []).map((item, index) => (
                        <div key={index} className="studio-audio-capability__item">
                            <AudioField
                                {...{
                                    contract,
                                    required: true,
                                    errors,
                                    constraints,
                                    onUpload,
                                    disabled: disabledField,
                                    depth: depth + 1
                                }}
                                schema={schema.items ?? {type: 'string'}}
                                path={`${path}.${index}`}
                                value={item}
                                onChange={(next) =>
                                    update(
                                        (value as unknown[]).map((old, position) => (position === index ? next : old))
                                    )
                                }
                            />
                            <button
                                type="button"
                                disabled={disabledField}
                                aria-label={translate(
                                    'components.studio.composer.studio.audio.capability.panel.3499ff54',
                                    {
                                        p0: label,
                                        p1: index + 1
                                    }
                                )}
                                onClick={() => update((value as unknown[]).filter((_, position) => position !== index))}
                            >
                                {translate('components.studio.composer.studio.audio.capability.panel.cde7cc12')}
                            </button>
                        </div>
                    ))}
                    <button
                        type="button"
                        disabled={
                            disabledField || (Array.isArray(value) ? value.length : 0) >= (schema.maxItems ?? 100)
                        }
                        onClick={() =>
                            update([
                                ...(Array.isArray(value) ? value : []),
                                audioDefault(schema.items ?? {type: 'string'}, contract.schema)
                            ])
                        }
                    >
                        {translate('components.studio.composer.studio.audio.capability.panel.92642904', {
                            p0: label ?? ''
                        })}
                    </button>
                </div>
            ) : options?.length && options.length <= 6 ? (
                <div className="studio-audio-capability__segments" role="group" aria-label={label}>
                    {options.map((item, index) => (
                        <button
                            type="button"
                            key={String(item)}
                            id={index === 0 ? id : undefined}
                            disabled={disabledField}
                            aria-pressed={value === item}
                            onClick={() => update(item)}
                        >
                            {contract.choiceLabels?.[name]?.[String(item)] ?? String(item)}
                        </button>
                    ))}
                </div>
            ) : options?.length ? (
                <StudioCanvasDropdownPopover
                    nodePlacement
                    ariaLabel={label}
                    activeKey={String(value ?? '')}
                    items={options.map((item) => ({
                        key: String(item),
                        label: contract.choiceLabels?.[name]?.[String(item)] ?? String(item)
                    }))}
                    onSelect={(key) => update(options.find((item) => String(item) === key))}
                    trigger={
                        <button type="button" id={id} disabled={disabledField}>
                            {value == null
                                ? translate('components.studio.composer.studio.audio.capability.panel.fef740f5')
                                : (contract.choiceLabels?.[name]?.[String(value)] ?? String(value))}
                        </button>
                    }
                />
            ) : type === 'boolean' ? (
                <button
                    type="button"
                    role="switch"
                    id={id}
                    aria-checked={value === true}
                    disabled={disabledField}
                    onClick={() => update(value !== true)}
                >
                    {value === true
                        ? translate('components.studio.composer.studio.audio.capability.panel.2f4bc44b')
                        : translate('components.studio.composer.studio.audio.capability.panel.5d549bfd')}
                </button>
            ) : type === 'number' || type === 'integer' ? (
                <input
                    id={id}
                    type="number"
                    inputMode="decimal"
                    value={value == null ? '' : String(value)}
                    min={schema.minimum}
                    max={schema.maximum}
                    step={type === 'integer' ? 1 : 'any'}
                    disabled={disabledField}
                    aria-invalid={!!error}
                    aria-describedby={error ? `${id}-error` : undefined}
                    onChange={(event) => update(event.target.value === '' ? undefined : Number(event.target.value))}
                />
            ) : (
                <textarea
                    id={id}
                    rows={['lyrics', 'prompt', 'text'].includes(name) ? 3 : 1}
                    value={value == null ? '' : String(value)}
                    maxLength={schema.maxLength}
                    disabled={disabledField}
                    aria-invalid={!!error}
                    aria-describedby={error ? `${id}-error` : undefined}
                    onChange={(event) => update(event.target.value || undefined)}
                    placeholder={
                        required ? translate('components.studio.composer.studio.audio.capability.panel.ee468a13') : ''
                    }
                />
            )}
            {error && (
                <p id={`${id}-error`} role="alert" className="studio-audio-capability__error">
                    {error}
                </p>
            )}
        </section>
    )
}
