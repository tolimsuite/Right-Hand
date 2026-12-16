'use client'

import {useTranslation} from '@/locales'
import {type FormEvent, useEffect, useRef, useState} from 'react'
import {Alert, Button, Input, Pagination, Spin, Upload} from 'antd'
import {
    AudioOutlined,
    CheckOutlined,
    CloudUploadOutlined,
    EditOutlined,
    PauseCircleOutlined,
    PlayCircleOutlined,
    PlusOutlined
} from '@ant-design/icons'
import {ShimmerImage} from '@/components/share/media/shimmer-image'
import {listPersonalVoices, type PersonalVoiceAsset, savePersonalVoice} from '@/utils/business/personal-voice'
import {useAuthPublicConfig} from '@/hooks/use-auth-public-config'
import {checkFileAgainstUploadLimits, getUploadMaxSizeMb} from '@/utils/upload-limit-check'
import './personal-voice-library-styles'

const PAGE_SIZE = 12
const AVATAR_EXTENSIONS = ['jpg', 'jpeg', 'png']

function describeFileSize(file: File) {
    const kilobytes = file.size / 1024
    if (kilobytes < 1024) return Math.ceil(kilobytes) + ' KB'
    return (kilobytes / 1024).toFixed(1) + ' MB'
}

function Avatar({src}: {src?: string}) {
    useTranslation()
    return (
        <div className="personal-voice-library__avatar" aria-hidden="true">
            {src ? <ShimmerImage src={src} alt="" objectFit="cover" /> : <AudioOutlined />}
        </div>
    )
}

function errorText(error: unknown, fallback: string) {
    const details = error as {message?: string; msg?: string}
    return details?.msg || details?.message || fallback
}

