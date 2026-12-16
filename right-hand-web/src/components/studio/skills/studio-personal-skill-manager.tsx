'use client'

import {useTranslation} from '@/locales'
import {useEffect, useRef, useState} from 'react'
import {Modal} from 'antd'
import {StudioIconGlyph} from '@/components/studio/theme/studio-icon-glyph'
import {CanvasTooltip as StudioCanvasTooltip} from '@/components/canvas/chrome/canvas-tooltip'
import {CanvasDropdownPopover as StudioCanvasDropdownPopover} from '@/components/canvas/chrome/canvas-dropdown-menu'
import {canvasUserModelList} from '@/utils/business/model'
import {apiErrorMessage} from '@/utils/api-error'
import * as api from '@/utils/business/canvas-personal-skill'
import {skillDraftPayload} from '@/utils/studio/canvas-skill-authoring'
import type {
    CanvasPersonalSkill,
    CanvasSkillDraft,
    CanvasSkillValidation,
    CanvasSkillVersion
} from '@/types/canvas-skill-api'
import type {UserModelListItem} from '@/types/business-api'
import {StudioSkillDraftEditor} from './studio-skill-draft-editor'
import './studio-personal-skill-styles'

export function StudioPersonalSkillManager({
    open,
    onClose,
    onChanged
}: {
    open: boolean
    onClose: () => void
    onChanged: () => void
}) {
    useTranslation()
    const closeRequestRef = useRef<(() => void) | null>(null)
    return (
        <Modal
            open={open}
            onCancel={() => closeRequestRef.current?.()}
            title={null}
            footer={null}
            closable={false}
            width={1120}
            centered
            destroyOnHidden
            className="studio-personal-skill-modal"
            getContainer={() => document.querySelector<HTMLElement>('.canvas-workspace') || document.body}
        >
            {open ? (
                <PersonalSkillWorkspace onClose={onClose} onChanged={onChanged} closeRequestRef={closeRequestRef} />
            ) : null}
        </Modal>
    )
}

