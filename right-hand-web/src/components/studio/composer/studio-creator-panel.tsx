'use client'

import {useTranslation} from '@/locales'
import {useEffect, useState} from 'react'
import {message} from 'antd'
import {
    type CanvasCreatorKind,
    canvasCreatorList,
    canvasCreatorPost,
    canvasCreatorVersionList
} from '@/utils/business/canvas-runtime'
import {apiErrorMessage} from '@/utils/api-error'

type OwnDefinition = {
    id: string
    skillCode?: string
    agentCode?: string
    name: string
    status: '0' | '1'
    currentVersionId?: string | null
}
type OwnVersion = {id: string; versionCode: string; publishStatus?: string; isCurrent?: boolean}
type Draft = Record<string, unknown> & {draftId?: string; draftDigest?: string}
type Validation = {
    valid: boolean
    draftDigest?: string
    errors?: Array<{field: string; message: string}>
    warnings?: Array<{field: string; message: string}>
}

const SKILL_FIELDS = [
    'skillId',
    'baseVersionId',
    'modelCode',
    'defaultModelCode',
    'selectableModelCodes',
    'systemPrompt',
    'inputSchemaJson',
    'outputSchemaJson',
    'definitionJson',
    'maxOutputTokens',
    'contextWindowTokens',
    'safetyMarginTokens',
    'resources',
    'relations'
]
const AGENT_FIELDS = [
    'agentId',
    'baseVersionId',
    'instruction',
    'executorType',
    'delegatedSkillCode',
    'outputKind',
    'defaultModelCode',
    'selectableModelCodes',
    'allowedSkillCodes',
    'allowedToolCodes',
    'maxSteps',
    'maxTaskCount',
    'maxDurationSeconds',
    'maxEstimatedTokens',
    'clarificationEnabled',
    'steps'
]

function editablePayload(kind: CanvasCreatorKind, draft: Draft): Record<string, unknown> {
    const fields = kind === 'skill' ? SKILL_FIELDS : AGENT_FIELDS
    return Object.fromEntries(
        fields.filter((field) => draft[field] !== undefined).map((field) => [field, draft[field]])
    )
}