export function PersonalVoiceLibrary({
    selectedId,
    onSelect,
    onEditorTitleChange
}: {
    selectedId?: string
    onEditorTitleChange?: (title: string | null) => void
    onSelect: (voice: PersonalVoiceAsset) => void
}) {
    const translate = useTranslation()
    const {config} = useAuthPublicConfig()
    const uploadConfig = config?.upload
    const avatarLimits = AVATAR_EXTENSIONS.map((ext) => getUploadMaxSizeMb(uploadConfig, ext))
    const avatarMaxMb = avatarLimits.every((limit) => limit === avatarLimits[0]) ? avatarLimits[0] : null
    const avatarFormatHint =
        avatarMaxMb === null
            ? 'JPG / PNG'
            : translate('components.steps.personal.voice.library.876a46a4', {p0: avatarMaxMb ?? ''})
    const [page, setPage] = useState(1)
    const [revision, setRevision] = useState(0)
    const [items, setItems] = useState<PersonalVoiceAsset[]>([])
    const [total, setTotal] = useState(0)
    const [loading, setLoading] = useState(true)
    const [listError, setListError] = useState('')
    const [editor, setEditor] = useState<{
        voice?: PersonalVoiceAsset
        name: string
        recording?: File
        avatar?: File
        resetAvatar?: boolean
    } | null>(null)
    const [saving, setSaving] = useState(false)
    const [formError, setFormError] = useState('')
    const [playing, setPlaying] = useState<string>()
    const [previewError, setPreviewError] = useState('')
    const audioRef = useRef<HTMLAudioElement>(null)
    const formRef = useRef<HTMLFormElement>(null)
    const isEditing = editor !== null

    useEffect(() => {
        if (isEditing) formRef.current?.focus({preventScroll: true})
    }, [isEditing])

    const pickedAvatar = editor?.avatar
    const [avatarPreview, setAvatarPreview] = useState<string>()
    useEffect(() => {
        if (!pickedAvatar) {
            setAvatarPreview(undefined)
            return
        }
        const objectUrl = URL.createObjectURL(pickedAvatar)
        setAvatarPreview(objectUrl)
        return () => URL.revokeObjectURL(objectUrl)
    }, [pickedAvatar])
    const editorAvatar = pickedAvatar ? avatarPreview : editor?.resetAvatar ? undefined : editor?.voice?.avatarUrl

    useEffect(() => {
        let active = true
        setLoading(true)
        setListError('')
        listPersonalVoices(page, PAGE_SIZE)
            .then((result) => {
                if (!active) return
                setItems(result.items)
                setTotal(result.total)
            })
            .catch((error) => {
                if (active)
                    setListError(errorText(error, translate('components.steps.personal.voice.library.7e90dd49')))
            })
            .finally(() => {
                if (active) setLoading(false)
            })
        return () => {
            active = false
        }
    }, [page, revision])

    useEffect(() => {
        const audio = audioRef.current
        return () => audio?.pause()
    }, [])

    function stopPreview() {
        audioRef.current?.pause()
        setPlaying(undefined)
    }

    async function preview(voice: PersonalVoiceAsset) {
        const audio = audioRef.current
        if (!audio) return
        const id = String(voice.id)
        stopPreview()
        setPreviewError('')
        if (id === playing) return
        audio.src = voice.audioUrl
        setPlaying(id)
        try {
            await audio.play()
        } catch (error) {
            if (error instanceof DOMException && error.name === 'AbortError') return
            setPlaying((current) => (current === id ? undefined : current))
            setPreviewError(translate('components.steps.personal.voice.library.d49a07cf'))
        }
    }

    function edit(voice?: PersonalVoiceAsset) {
        stopPreview()
        setFormError('')
        setEditor({voice, name: voice?.assetTitle ?? ''})
        onEditorTitleChange?.(
            voice
                ? translate('components.steps.personal.voice.library.6942aa38')
                : translate('components.steps.personal.voice.library.2f17bb20')
        )
    }

    function closeEditor() {
        setEditor(null)
        onEditorTitleChange?.(null)
    }

    function chooseFile(field: 'recording' | 'avatar', file: File) {
        const isRecording = field === 'recording'
        const extension = file.name.split('.').pop()?.toLowerCase() ?? ''
        const allowed = isRecording ? ['mp3', 'wav'] : AVATAR_EXTENSIONS
        if (
            !file.name.includes('.') ||
            !allowed.includes(extension) ||
            !file.size ||
            (isRecording && file.size > 32 * 1024 * 1024)
        ) {
            setFormError(
                isRecording
                    ? translate('components.steps.personal.voice.library.0f33e551')
                    : translate('components.steps.personal.voice.library.7cf5b0a1')
            )
            return Upload.LIST_IGNORE
        }
        if (!isRecording) {
            const result = checkFileAgainstUploadLimits(file, uploadConfig)
            if (!result.ok) {
                setFormError(result.message)
                return Upload.LIST_IGNORE
            }
        }
        setFormError('')
        setEditor((current) => current && {...current, [field]: file})
        return Upload.LIST_IGNORE
    }

    async function submit(event: FormEvent<HTMLFormElement>) {
        event.preventDefault()
        if (!editor || saving) return
        const name = editor.name.trim()
        if (!name || (!editor.voice && !editor.recording)) {
            setFormError(
                !name
                    ? translate('components.steps.personal.voice.library.d9aeeb31')
                    : translate('components.steps.personal.voice.library.2cc5c51c')
            )
            return
        }
        setSaving(true)
        setFormError('')
        try {
            await savePersonalVoice({
                id: editor.voice && String(editor.voice.id),
                name,
                file: editor.recording,
                avatar: editor.avatar,
                resetAvatar: Boolean(editor.voice?.avatarUrl && editor.resetAvatar && !editor.avatar)
            })
            if (!editor.voice) setPage(1)
            setRevision((current) => current + 1)
            closeEditor()
        } catch (error) {
            setFormError(errorText(error, translate('components.steps.personal.voice.library.c49f7647')))
        } finally {
            setSaving(false)
        }
    }

    return (
        <section
            className="personal-voice-library"
            aria-label={translate('components.steps.personal.voice.library.db2a8aa5')}
        >
            {editor ? (
                <form ref={formRef} tabIndex={-1} className="personal-voice-library__form" onSubmit={submit}>
                    {!onEditorTitleChange && (
                        <h3>
                            {editor.voice
                                ? translate('components.steps.personal.voice.library.6942aa38')
                                : translate('components.steps.personal.voice.library.2f17bb20')}
                        </h3>
                    )}
                    <div className="personal-voice-library__fields">
                        {!editor.voice && (
                            <div className="personal-voice-library__field">
                                <span>{translate('components.steps.personal.voice.library.a1f3bf62')}</span>
                                <Upload.Dragger
                                    className={`personal-voice-library__dropzone${editor.recording ? ' has-file' : ''}`}
                                    accept=".mp3,.wav"
                                    maxCount={1}
                                    showUploadList={false}
                                    disabled={saving}
                                    beforeUpload={(file) => chooseFile('recording', file)}
                                >
                                    {editor.recording ? (
                                        <div className="personal-voice-library__file-row">
                                            <span className="personal-voice-library__file-icon" aria-hidden="true">
                                                <AudioOutlined />
                                            </span>
                                            <div className="personal-voice-library__file-copy">
                                                <strong title={editor.recording.name}>{editor.recording.name}</strong>
                                                <small>{describeFileSize(editor.recording)}</small>
                                            </div>
                                            <span className="personal-voice-library__replace">
                                                {translate('components.steps.personal.voice.library.2eab2b07')}
                                            </span>
                                        </div>
                                    ) : (
                                        <div className="personal-voice-library__dropzone-prompt">
                                            <CloudUploadOutlined aria-hidden="true" />
                                            <strong>
                                                {translate('components.steps.personal.voice.library.3ea36f52')}
                                            </strong>
                                            <small>
                                                {translate('components.steps.personal.voice.library.a26feaa8')}
                                            </small>
                                        </div>
                                    )}
                                </Upload.Dragger>
                            </div>
                        )}
                        <label className="personal-voice-library__field">
                            <span>{translate('components.steps.personal.voice.library.11301342')}</span>
                            <Input
                                aria-required="true"
                                disabled={saving}
                                value={editor.name}
                                maxLength={128}
                                placeholder={translate('components.steps.personal.voice.library.ed080704')}
                                onChange={(event) => setEditor({...editor, name: event.target.value})}
                            />
                        </label>
                        <div className="personal-voice-library__avatar-field">
                            <Avatar src={editorAvatar} />
                            <div className="personal-voice-library__avatar-copy">
                                <span>
                                    {translate('components.steps.personal.voice.library.b9e8ced6')}
                                    <small>{translate('components.steps.personal.voice.library.154f6f3e')}</small>
                                </span>
                                {editor.avatar ? (
                                    <small className="personal-voice-library__avatar-name" title={editor.avatar.name}>
                                        {editor.avatar.name}
                                    </small>
                                ) : (
                                    <small>{avatarFormatHint}</small>
                                )}
                            </div>
                            <div className="personal-voice-library__avatar-actions">
                                <Upload
                                    accept=".jpg,.jpeg,.png"
                                    maxCount={1}
                                    showUploadList={false}
                                    disabled={saving}
                                    beforeUpload={(file) => chooseFile('avatar', file)}
                                >
                                    <Button size="small">
                                        {editorAvatar
                                            ? translate('components.steps.personal.voice.library.4377c439')
                                            : translate('components.steps.personal.voice.library.1b9824e8')}
                                    </Button>
                                </Upload>
                                {editorAvatar && (
                                    <Button
                                        type="text"
                                        size="small"
                                        className="personal-voice-library__reset"
                                        disabled={saving}
                                        onClick={() =>
                                            setEditor({
                                                ...editor,
                                                avatar: undefined,
                                                resetAvatar: true
                                            })
                                        }
                                    >
                                        {translate('components.steps.personal.voice.library.d843f8f7')}
                                    </Button>
                                )}
                            </div>
                        </div>
                    </div>
                    {formError && <Alert type="error" showIcon message={formError} />}
                    <footer className="personal-voice-library__form-actions">
                        <Button autoInsertSpace={false} onClick={closeEditor} disabled={saving}>
                            {translate('components.steps.personal.voice.library.000894d0')}
                        </Button>
                        <Button type="primary" htmlType="submit" loading={saving}>
                            {translate('components.steps.personal.voice.library.10ff2c80')}
                        </Button>
                    </footer>
                </form>
            ) : listError ? (
                <Alert
                    type="error"
                    showIcon
                    message={listError}
                    action={
                        <Button type="link" onClick={() => setRevision((current) => current + 1)}>
                            {translate('components.steps.personal.voice.library.5894a012')}
                        </Button>
                    }
                />
            ) : loading ? (
                <div className="personal-voice-library__empty" role="status">
                    <Spin size="small" />
                    <span>{translate('components.steps.personal.voice.library.affeaa5a')}</span>
                </div>
            ) : items.length ? (
                <>
                    <div className="personal-voice-library__header">
                        <p>{translate('components.steps.personal.voice.library.486dd4a1')}</p>
                        <Button icon={<PlusOutlined />} onClick={() => edit()}>
                            {translate('components.steps.personal.voice.library.e5acbd14')}
                        </Button>
                    </div>
                    {previewError && <Alert type="warning" showIcon message={previewError} />}
                    <ul className="personal-voice-library__list">
                        {items.map((voice) => {
                            const id = String(voice.id)
                            const seconds = Math.ceil(voice.durationMs / 1000)
                            const active = id === selectedId
                            const isPlaying = id === playing
                            return (
                                <li key={id} className={active ? 'is-selected' : undefined}>
                                    <Avatar src={voice.avatarUrl} />
                                    <div className="personal-voice-library__identity">
                                        <strong title={voice.assetTitle}>{voice.assetTitle}</strong>
                                        <small>
                                            {Math.floor(seconds / 60)}:{String(seconds % 60).padStart(2, '0')}
                                        </small>
                                    </div>
                                    <div className="personal-voice-library__actions">
                                        <Button
                                            type="text"
                                            title={
                                                isPlaying
                                                    ? translate('components.steps.personal.voice.library.706a8603')
                                                    : translate('components.steps.personal.voice.library.247eebf1')
                                            }
                                            aria-label={translate(
                                                isPlaying
                                                    ? 'components.steps.personal.voice.library.6fe9d507'
                                                    : 'components.steps.personal.voice.library.c2e7d325',
                                                {p0: voice.assetTitle}
                                            )}
                                            icon={isPlaying ? <PauseCircleOutlined /> : <PlayCircleOutlined />}
                                            onClick={() => void preview(voice)}
                                        />
                                        <Button
                                            type="text"
                                            title={translate('components.steps.personal.voice.library.6942aa38')}
                                            aria-label={translate('components.steps.personal.voice.library.a76017f7', {
                                                p0: voice.assetTitle
                                            })}
                                            icon={<EditOutlined />}
                                            onClick={() => edit(voice)}
                                        />
                                        <Button
                                            className="personal-voice-library__select"
                                            size="small"
                                            autoInsertSpace={false}
                                            icon={active ? <CheckOutlined /> : undefined}
                                            onClick={() => {
                                                stopPreview()
                                                onSelect(voice)
                                            }}
                                        >
                                            {active
                                                ? translate('components.steps.personal.voice.library.fc4bdcd2')
                                                : translate('components.steps.personal.voice.library.8c35f5df')}
                                        </Button>
                                    </div>
                                </li>
                            )
                        })}
                    </ul>
                    {total > PAGE_SIZE && (
                        <Pagination
                            size="small"
                            current={page}
                            pageSize={PAGE_SIZE}
                            total={total}
                            showSizeChanger={false}
                            onChange={(value) => {
                                stopPreview()
                                setPage(value)
                            }}
                        />
                    )}
                </>
            ) : (
                <div className="personal-voice-library__empty">
                    <span className="personal-voice-library__empty-icon" aria-hidden="true">
                        <AudioOutlined />
                    </span>
                    <div className="personal-voice-library__empty-copy">
                        <strong>{translate('components.steps.personal.voice.library.8b3bd658')}</strong>
                        <p>{translate('components.steps.personal.voice.library.a113c916')}</p>
                    </div>
                    <Button type="primary" icon={<PlusOutlined />} onClick={() => edit()}>
                        {translate('components.steps.personal.voice.library.e5acbd14')}
                    </Button>
                </div>
            )}
            <audio ref={audioRef} onEnded={() => setPlaying(undefined)} preload="none" hidden />
        </section>
    )
}