function PersonalSkillWorkspace({
    onClose,
    onChanged,
    closeRequestRef
}: Omit<Parameters<typeof StudioPersonalSkillManager>[0], 'open'> & {
    closeRequestRef: {current: (() => void) | null}
}) {
    const translate = useTranslation()
    const [modal, modalContext] = Modal.useModal()
    const [items, setItems] = useState<CanvasPersonalSkill[]>([])
    const [page, setPage] = useState(1),
        [total, setTotal] = useState(0)
    const [query, setQuery] = useState(''),
        [keyword, setKeyword] = useState('')
    const [selected, setSelected] = useState<CanvasPersonalSkill | null>(null)
    const [draft, setDraft] = useState<CanvasSkillDraft | null>(null)
    const [baseline, setBaseline] = useState('')
    const [versions, setVersions] = useState<CanvasSkillVersion[]>([])
    const [versionPage, setVersionPage] = useState(1),
        [versionTotal, setVersionTotal] = useState(0)
    const [versionCode, setVersionCode] = useState('')
    const [publishedDraft, setPublishedDraft] = useState(false)
    const [validation, setValidation] = useState<CanvasSkillValidation | null>(null)
    const [models, setModels] = useState<UserModelListItem[]>([])
    const [allowPublic, setAllowPublic] = useState(false)
    const [policyError, setPolicyError] = useState('')
    const [busy, setBusy] = useState(false),
        [listLoading, setListLoading] = useState(false)
    const [error, setError] = useState(''),
        [notice, setNotice] = useState('')
    const [tab, setTab] = useState<'files' | 'versions' | 'identity'>('files')
    const [identity, setIdentity] = useState({
        name: '',
        description: '',
        visibility: 'PRIVATE' as 'PRIVATE' | 'PUBLIC',
        status: '0' as '0' | '1'
    })
    const [disk, setDisk] = useState('KEEP')
    const [diskOpen, setDiskOpen] = useState(false)
    const lock = useRef(false),
        alive = useRef(true)
    const leaveDialog = useRef<Promise<boolean> | null>(null)
    const leaveResolver = useRef<((value: boolean) => void) | null>(null)
    const dirty = Boolean(draft && JSON.stringify(skillDraftPayload(draft)) !== baseline)
    const identityDirty = Boolean(
        selected &&
        (identity.name !== selected.name ||
            identity.description !== (selected.description || '') ||
            identity.visibility !== selected.visibility ||
            identity.status !== selected.status ||
            disk !== 'KEEP')
    )
    const confirmLeave = () => {
        if (!dirty && !identityDirty) return Promise.resolve(true)
        if (leaveDialog.current) return leaveDialog.current
        leaveDialog.current = new Promise<boolean>((resolve) => {
            leaveResolver.current = resolve
            modal.confirm({
                title: translate('components.studio.skills.studio.personal.skill.manager.4b97acfa'),
                content: translate('components.studio.skills.studio.personal.skill.manager.a31bb689'),
                okText: translate('components.studio.skills.studio.personal.skill.manager.9cfe40f3'),
                cancelText: translate('components.studio.skills.studio.personal.skill.manager.163d0d0c'),
                centered: true,
                className: 'create-flow-modal',
                getContainer: () => document.querySelector<HTMLElement>('.canvas-workspace') || document.body,
                onOk: () => resolve(true),
                onCancel: () => resolve(false)
            })
        }).finally(() => {
            leaveDialog.current = null
            leaveResolver.current = null
        })
        return leaveDialog.current
    }
    const close = async () => {
        if (!lock.current && (await confirmLeave()) && !lock.current && alive.current) onClose()
    }
    useEffect(() => {
        alive.current = true
        return () => {
            alive.current = false
            leaveResolver.current?.(false)
        }
    }, [])
    useEffect(() => {
        closeRequestRef.current = () => {
            void close()
        }
        return () => {
            closeRequestRef.current = null
        }
    })

    useEffect(() => {
        let active = true
        void api
            .personalSkillPublicationSettings()
            .then((result) => {
                if (active) setAllowPublic(result.allowUserPublicSkills)
            })
            .catch((cause) => {
                if (active)
                    setPolicyError(
                        apiErrorMessage(
                            cause,
                            translate('components.studio.skills.studio.personal.skill.manager.f155293a')
                        )
                    )
            })
        void canvasUserModelList({modelType: 'text'})
            .then((result) => {
                if (active) setModels(result)
            })
            .catch((cause) => {
                if (active)
                    setNotice(
                        translate('components.studio.skills.studio.personal.skill.manager.31206d6c', {
                            p0: apiErrorMessage(cause)
                        })
                    )
            })
        return () => {
            active = false
        }
    }, [translate])
    useEffect(() => {
        let active = true
        setListLoading(true)
        void api
            .personalSkillList(page, keyword)
            .then((result) => {
                if (active) {
                    setItems(result.items)
                    setTotal(result.total)
                }
            })
            .catch((cause) => {
                if (active)
                    setError(
                        apiErrorMessage(
                            cause,
                            translate('components.studio.skills.studio.personal.skill.manager.4652a6dc')
                        )
                    )
            })
            .finally(() => {
                if (active) setListLoading(false)
            })
        return () => {
            active = false
        }
    }, [page, keyword, translate])

    const refresh = async (resetIdentity = false) => {
        const result = await api.personalSkillList(page, keyword)
        if (!alive.current) return
        setItems(result.items)
        setTotal(result.total)
        const fresh = result.items.find((item) => item.id === selected?.id)
        if (fresh) {
            setSelected(fresh)
            if (resetIdentity) {
                setIdentity({
                    name: fresh.name,
                    description: fresh.description || '',
                    visibility: fresh.visibility,
                    status: fresh.status
                })
                setDisk('KEEP')
            }
        }
    }
    const choose = async (item: CanvasPersonalSkill, baseVersionId?: string) => {
        if (lock.current || !(await confirmLeave()) || lock.current || !alive.current) return
        lock.current = true
        setBusy(true)
        setError('')
        setNotice('')
        try {
            const [body, pageResult] = await Promise.all([
                api.personalSkillDraft(item.id, baseVersionId),
                api.personalSkillVersions(item.id)
            ])
            if (!alive.current) return
            const next = {
                ...body,
                resources: body.resources || [],
                relations: body.relations || []
            }
            setSelected(item)
            setIdentity({
                name: item.name,
                description: item.description || '',
                visibility: item.visibility,
                status: item.status
            })
            setDisk('KEEP')
            setDraft(next)
            setBaseline(JSON.stringify(skillDraftPayload(next)))
            setValidation(null)
            setVersions(pageResult.items)
            setVersionPage(1)
            setVersionTotal(pageResult.total)
            setVersionCode('')
            setPublishedDraft(false)
            setTab('files')
            if (baseVersionId && body.baseVersionId !== baseVersionId)
                setNotice(translate('components.studio.skills.studio.personal.skill.manager.0713af5d'))
        } catch (cause) {
            if (alive.current)
                setError(
                    apiErrorMessage(cause, translate('components.studio.skills.studio.personal.skill.manager.aaa5c08c'))
                )
        } finally {
            lock.current = false
            if (alive.current) setBusy(false)
        }
    }
    const run = async (work: () => Promise<void>) => {
        if (lock.current) return
        lock.current = true
        setBusy(true)
        setError('')
        setNotice('')
        try {
            await work()
        } catch (cause) {
            if (alive.current)
                setError(
                    apiErrorMessage(cause, translate('components.studio.skills.studio.personal.skill.manager.257bfbf8'))
                )
        } finally {
            lock.current = false
            if (alive.current) setBusy(false)
        }
    }
    const committed = async (text: string, resetIdentity = false) => {
        if (!alive.current) return
        setNotice(text)
        onChanged()
        try {
            await refresh(resetIdentity)
        } catch (cause) {
            if (alive.current)
                setError(
                    translate('components.studio.skills.studio.personal.skill.manager.c5a05205', {
                        p0: apiErrorMessage(cause)
                    })
                )
        }
    }
    const save = () =>
        run(async () => {
            if (!draft) return
            const result = await api.personalSkillSave(skillDraftPayload(draft))
            if (!alive.current) return
            const next = {
                ...result,
                resources: result.resources || [],
                relations: result.relations || []
            }
            setDraft(next)
            setBaseline(JSON.stringify(skillDraftPayload(next)))
            setValidation(null)
            await committed(translate('components.studio.skills.studio.personal.skill.manager.c40da7a7'))
        })
    const validate = () =>
        run(async () => {
            if (draft) {
                const result = await api.personalSkillValidate(skillDraftPayload(draft, false))
                if (alive.current) setValidation(result)
            }
        })
    const publish = () =>
        run(async () => {
            if (!selected || !draft?.draftId || !draft.draftDigest || dirty || publishedDraft || !versionCode.trim())
                return
            const version = await api.personalSkillPublish(draft.draftId, draft.draftDigest, versionCode.trim())
            if (!alive.current) return
            setPublishedDraft(true)
            setVersionCode('')
            setTab('versions')
            await committed(translate('components.studio.skills.studio.personal.skill.manager.629e6429'))
            try {
                const [result, body] = await Promise.all([
                    api.personalSkillVersions(selected.id),
                    api.personalSkillDraft(selected.id, version.id)
                ])
                if (alive.current) {
                    const next = {...body, resources: body.resources || [], relations: body.relations || []}
                    setDraft(next)
                    setBaseline(JSON.stringify(skillDraftPayload(next)))
                    setValidation(null)
                    setPublishedDraft(false)
                    setVersions(result.items)
                    setVersionPage(1)
                    setVersionTotal(result.total)
                }
            } catch (cause) {
                if (alive.current)
                    setError(
                        translate('components.studio.skills.studio.personal.skill.manager.fe843afc', {
                            p0: apiErrorMessage(cause)
                        })
                    )
            }
        })
    const activate = (versionId: string) =>
        run(async () => {
            if (!selected) return
            await api.personalSkillActivate(selected.id, versionId, selected.currentVersionId || null)
            if (alive.current) setSelected((current) => (current ? {...current, currentVersionId: versionId} : current))
            await committed(translate('components.studio.skills.studio.personal.skill.manager.decd98c9'))
        })
    const saveIdentity = () =>
        run(async () => {
            if (!selected) return
            await api.personalSkillIdentity({
                id: selected.id,
                ...identity,
                ...(identity.visibility === 'PRIVATE'
                    ? {cacheToDisk: false}
                    : disk !== 'KEEP'
                      ? {cacheToDisk: disk === 'ON'}
                      : {})
            })
            if (alive.current) {
                setSelected((current) => (current ? {...current, ...identity} : current))
                setDisk('KEEP')
            }
            await committed(translate('components.studio.skills.studio.personal.skill.manager.ff165879'), true)
        })
    const cover = (file: File | undefined) =>
        run(async () => {
            if (!file || !selected) return
            if (!/^image\/(png|jpeg|gif|bmp|webp)$/.test(file.type) || !file.size || file.size > 20 * 1024 * 1024)
                throw new Error(translate('components.studio.skills.studio.personal.skill.manager.bead9131'))
            const result = await api.personalSkillCover(selected.id, file)
            if (alive.current) setSelected((current) => (current ? {...current, iconUrl: result.url} : current))
            if (alive.current) {
                setNotice(translate('components.studio.skills.studio.personal.skill.manager.55af6793'))
                onChanged()
            }
        })
    const publishReason = busy
        ? translate('components.studio.skills.studio.personal.skill.manager.c108da88')
        : publishedDraft
          ? translate('components.studio.skills.studio.personal.skill.manager.7db8fe87')
          : !draft?.draftId
            ? translate('components.studio.skills.studio.personal.skill.manager.6930a3a8')
            : dirty
              ? translate('components.studio.skills.studio.personal.skill.manager.fca53725')
              : !versionCode.trim()
                ? translate('components.studio.skills.studio.personal.skill.manager.8bf20441')
                : undefined
    return (
        <section
            className="studio-personal-skill"
            aria-label={translate('components.studio.skills.studio.personal.skill.manager.30eb2844')}
            aria-busy={busy}
        >
            {modalContext}
            <header className="studio-personal-skill__header">
                <div>
                    <StudioIconGlyph name="skill" />
                    <span>
                        <strong>{translate('components.studio.skills.studio.personal.skill.manager.30eb2844')}</strong>
                        <small>{translate('components.studio.skills.studio.personal.skill.manager.8dd15f5b')}</small>
                    </span>
                </div>
                <StudioCanvasTooltip
                    title={translate('components.studio.skills.studio.personal.skill.manager.5c9af73e')}
                >
                    <button
                        type="button"
                        aria-label={translate('components.studio.skills.studio.personal.skill.manager.5c9af73e')}
                        disabled={busy}
                        onClick={() => void close()}
                    >
                        <StudioIconGlyph name="close" />
                    </button>
                </StudioCanvasTooltip>
            </header>
            <div className="studio-personal-skill__layout">
                <aside className="studio-personal-skill__rail">
                    <form
                        onSubmit={(event) => {
                            event.preventDefault()
                            if (!busy) {
                                setKeyword(query.trim())
                                setPage(1)
                            }
                        }}
                    >
                        <input
                            aria-label={translate('components.studio.skills.studio.personal.skill.manager.a85cba7a')}
                            disabled={busy}
                            value={query}
                            maxLength={100}
                            onChange={(event) => setQuery(event.target.value)}
                            placeholder={translate('components.studio.skills.studio.personal.skill.manager.99d643a4')}
                        />
                        <button
                            type="submit"
                            disabled={busy}
                            aria-label={translate('components.studio.skills.studio.personal.skill.manager.acb60e60')}
                        >
                            {translate('components.studio.skills.studio.personal.skill.manager.acb60e60')}
                        </button>
                    </form>
                    <div className="studio-personal-skill__list" aria-busy={listLoading}>
                        {items.map((item) => (
                            <button
                                type="button"
                                key={item.id}
                                disabled={busy}
                                aria-current={selected?.id === item.id ? 'page' : undefined}
                                onClick={() => void choose(item)}
                            >
                                <StudioIconGlyph name="skill" />
                                <span>
                                    <strong>{item.name}</strong>
                                    <small>
                                        {item.visibility === 'PUBLIC'
                                            ? translate(
                                                  'components.studio.skills.studio.personal.skill.manager.5117dd00'
                                              )
                                            : translate(
                                                  'components.studio.skills.studio.personal.skill.manager.e91b8fd8'
                                              )}{' '}
                                        ·{' '}
                                        {item.status === '1'
                                            ? translate(
                                                  'components.studio.skills.studio.personal.skill.manager.8c418d6e'
                                              )
                                            : item.currentVersionId
                                              ? translate(
                                                    'components.studio.skills.studio.personal.skill.manager.184f2aa7'
                                                )
                                              : translate(
                                                    'components.studio.skills.studio.personal.skill.manager.4533c86c'
                                                )}
                                    </small>
                                </span>
                            </button>
                        ))}
                        {!items.length && !listLoading ? (
                            <p>{translate('components.studio.skills.studio.personal.skill.manager.59847b77')}</p>
                        ) : null}
                    </div>
                    <div className="studio-skill-pagination">
                        <button
                            type="button"
                            disabled={page <= 1 || busy}
                            onClick={() => setPage((value) => value - 1)}
                        >
                            {translate('components.studio.skills.studio.personal.skill.manager.544854cc')}
                        </button>
                        <span>
                            {page} / {Math.max(1, Math.ceil(total / 50))}
                        </span>
                        <button
                            type="button"
                            disabled={page * 50 >= total || busy}
                            onClick={() => setPage((value) => value + 1)}
                        >
                            {translate('components.studio.skills.studio.personal.skill.manager.439369da')}
                        </button>
                    </div>
                </aside>
                <main className="studio-personal-skill__main">
                    <div className="studio-skill-feedback" aria-live="polite">
                        {error ? (
                            <p role="alert">
                                {error}
                                <button type="button" disabled={busy} onClick={() => void run(refresh)}>
                                    {translate('components.studio.skills.studio.personal.skill.manager.62cce2c8')}
                                </button>
                            </p>
                        ) : null}
                        {notice ? <p>{notice}</p> : null}
                    </div>
                    {selected && draft ? (
                        <>
                            <div className="studio-skill-heading">
                                <div>
                                    <h2>{selected.name}</h2>
                                    <small>
                                        {selected.skillCode} ·{' '}
                                        {dirty
                                            ? translate(
                                                  'components.studio.skills.studio.personal.skill.manager.05d15841'
                                              )
                                            : translate(
                                                  'components.studio.skills.studio.personal.skill.manager.d137e1fd'
                                              )}
                                    </small>
                                </div>
                                <div
                                    className="studio-skill-tabs"
                                    role="tablist"
                                    aria-label={translate(
                                        'components.studio.skills.studio.personal.skill.manager.11f81363'
                                    )}
                                >
                                    {(
                                        [
                                            [
                                                'files',
                                                translate(
                                                    'components.studio.skills.studio.personal.skill.manager.116cc26f'
                                                )
                                            ],
                                            [
                                                'versions',
                                                translate(
                                                    'components.studio.skills.studio.personal.skill.manager.11463c0d'
                                                )
                                            ],
                                            [
                                                'identity',
                                                translate(
                                                    'components.studio.skills.studio.personal.skill.manager.7fef6aa6'
                                                )
                                            ]
                                        ] as const
                                    ).map(([key, label]) => (
                                        <button
                                            type="button"
                                            key={key}
                                            role="tab"
                                            aria-selected={tab === key}
                                            onClick={() => setTab(key)}
                                        >
                                            {label}
                                        </button>
                                    ))}
                                </div>
                            </div>
                            {tab === 'files' ? (
                                <StudioSkillDraftEditor
                                    key={selected.id + ':' + (draft.baseVersionId || '')}
                                    draft={draft}
                                    disabled={busy || publishedDraft}
                                    models={models}
                                    onChange={(value) => {
                                        setDraft(value)
                                        setValidation(null)
                                    }}
                                />
                            ) : tab === 'versions' ? (
                                <div className="studio-skill-versions">
                                    <p>
                                        {translate('components.studio.skills.studio.personal.skill.manager.c9647003')}
                                    </p>
                                    {versions.map((version) => (
                                        <article key={version.id}>
                                            <span>
                                                <strong>{version.versionCode}</strong>
                                                <small>
                                                    {['PRIVATE', 'PUBLISHED'].includes(version.publishStatus || '')
                                                        ? translate(
                                                              'components.studio.skills.studio.personal.skill.manager.c49bd5c6'
                                                          )
                                                        : version.publishStatus}{' '}
                                                    · {version.packageDigest?.slice(0, 16)}
                                                </small>
                                            </span>
                                            <button
                                                type="button"
                                                disabled={busy}
                                                onClick={() => void choose(selected, version.id)}
                                            >
                                                {translate(
                                                    'components.studio.skills.studio.personal.skill.manager.1eee212e'
                                                )}
                                            </button>
                                            <button
                                                type="button"
                                                disabled={
                                                    busy ||
                                                    selected.currentVersionId === version.id ||
                                                    version.status === '1'
                                                }
                                                onClick={() => void activate(version.id)}
                                            >
                                                {selected.currentVersionId === version.id
                                                    ? translate(
                                                          'components.studio.skills.studio.personal.skill.manager.39dc5695'
                                                      )
                                                    : translate(
                                                          'components.studio.skills.studio.personal.skill.manager.5fd57350'
                                                      )}
                                            </button>
                                        </article>
                                    ))}
                                    <div className="studio-skill-pagination">
                                        <button
                                            type="button"
                                            disabled={busy || versionPage <= 1}
                                            onClick={() =>
                                                void run(async () => {
                                                    const result = await api.personalSkillVersions(
                                                        selected.id,
                                                        versionPage - 1
                                                    )
                                                    if (alive.current) {
                                                        setVersions(result.items)
                                                        setVersionPage((value) => value - 1)
                                                        setVersionTotal(result.total)
                                                    }
                                                })
                                            }
                                        >
                                            {translate(
                                                'components.studio.skills.studio.personal.skill.manager.544854cc'
                                            )}
                                        </button>
                                        <span>{versionPage}</span>
                                        <button
                                            type="button"
                                            disabled={busy || versionPage * 20 >= versionTotal}
                                            onClick={() =>
                                                void run(async () => {
                                                    const result = await api.personalSkillVersions(
                                                        selected.id,
                                                        versionPage + 1
                                                    )
                                                    if (alive.current) {
                                                        setVersions(result.items)
                                                        setVersionPage((value) => value + 1)
                                                        setVersionTotal(result.total)
                                                    }
                                                })
                                            }
                                        >
                                            {translate(
                                                'components.studio.skills.studio.personal.skill.manager.439369da'
                                            )}
                                        </button>
                                    </div>
                                </div>
                            ) : (
                                <div className="studio-skill-identity">
                                    <div className="studio-skill-cover">
                                        {selected.iconUrl ? (
                                            <img
                                                src={selected.iconUrl}
                                                alt={translate(
                                                    'components.studio.skills.studio.personal.skill.manager.34605450',
                                                    {p0: selected.name ?? ''}
                                                )}
                                            />
                                        ) : (
                                            <StudioIconGlyph name="skill" />
                                        )}
                                        <label>
                                            {translate(
                                                'components.studio.skills.studio.personal.skill.manager.34bfd127'
                                            )}
                                            <input
                                                type="file"
                                                aria-label={translate(
                                                    'components.studio.skills.studio.personal.skill.manager.b4cb347f'
                                                )}
                                                accept="image/png,image/jpeg,image/gif,image/bmp,image/webp"
                                                disabled={busy}
                                                onChange={(event) => {
                                                    const file = event.target.files?.[0]
                                                    event.target.value = ''
                                                    void cover(file)
                                                }}
                                            />
                                        </label>
                                        <small>
                                            {translate(
                                                'components.studio.skills.studio.personal.skill.manager.2de7e534'
                                            )}
                                        </small>
                                    </div>
                                    <label>
                                        {translate('components.studio.skills.studio.personal.skill.manager.b494d65d')}
                                        <input
                                            disabled={busy}
                                            value={identity.name}
                                            maxLength={100}
                                            onChange={(event) =>
                                                setIdentity((current) => ({
                                                    ...current,
                                                    name: event.target.value
                                                }))
                                            }
                                        />
                                    </label>
                                    <label>
                                        {translate('components.studio.skills.studio.personal.skill.manager.9896e1c3')}
                                        <textarea
                                            disabled={busy}
                                            value={identity.description}
                                            maxLength={1000}
                                            onChange={(event) =>
                                                setIdentity((current) => ({
                                                    ...current,
                                                    description: event.target.value
                                                }))
                                            }
                                        />
                                    </label>
                                    <label className="studio-skill-switch">
                                        <span>
                                            <strong>
                                                {translate(
                                                    'components.studio.skills.studio.personal.skill.manager.88106437'
                                                )}
                                            </strong>
                                            <small>
                                                {policyError ||
                                                    (allowPublic
                                                        ? translate(
                                                              'components.studio.skills.studio.personal.skill.manager.e44cda8f'
                                                          )
                                                        : translate(
                                                              'components.studio.skills.studio.personal.skill.manager.bdccdbdd'
                                                          ))}
                                            </small>
                                        </span>
                                        <StudioCanvasTooltip
                                            title={
                                                !allowPublic && identity.visibility !== 'PUBLIC'
                                                    ? translate(
                                                          'components.studio.skills.studio.personal.skill.manager.2677949c'
                                                      )
                                                    : translate(
                                                          'components.studio.skills.studio.personal.skill.manager.163badba'
                                                      )
                                            }
                                        >
                                            <input
                                                type="checkbox"
                                                aria-label={translate(
                                                    'components.studio.skills.studio.personal.skill.manager.88106437'
                                                )}
                                                disabled={busy || (!allowPublic && identity.visibility !== 'PUBLIC')}
                                                checked={identity.visibility === 'PUBLIC'}
                                                onChange={(event) => {
                                                    setIdentity((current) => ({
                                                        ...current,
                                                        visibility: event.target.checked ? 'PUBLIC' : 'PRIVATE'
                                                    }))
                                                    setDisk('KEEP')
                                                }}
                                            />
                                        </StudioCanvasTooltip>
                                    </label>
                                    <label className="studio-skill-switch">
                                        <span>
                                            <strong>
                                                {translate(
                                                    'components.studio.skills.studio.personal.skill.manager.d7ecca68'
                                                )}
                                            </strong>
                                            <small>
                                                {translate(
                                                    'components.studio.skills.studio.personal.skill.manager.50ad2abc'
                                                )}
                                            </small>
                                        </span>
                                        <input
                                            type="checkbox"
                                            aria-label={translate(
                                                'components.studio.skills.studio.personal.skill.manager.d7ecca68'
                                            )}
                                            disabled={busy}
                                            checked={identity.status === '0'}
                                            onChange={(event) =>
                                                setIdentity((current) => ({
                                                    ...current,
                                                    status: event.target.checked ? '0' : '1'
                                                }))
                                            }
                                        />
                                    </label>
                                    {identity.visibility === 'PUBLIC' ? (
                                        <label>
                                            {translate(
                                                'components.studio.skills.studio.personal.skill.manager.bfc60274'
                                            )}
                                            <StudioCanvasDropdownPopover
                                                ariaLabel={translate(
                                                    'components.studio.skills.studio.personal.skill.manager.bfc60274'
                                                )}
                                                open={diskOpen && !busy}
                                                onOpenChange={setDiskOpen}
                                                items={[
                                                    {
                                                        key: 'KEEP',
                                                        label: translate(
                                                            'components.studio.skills.studio.personal.skill.manager.2bca3af3'
                                                        )
                                                    },
                                                    {
                                                        key: 'ON',
                                                        label: translate(
                                                            'components.studio.skills.studio.personal.skill.manager.e0d53959'
                                                        )
                                                    },
                                                    {
                                                        key: 'OFF',
                                                        label: translate(
                                                            'components.studio.skills.studio.personal.skill.manager.b8639a1a'
                                                        )
                                                    }
                                                ].map((item) => ({...item, disabled: busy}))}
                                                activeKey={disk}
                                                onSelect={setDisk}
                                                trigger={
                                                    <button
                                                        type="button"
                                                        aria-label={translate(
                                                            'components.studio.skills.studio.personal.skill.manager.bfc60274'
                                                        )}
                                                        disabled={busy}
                                                    >
                                                        {disk === 'KEEP'
                                                            ? translate(
                                                                  'components.studio.skills.studio.personal.skill.manager.2bca3af3'
                                                              )
                                                            : disk === 'ON'
                                                              ? translate(
                                                                    'components.studio.skills.studio.personal.skill.manager.e0d53959'
                                                                )
                                                              : translate(
                                                                    'components.studio.skills.studio.personal.skill.manager.b8639a1a'
                                                                )}
                                                    </button>
                                                }
                                            />
                                        </label>
                                    ) : null}
                                    <button
                                        type="button"
                                        className="studio-skill-primary"
                                        disabled={busy || !identityDirty || !identity.name.trim()}
                                        onClick={() => void saveIdentity()}
                                    >
                                        {translate('components.studio.skills.studio.personal.skill.manager.9115193d')}
                                    </button>
                                </div>
                            )}
                            {validation ? (
                                <div className="studio-skill-validation" role="status">
                                    <strong>
                                        {validation.valid
                                            ? translate(
                                                  'components.studio.skills.studio.personal.skill.manager.ce3ea3d2'
                                              )
                                            : translate(
                                                  'components.studio.skills.studio.personal.skill.manager.0f4398aa'
                                              )}
                                    </strong>
                                    {[...(validation.errors || []), ...(validation.warnings || [])].map((issue, i) => (
                                        <p key={i}>
                                            {translate(
                                                'components.studio.skills.studio.personal.skill.manager.376c2438',
                                                {
                                                    p0: issue.field,
                                                    p1: issue.message
                                                }
                                            )}
                                        </p>
                                    ))}
                                </div>
                            ) : null}
                            {tab === 'files' ? (
                                <footer className="studio-skill-actions">
                                    <span className="studio-skill-actions__hint">
                                        {busy
                                            ? translate(
                                                  'components.studio.skills.studio.personal.skill.manager.832b3c0a'
                                              )
                                            : publishedDraft
                                              ? translate(
                                                    'components.studio.skills.studio.personal.skill.manager.5199b3cd'
                                                )
                                              : translate(
                                                    'components.studio.skills.studio.personal.skill.manager.10aa2d79'
                                                )}
                                    </span>
                                    <button type="button" disabled={busy} onClick={() => void validate()}>
                                        {translate('components.studio.skills.studio.personal.skill.manager.cb97fcaf')}
                                    </button>
                                    <button
                                        type="button"
                                        className="studio-skill-primary"
                                        disabled={busy || publishedDraft || !dirty}
                                        onClick={() => void save()}
                                    >
                                        {translate('components.studio.skills.studio.personal.skill.manager.f911bc57')}
                                    </button>
                                    <label>
                                        {translate('components.studio.skills.studio.personal.skill.manager.410ff372')}
                                        <input
                                            aria-label={translate(
                                                'components.studio.skills.studio.personal.skill.manager.753d211d'
                                            )}
                                            disabled={busy}
                                            placeholder="1.0.1"
                                            value={versionCode}
                                            onChange={(event) => setVersionCode(event.target.value)}
                                        />
                                    </label>
                                    <StudioCanvasTooltip
                                        title={
                                            publishReason ||
                                            translate('components.studio.skills.studio.personal.skill.manager.c5e9aac8')
                                        }
                                    >
                                        <button
                                            type="button"
                                            disabled={busy || Boolean(publishReason)}
                                            onClick={() => void publish()}
                                        >
                                            {translate(
                                                'components.studio.skills.studio.personal.skill.manager.94eb90f4'
                                            )}
                                        </button>
                                    </StudioCanvasTooltip>
                                </footer>
                            ) : null}
                        </>
                    ) : (
                        <div className="studio-skill-welcome">
                            <StudioIconGlyph name="skill" />
                            <h2>{translate('components.studio.skills.studio.personal.skill.manager.28e3e8c1')}</h2>
                            <p>{translate('components.studio.skills.studio.personal.skill.manager.b63916a7')}</p>
                            <small>
                                {translate('components.studio.skills.studio.personal.skill.manager.e61b1888')}
                            </small>
                        </div>
                    )}
                </main>
            </div>
        </section>
    )
}
