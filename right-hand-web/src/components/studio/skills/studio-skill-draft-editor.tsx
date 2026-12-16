'use client'

import {useTranslation} from '@/locales'
import {useState} from 'react'
import type {CanvasSkillDraft, CanvasSkillResource} from '@/types/canvas-skill-api'
import type {UserModelListItem} from '@/types/business-api'
import {StudioIconGlyph} from '@/components/studio/theme/studio-icon-glyph'
import {CanvasDropdownPopover as StudioCanvasDropdownPopover} from '@/components/canvas/chrome/canvas-dropdown-menu'
import {CanvasTooltip as StudioCanvasTooltip} from '@/components/canvas/chrome/canvas-tooltip'
import {skillReferencePathValid} from '@/utils/studio/canvas-skill-authoring'

const FILE_KEYS = ['skillMarkdown', 'systemPrompt', 'settings'] as const
type FileKey = (typeof FILE_KEYS)[number]
const FILE_LABELS = {
    skillMarkdown: 'SKILL.md',
    systemPrompt: 'system_prompt.md'
} as const
const SETTINGS_FILE_LABEL_KEY = 'components.studio.skills.studio.skill.draft.editor.0e2b1451'

const INPUT_MODE_LABEL_KEYS = new Map([
    ['NONE', 'components.studio.skills.studio.skill.draft.editor.cbae959c'],
    ['FREE_FORM', 'components.studio.skills.studio.skill.draft.editor.dd0b55a6'],
    ['STRUCTURED', 'components.studio.skills.studio.skill.draft.editor.7e380646']
])

function fileLabel(file: FileKey, translate: ReturnType<typeof useTranslation>): string {
    return file === 'settings' ? translate(SETTINGS_FILE_LABEL_KEY) : FILE_LABELS[file]
}

function asContract(value: unknown): Record<string, unknown> | undefined {
    if (typeof value !== 'object' || value === null || Array.isArray(value)) return undefined
    return value as Record<string, unknown>
}

function ContractFields({schema}: {schema: Record<string, unknown>}) {
    const translate = useTranslation()
    const properties = asContract(schema.properties)
    const fields = Object.entries(properties ?? {})
    const items = asContract(schema.items)
    const required = Array.isArray(schema.required) ? schema.required : []
    if (!fields.length && !items) return null
    return (
        <ul className="studio-skill-contract__fields">
            {fields.map(([name, field]) => {
                const child = asContract(field) ?? {}
                return (
                    <li key={name}>
                        {required.includes(name) ? (
                            translate('components.studio.skills.studio.skill.draft.editor.8a77e391', {
                                p0: name,
                                p1: String(
                                    child.type ??
                                        translate('components.studio.skills.studio.skill.draft.editor.573b1145')
                                )
                            })
                        ) : (
                            <>
                                <code>{name}</code> ·{' '}
                                {String(
                                    child.type ??
                                        translate('components.studio.skills.studio.skill.draft.editor.573b1145')
                                )}
                            </>
                        )}
                        {typeof child.description === 'string' ? <div>{child.description}</div> : null}
                        {Array.isArray(child.enum) ? (
                            <div>
                                {translate('components.studio.skills.studio.skill.draft.editor.13b58744', {
                                    p0: JSON.stringify(child.enum) ?? ''
                                })}
                            </div>
                        ) : null}
                        <ContractFields schema={child} />
                    </li>
                )
            })}
            {items ? (
                <li>
                    {translate('components.studio.skills.studio.skill.draft.editor.3c452ca8', {
                        p0:
                            String(
                                items.type ?? translate('components.studio.skills.studio.skill.draft.editor.573b1145')
                            ) ?? ''
                    })}
                    <ContractFields schema={items} />
                </li>
            ) : null}
        </ul>
    )
}