export function StudioCreatorPanel({skillOnly = false}: {skillOnly?: boolean} = {}) {
    const translate = useTranslation()
    const [kind, setKind] = useState<CanvasCreatorKind>('skill')
    const [loading, setLoading] = useState(false)
    const [items, setItems] = useState<OwnDefinition[]>([])
    const [selected, setSelected] = useState<OwnDefinition | null>(null)
    const [versions, setVersions] = useState<OwnVersion[]>([])
    const [code, setCode] = useState('')
    const [name, setName] = useState('')
    const [description, setDescription] = useState('')
    const [draft, setDraft] = useState<Draft | null>(null)
    const [draftText, setDraftText] = useState('')
    const [versionCode, setVersionCode] = useState('1.0.0')
    const [validation, setValidation] = useState<Validation | null>(null)
    const [dirty, setDirty] = useState(false)

    const loadList = async (targetKind = kind) => {
        setLoading(true)
        try {
            const result = await canvasCreatorList<OwnDefinition>(targetKind, {pageSize: 100})
            setItems(result.items)
        } catch (error) {
            message.error(apiErrorMessage(error, translate('components.studio.composer.studio.creator.panel.b39784a1')))
        } finally {
            setLoading(false)
        }
    }

    useEffect(() => {
        let active = true
        void canvasCreatorList<OwnDefinition>(kind, {pageSize: 100})
            .then((result) => {
                if (active) setItems(result.items)
            })
            .catch((error) =>
                message.error(
                    apiErrorMessage(error, translate('components.studio.composer.studio.creator.panel.b39784a1'))
                )
            )
        return () => {
            active = false
        }
    }, [kind, translate])

    const selectDefinition = async (item: OwnDefinition) => {
        setSelected(item)
        setLoading(true)
        setValidation(null)
        try {
            const idKey = kind === 'skill' ? 'skillId' : 'agentId'
            const [detail, list] = await Promise.all([
                canvasCreatorPost<Draft>(kind, 'draft/detail', {[idKey]: item.id}),
                canvasCreatorVersionList<OwnVersion>(kind, item.id)
            ])
            setDraft(detail)
            setDraftText(JSON.stringify(editablePayload(kind, detail), null, 2))
            setVersions(list.items)
            setDirty(false)
        } catch (error) {
            message.error(apiErrorMessage(error, translate('components.studio.composer.studio.creator.panel.acad6a44')))
        } finally {
            setLoading(false)
        }
    }

    const readPayload = () => {
        if (!selected) throw new Error(translate('components.studio.composer.studio.creator.panel.1b1a4572'))
        const parsed = JSON.parse(draftText) as Draft
        if (!parsed || Array.isArray(parsed) || typeof parsed !== 'object')
            throw new Error(translate('components.studio.composer.studio.creator.panel.12efa2a8'))
        const idKey = kind === 'skill' ? 'skillId' : 'agentId'
        return {...editablePayload(kind, parsed), [idKey]: selected.id}
    }

    const create = async () => {
        if (!code.trim() || !name.trim())
            return message.warning(translate('components.studio.composer.studio.creator.panel.8e492334'))
        setLoading(true)
        try {
            const created = await canvasCreatorPost<OwnDefinition>(kind, 'create', {
                [kind === 'skill' ? 'skillCode' : 'agentCode']: code.trim(),
                name: name.trim(),
                description: description.trim(),
                visibility: 'PRIVATE'
            })
            setCode('')
            setName('')
            setDescription('')
            await loadList()
            await selectDefinition(created)
            message.success(translate('components.studio.composer.studio.creator.panel.86385bc7'))
        } catch (error) {
            message.error(apiErrorMessage(error, translate('components.studio.composer.studio.creator.panel.2af5dd42')))
        } finally {
            setLoading(false)
        }
    }

    const validate = async () => {
        try {
            const result = await canvasCreatorPost<Validation>(kind, 'draft/validate', readPayload())
            setValidation(result)
            message[result.valid ? 'success' : 'warning'](
                result.valid
                    ? translate('components.studio.composer.studio.creator.panel.0d7b78bb')
                    : translate('components.studio.composer.studio.creator.panel.9cb625c5')
            )
        } catch (error) {
            message.error(apiErrorMessage(error, translate('components.studio.composer.studio.creator.panel.b7ab91cc')))
        }
    }

    const save = async () => {
        try {
            const result = await canvasCreatorPost<Draft>(kind, 'draft/save', {
                ...readPayload(),
                ...(draft?.draftId ? {draftId: draft.draftId, draftDigest: draft.draftDigest} : {})
            })
            setDraft(result)
            setDraftText(JSON.stringify(editablePayload(kind, result), null, 2))
            setDirty(false)
            setValidation(null)
            message.success(translate('components.studio.composer.studio.creator.panel.3712de24'))
        } catch (error) {
            message.error(apiErrorMessage(error, translate('components.studio.composer.studio.creator.panel.a2953aed')))
        }
    }

    const publish = async () => {
        if (!draft?.draftId || !draft.draftDigest || dirty)
            return message.warning(translate('components.studio.composer.studio.creator.panel.452b2361'))
        try {
            await canvasCreatorPost(kind, 'draft/publish', {
                draftId: draft.draftId,
                draftDigest: draft.draftDigest,
                versionCode
            })
            message.success(translate('components.studio.composer.studio.creator.panel.ed9b23e2'))
            if (selected) await selectDefinition(selected)
            await loadList()
        } catch (error) {
            message.error(apiErrorMessage(error, translate('components.studio.composer.studio.creator.panel.eeee3e11')))
        }
    }

    const activate = async (versionId: string) => {
        if (!selected) return
        try {
            await canvasCreatorPost(kind, 'version/activate', {
                [kind === 'skill' ? 'skillId' : 'agentId']: selected.id,
                versionId,
                ...(selected.currentVersionId ? {expectedCurrentVersionId: selected.currentVersionId} : {})
            })
            message.success(translate('components.studio.composer.studio.creator.panel.6753ff1f'))
            await loadList()
            await selectDefinition({...selected, currentVersionId: versionId})
        } catch (error) {
            message.error(apiErrorMessage(error, translate('components.studio.composer.studio.creator.panel.260f4003')))
        }
    }

    const toggleStatus = async () => {
        if (!selected) return
        const status = selected.status === '0' ? '1' : '0'
        try {
            await canvasCreatorPost(kind, 'status', {id: selected.id, status})
            setSelected({...selected, status})
            await loadList()
            message.success(
                status === '0'
                    ? translate('components.studio.composer.studio.creator.panel.1b83d464')
                    : translate('components.studio.composer.studio.creator.panel.8c418d6e')
            )
        } catch (error) {
            message.error(apiErrorMessage(error, translate('components.studio.composer.studio.creator.panel.7e043770')))
        }
    }

    const switchKind = (next: CanvasCreatorKind) => {
        setKind(next)
        setSelected(null)
        setDraft(null)
        setVersions([])
        setValidation(null)
    }

    return (
        <section
            className="studio-creator-workspace"
            aria-label={
                skillOnly
                    ? translate('components.studio.composer.studio.creator.panel.3ed66ed2')
                    : translate('components.studio.composer.studio.creator.panel.0c2a7839')
            }
            aria-busy={loading}
        >
            <header className="studio-creator-workspace__intro">
                <div>
                    <strong>
                        {skillOnly
                            ? translate('components.studio.composer.studio.creator.panel.3ed66ed2')
                            : translate('components.studio.composer.studio.creator.panel.0c2a7839')}
                    </strong>
                    <p>{translate('components.studio.composer.studio.creator.panel.a2bccb40')}</p>
                </div>
                {!skillOnly ? (
                    <div
                        className="studio-runtime-workspace__segment"
                        role="tablist"
                        aria-label={translate('components.studio.composer.studio.creator.panel.4d7a5152')}
                    >
                        <button
                            type="button"
                            role="tab"
                            aria-selected={kind === 'skill'}
                            className={kind === 'skill' ? 'is-active' : ''}
                            onClick={() => switchKind('skill')}
                        >
                            {translate('components.shared.bddaf3a9')}
                        </button>
                        <button
                            type="button"
                            role="tab"
                            aria-selected={kind === 'agent'}
                            className={kind === 'agent' ? 'is-active' : ''}
                            onClick={() => switchKind('agent')}
                        >
                            {translate('components.studio.composer.studio.creator.panel.aee8663e')}
                        </button>
                    </div>
                ) : null}
            </header>
            <div className="studio-creator-workspace__create">
                <input
                    aria-label={translate('components.studio.composer.studio.creator.panel.97b6c088')}
                    placeholder={translate('components.studio.composer.studio.creator.panel.084811b5')}
                    value={code}
                    onChange={(event) => setCode(event.target.value)}
                />
                <input
                    aria-label={translate('components.studio.composer.studio.creator.panel.360669ca')}
                    placeholder={translate('components.studio.composer.studio.creator.panel.3831768b')}
                    value={name}
                    onChange={(event) => setName(event.target.value)}
                />
                <input
                    aria-label={translate('components.studio.composer.studio.creator.panel.190e4796')}
                    placeholder={translate('components.studio.composer.studio.creator.panel.fd4bd101')}
                    value={description}
                    onChange={(event) => setDescription(event.target.value)}
                />
                <button
                    type="button"
                    className="studio-runtime-workspace__primary"
                    disabled={loading}
                    onClick={() => void create()}
                >
                    {translate('components.studio.composer.studio.creator.panel.66bad3de')}
                </button>
            </div>
            <div className="studio-creator-workspace__layout">
                <aside
                    className="studio-runtime-workspace__rail"
                    aria-label={translate('components.studio.composer.studio.creator.panel.4fec71f4')}
                >
                    {items.length ? (
                        items.map((item) => (
                            <button
                                key={item.id}
                                type="button"
                                className={selected?.id === item.id ? 'is-active' : ''}
                                onClick={() => void selectDefinition(item)}
                            >
                                <strong>{item.name}</strong>
                                <small>{item.skillCode || item.agentCode}</small>
                            </button>
                        ))
                    ) : (
                        <p className="studio-runtime-workspace__empty">
                            {translate('components.studio.composer.studio.creator.panel.572857df')}
                        </p>
                    )}
                </aside>
                <div className="studio-creator-workspace__editor">
                    {selected ? (
                        <>
                            <div className="studio-creator-workspace__heading">
                                <strong>{selected.name}</strong>
                                <span
                                    className={`studio-runtime-workspace__status is-${selected.status === '0' ? 'ready' : 'idle'}`}
                                >
                                    {selected.status === '0'
                                        ? translate('components.studio.composer.studio.creator.panel.45bb0e88')
                                        : translate('components.studio.composer.studio.creator.panel.782f0553')}
                                </span>
                                <button
                                    type="button"
                                    className="studio-runtime-workspace__ghost"
                                    onClick={() => void toggleStatus()}
                                >
                                    {selected.status === '0'
                                        ? translate('components.studio.composer.studio.creator.panel.782f0553')
                                        : translate('components.studio.composer.studio.creator.panel.45bb0e88')}
                                </button>
                            </div>
                            <p className="studio-runtime-workspace__hint">
                                {translate('components.studio.composer.studio.creator.panel.792df7a0')}
                            </p>
                            <textarea
                                aria-label={translate('components.studio.composer.studio.creator.panel.61ca0116')}
                                className="studio-creator-workspace__json"
                                value={draftText}
                                onChange={(event) => {
                                    setDraftText(event.target.value)
                                    setDirty(true)
                                    setValidation(null)
                                }}
                                rows={13}
                                spellCheck={false}
                            />
                            {validation?.errors?.length ? (
                                <div className="studio-creator-workspace__errors" role="alert">
                                    {validation.errors.map((item, index) => (
                                        <div key={`${item.field}-${index}`}>
                                            {translate('components.studio.composer.studio.creator.panel.376c2438', {
                                                p0: item.field,
                                                p1: item.message
                                            })}
                                        </div>
                                    ))}
                                </div>
                            ) : null}
                            <div className="studio-creator-workspace__actions">
                                <button
                                    type="button"
                                    className="studio-runtime-workspace__ghost"
                                    onClick={() => void validate()}
                                >
                                    {translate('components.studio.composer.studio.creator.panel.cb97fcaf')}
                                </button>
                                <button
                                    type="button"
                                    className="studio-runtime-workspace__primary"
                                    onClick={() => void save()}
                                >
                                    {translate('components.studio.composer.studio.creator.panel.f911bc57')}
                                </button>
                                <input
                                    aria-label={translate('components.studio.composer.studio.creator.panel.410ff372')}
                                    value={versionCode}
                                    onChange={(event) => setVersionCode(event.target.value)}
                                />
                                <button
                                    type="button"
                                    className="studio-runtime-workspace__ghost"
                                    disabled={!draft?.draftId || dirty}
                                    onClick={() => void publish()}
                                >
                                    {translate('components.studio.composer.studio.creator.panel.94eb90f4')}
                                </button>
                            </div>
                            {versions.length ? (
                                <div className="studio-creator-workspace__versions">
                                    <strong>
                                        {translate('components.studio.composer.studio.creator.panel.3fa263ee')}
                                    </strong>
                                    {versions.map((version) => (
                                        <div key={version.id}>
                                            <span>
                                                {version.versionCode}
                                                {String(selected.currentVersionId) === String(version.id)
                                                    ? translate(
                                                          'components.studio.composer.studio.creator.panel.7caa38eb'
                                                      )
                                                    : ''}
                                            </span>
                                            <button
                                                type="button"
                                                className="studio-runtime-workspace__ghost"
                                                disabled={String(selected.currentVersionId) === String(version.id)}
                                                onClick={() => void activate(version.id)}
                                            >
                                                {translate('components.studio.composer.studio.creator.panel.2b584aa2')}
                                            </button>
                                        </div>
                                    ))}
                                </div>
                            ) : null}
                        </>
                    ) : (
                        <p className="studio-runtime-workspace__empty">
                            {translate('components.studio.composer.studio.creator.panel.dedace3f')}
                        </p>
                    )}
                </div>
            </div>
        </section>
    )
}