function DraftContract({
    label,
    value,
    disabled,
    onChange
}: {
    label: string
    value?: string | null
    disabled: boolean
    onChange: (value: string) => void
}) {
    const translate = useTranslation()
    const [unlocked, setUnlocked] = useState(false)
    let schema: Record<string, unknown> | undefined
    try {
        schema = asContract(JSON.parse(value?.trim() || '{}'))
    } catch {}
    const examples = Array.isArray(schema?.examples) ? schema.examples : []
    const inputModeKey = INPUT_MODE_LABEL_KEYS.get(String(schema?.['x-studio-input-mode'] ?? ''))
    const inputMode = inputModeKey ? translate(inputModeKey) : undefined
    return (
        <section
            className="studio-skill-contract"
            aria-label={translate('components.studio.skills.studio.skill.draft.editor.c784bf8d', {p0: label})}
        >
            <h4>{translate('components.studio.skills.studio.skill.draft.editor.a31d2122', {p0: label ?? ''})}</h4>
            {!schema ? (
                <p role="alert">{translate('components.studio.skills.studio.skill.draft.editor.c694e3e1')}</p>
            ) : (
                <>
                    {inputMode ? <p>{inputMode}</p> : null}
                    {typeof schema.type === 'string' ? (
                        <p>
                            {translate('components.studio.skills.studio.skill.draft.editor.80dc6031', {
                                p0: schema.type ?? ''
                            })}
                        </p>
                    ) : null}
                    <ContractFields schema={schema} />
                    {!inputMode &&
                    !Object.keys(schema).some((key) => !['examples', 'title', 'description'].includes(key)) ? (
                        <p>{translate('components.studio.skills.studio.skill.draft.editor.6efbca53')}</p>
                    ) : null}
                </>
            )}
            <h4>{translate('components.studio.skills.studio.skill.draft.editor.6c509d45', {p0: label ?? ''})}</h4>
            {examples.length ? (
                <ol>
                    {examples.map((example, index) => (
                        <li key={index}>
                            <pre>{JSON.stringify(example, null, 2)}</pre>
                        </li>
                    ))}
                </ol>
            ) : (
                <p>{translate('components.studio.skills.studio.skill.draft.editor.8a2ab0db')}</p>
            )}
            <button
                type="button"
                disabled={disabled}
                aria-expanded={unlocked && !disabled}
                onClick={() => setUnlocked(!unlocked)}
            >
                {translate('components.studio.skills.studio.skill.draft.editor.98ebd967', {
                    p0:
                        (unlocked && !disabled
                            ? translate('components.studio.skills.studio.skill.draft.editor.59f11a9e')
                            : translate('components.studio.skills.studio.skill.draft.editor.ab67ace8')) ?? '',
                    p1: label ?? ''
                })}
            </button>
            {unlocked && !disabled ? (
                <label>
                    {translate('components.studio.skills.studio.skill.draft.editor.e6f0dff7', {p0: label ?? ''})}
                    <textarea
                        spellCheck={false}
                        value={value ?? ''}
                        onChange={(event) => onChange(event.target.value)}
                    />
                </label>
            ) : null}
        </section>
    )
}

export function StudioSkillDraftEditor({
    draft,
    onChange,
    disabled,
    models
}: {
    draft: CanvasSkillDraft
    onChange: (next: CanvasSkillDraft) => void
    disabled: boolean
    models: UserModelListItem[]
}) {
    const translate = useTranslation()
    const [file, setFile] = useState('skillMarkdown')
    const [path, setPath] = useState('')
    const [pathError, setPathError] = useState('')
    const [modelOpen, setModelOpen] = useState(false)
    const resources = draft.resources || []
    const index = file.startsWith('reference:') ? Number(file.slice(10)) : -1
    const resource = resources[index]
    const patch = (changes: Partial<CanvasSkillDraft>) => onChange({...draft, ...changes})
    const patchResource = (changes: Partial<CanvasSkillResource>) =>
        patch({
            resources: resources.map((item, i) => (i === index ? {...item, ...changes} : item))
        })
    const addFile = () => {
        const filePath = path.trim()
        if (!skillReferencePathValid(filePath)) {
            setPathError(translate('components.studio.skills.studio.skill.draft.editor.386ceec6'))
            return
        }
        if (resources.some((item) => item.filePath === filePath)) {
            setPathError(translate('components.studio.skills.studio.skill.draft.editor.0c57abaf'))
            return
        }
        if (resources.length >= 64) {
            setPathError(translate('components.studio.skills.studio.skill.draft.editor.379eb322'))
            return
        }
        let number = resources.length + 1
        while (resources.some((item) => item.resourceKey === `reference_${number}`)) number++
        patch({
            resources: [
                ...resources,
                {
                    resourceKey: `reference_${number}`,
                    filePath,
                    content: '',
                    resourceType: 'REFERENCE',
                    mimeType: filePath.endsWith('.txt') ? 'text/plain' : 'text/markdown',
                    routeJson: '{}'
                }
            ]
        })
        setFile(`reference:${resources.length}`)
        setPath('')
        setPathError('')
    }
    return (
        <div className="studio-skill-files">
            <nav
                className="studio-skill-files__tree"
                aria-label={translate('components.studio.skills.studio.skill.draft.editor.1a590825')}
            >
                <small>{translate('components.studio.skills.studio.skill.draft.editor.1005ad5d')}</small>
                {FILE_KEYS.map((key) => {
                    const label = fileLabel(key, translate)
                    return (
                        <StudioCanvasTooltip key={key} title={label}>
                            <button
                                type="button"
                                aria-current={file === key ? 'page' : undefined}
                                onClick={() => setFile(key)}
                            >
                                <StudioIconGlyph name={key === 'settings' ? 'settings' : 'nodeText'} />
                                <span>{label}</span>
                            </button>
                        </StudioCanvasTooltip>
                    )
                })}
                <small>
                    {translate('components.studio.skills.studio.skill.draft.editor.543a41aa', {
                        p0: resources.length ?? ''
                    })}
                </small>
                {resources.map((item, i) => (
                    <StudioCanvasTooltip key={item.resourceKey} title={item.filePath}>
                        <button
                            type="button"
                            aria-current={index === i ? 'page' : undefined}
                            onClick={() => setFile(`reference:${i}`)}
                        >
                            <StudioIconGlyph name="library" />
                            <span>{item.filePath}</span>
                        </button>
                    </StudioCanvasTooltip>
                ))}
                <label className="studio-skill-add-file">
                    {translate('components.studio.skills.studio.skill.draft.editor.a58b65f4')}
                    <input
                        disabled={disabled}
                        value={path}
                        onChange={(event) => {
                            setPath(event.target.value)
                            setPathError('')
                        }}
                        placeholder="references/method.md"
                    />
                </label>
                <button type="button" disabled={disabled || !path.trim()} onClick={addFile}>
                    {translate('components.studio.skills.studio.skill.draft.editor.6f2a116c')}
                </button>
                {pathError ? <p role="alert">{pathError}</p> : null}
                <small>{translate('components.studio.skills.studio.skill.draft.editor.7302617a')}</small>
            </nav>
            <div className="studio-skill-files__content">
                <header>
                    <strong>
                        {resource
                            ? resource.filePath
                            : fileLabel(file as FileKey, translate) ||
                              translate('components.studio.skills.studio.skill.draft.editor.b4c9f1c1')}
                    </strong>
                    {resource ? (
                        <button
                            type="button"
                            disabled={disabled}
                            onClick={() => {
                                patch({resources: resources.filter((_, i) => i !== index)})
                                setFile('skillMarkdown')
                            }}
                        >
                            {translate('components.studio.skills.studio.skill.draft.editor.5cbb62ef')}
                        </button>
                    ) : (
                        <span>{translate('components.studio.skills.studio.skill.draft.editor.fd5e79c6')}</span>
                    )}
                </header>
                {file === 'settings' ? (
                    <div className="studio-skill-settings">
                        <label>
                            {translate('components.studio.skills.studio.skill.draft.editor.09b54b75')}
                            <StudioCanvasDropdownPopover
                                ariaLabel={translate('components.studio.skills.studio.skill.draft.editor.09b54b75')}
                                open={modelOpen && !disabled}
                                onOpenChange={setModelOpen}
                                placement="bottomLeft"
                                items={[
                                    ...models.map((model) => ({
                                        key: model.modelCode,
                                        label: model.modelName || model.modelCode
                                    })),
                                    ...(draft.defaultModelCode &&
                                    !models.some((model) => model.modelCode === draft.defaultModelCode)
                                        ? [
                                              {
                                                  key: draft.defaultModelCode,
                                                  label: translate(
                                                      'components.studio.skills.studio.skill.draft.editor.0119baad',
                                                      {p0: draft.defaultModelCode ?? ''}
                                                  )
                                              }
                                          ]
                                        : [])
                                ].map((item) => ({...item, disabled}))}
                                activeKey={draft.defaultModelCode}
                                onSelect={(code) =>
                                    patch({
                                        defaultModelCode: code,
                                        modelCode: code,
                                        selectableModelCodes: [
                                            ...new Set([...(draft.selectableModelCodes || []), code])
                                        ]
                                    })
                                }
                                trigger={
                                    <button
                                        type="button"
                                        aria-label={translate(
                                            'components.studio.skills.studio.skill.draft.editor.09b54b75'
                                        )}
                                        disabled={disabled}
                                    >
                                        {models.find((model) => model.modelCode === draft.defaultModelCode)
                                            ?.modelName ||
                                            draft.defaultModelCode ||
                                            translate('components.studio.skills.studio.skill.draft.editor.47eb1006')}
                                    </button>
                                }
                            />
                        </label>
                        <fieldset disabled={disabled}>
                            <legend>{translate('components.studio.skills.studio.skill.draft.editor.6746539b')}</legend>
                            <div className="studio-skill-models">
                                {[
                                    ...new Set([
                                        ...models.map((model) => model.modelCode),
                                        ...(draft.selectableModelCodes || [])
                                    ])
                                ].map((code) => (
                                    <label key={code}>
                                        <input
                                            type="checkbox"
                                            checked={draft.selectableModelCodes?.includes(code) || false}
                                            onChange={(event) =>
                                                patch({
                                                    selectableModelCodes: event.target.checked
                                                        ? [...(draft.selectableModelCodes || []), code]
                                                        : (draft.selectableModelCodes || []).filter(
                                                              (item) => item !== code
                                                          )
                                                })
                                            }
                                        />
                                        {models.find((model) => model.modelCode === code)?.modelName || code}
                                    </label>
                                ))}
                            </div>
                        </fieldset>
                        <div className="studio-skill-token-fields">
                            {(['maxOutputTokens', 'contextWindowTokens', 'safetyMarginTokens'] as const).map(
                                (key, i) => (
                                    <label key={key}>
                                        {
                                            [
                                                translate(
                                                    'components.studio.skills.studio.skill.draft.editor.0496fe0c'
                                                ),
                                                translate(
                                                    'components.studio.skills.studio.skill.draft.editor.7b1f0a4f'
                                                ),
                                                translate('components.studio.skills.studio.skill.draft.editor.6f1bbd08')
                                            ][i]
                                        }
                                        <input
                                            disabled={disabled}
                                            type="number"
                                            value={draft[key] ?? ''}
                                            onChange={(event) =>
                                                patch({
                                                    [key]: event.target.value ? Number(event.target.value) : undefined
                                                })
                                            }
                                        />
                                    </label>
                                )
                            )}
                        </div>
                        {(['modelConfigJson', 'definitionJson'] as const).map((key, i) => (
                            <label key={key}>
                                {
                                    [
                                        translate('components.studio.skills.studio.skill.draft.editor.acec3ad9'),
                                        translate('components.studio.skills.studio.skill.draft.editor.dd38498d')
                                    ][i]
                                }
                                <textarea
                                    disabled={disabled}
                                    spellCheck={false}
                                    value={draft[key] ?? ''}
                                    onChange={(event) => patch({[key]: event.target.value})}
                                />
                            </label>
                        ))}
                        <DraftContract
                            key={`input:${draft.skillId}:${draft.draftId}`}
                            label={translate('components.studio.skills.studio.skill.draft.editor.fbe8f4ca')}
                            value={draft.inputSchemaJson}
                            disabled={disabled}
                            onChange={(inputSchemaJson) => patch({inputSchemaJson})}
                        />
                        <DraftContract
                            key={`output:${draft.skillId}:${draft.draftId}`}
                            label={translate('components.studio.skills.studio.skill.draft.editor.cc3e8b15')}
                            value={draft.outputSchemaJson}
                            disabled={disabled}
                            onChange={(outputSchemaJson) => patch({outputSchemaJson})}
                        />
                        <fieldset disabled={disabled}>
                            <legend>{translate('components.studio.skills.studio.skill.draft.editor.6abd532c')}</legend>
                            {(draft.relations || []).map((relation, i) => (
                                <div className="studio-skill-dependency" key={i}>
                                    {(['relationKey', 'childSkillId', 'childVersionId'] as const).map((key, j) => (
                                        <label key={key}>
                                            {
                                                [
                                                    translate(
                                                        'components.studio.skills.studio.skill.draft.editor.42f9e1bb'
                                                    ),
                                                    translate(
                                                        'components.studio.skills.studio.skill.draft.editor.b9cebb01'
                                                    ),
                                                    translate(
                                                        'components.studio.skills.studio.skill.draft.editor.78099892'
                                                    )
                                                ][j]
                                            }
                                            <input
                                                value={relation[key]}
                                                onChange={(event) =>
                                                    patch({
                                                        relations: (draft.relations || []).map((item, index) =>
                                                            index === i ? {...item, [key]: event.target.value} : item
                                                        )
                                                    })
                                                }
                                            />
                                        </label>
                                    ))}
                                    <label>
                                        <input
                                            type="checkbox"
                                            checked={relation.requiredFlag !== false}
                                            onChange={(event) =>
                                                patch({
                                                    relations: (draft.relations || []).map((item, index) =>
                                                        index === i
                                                            ? {
                                                                  ...item,
                                                                  requiredFlag: event.target.checked
                                                              }
                                                            : item
                                                    )
                                                })
                                            }
                                        />
                                        {translate('components.studio.skills.studio.skill.draft.editor.0071dcc9')}
                                    </label>
                                    <button
                                        type="button"
                                        onClick={() =>
                                            patch({
                                                relations: (draft.relations || []).filter((_, index) => index !== i)
                                            })
                                        }
                                    >
                                        {translate('components.studio.skills.studio.skill.draft.editor.b73d355c')}
                                    </button>
                                </div>
                            ))}
                            <button
                                type="button"
                                disabled={(draft.relations?.length || 0) >= 16}
                                onClick={() =>
                                    patch({
                                        relations: [
                                            ...(draft.relations || []),
                                            {
                                                relationKey: '',
                                                childSkillId: '',
                                                childVersionId: '',
                                                requiredFlag: true
                                            }
                                        ]
                                    })
                                }
                            >
                                {translate('components.studio.skills.studio.skill.draft.editor.bdd5006c')}
                            </button>
                            <small>{translate('components.studio.skills.studio.skill.draft.editor.7035a0a9')}</small>
                        </fieldset>
                    </div>
                ) : resource ? (
                    <>
                        <div className="studio-skill-resource-meta">
                            <label>
                                {translate('components.studio.skills.studio.skill.draft.editor.e63ff9fe')}
                                <input
                                    disabled={disabled}
                                    value={resource.resourceKey}
                                    onChange={(event) => patchResource({resourceKey: event.target.value})}
                                />
                            </label>
                            <label>
                                {translate('components.studio.skills.studio.skill.draft.editor.433fb32a')}
                                <input
                                    disabled={disabled}
                                    value={resource.routeJson || '{}'}
                                    onChange={(event) => patchResource({routeJson: event.target.value})}
                                />
                            </label>
                        </div>
                        <textarea
                            className="studio-skill-document"
                            aria-label={translate('components.studio.skills.studio.skill.draft.editor.d13fbd4b', {
                                p0: resource.filePath ?? ''
                            })}
                            disabled={disabled}
                            spellCheck={false}
                            value={resource.content}
                            onChange={(event) => patchResource({content: event.target.value})}
                        />
                    </>
                ) : (
                    <textarea
                        className="studio-skill-document"
                        aria-label={translate('components.studio.skills.studio.skill.draft.editor.d13fbd4b', {
                            p0: fileLabel(file as FileKey, translate)
                        })}
                        disabled={disabled}
                        spellCheck={false}
                        value={file === 'systemPrompt' ? draft.systemPrompt || '' : draft.skillMarkdown || ''}
                        onChange={(event) =>
                            patch({
                                [file === 'systemPrompt' ? 'systemPrompt' : 'skillMarkdown']: event.target.value
                            })
                        }
                    />
                )}
            </div>
        </div>
    )
}
