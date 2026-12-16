'use client'

import {useTranslation} from '@/locales'
import {useState} from 'react'
import {AudioOutlined, PlusOutlined} from '@ant-design/icons'
import {Button, Input, message, Modal, Spin} from 'antd'
import type {
    CanvasNode as StudioCanvasNode,
    StoryboardAssetKind as StudioStoryboardAssetKind,
    StoryboardDialogueItem as StudioStoryboardDialogueItem,
    StoryboardTableRow as StudioStoryboardTableRow
} from '@/types'

export function StudioStoryboardTextModal({
    open,
    title,
    value,
    placeholder,
    onClose,
    onSave
}: {
    open: boolean
    title: string
    value: string
    placeholder: string
    onClose: () => void
    onSave: (value: string) => void
}) {
    const translate = useTranslation()
    const [draft, setDraft] = useState(() => ({source: value, value}))
    const input = draft.source === value ? draft.value : value
    return (
        <Modal
            open={open}
            title={title}
            footer={null}
            width={620}
            destroyOnHidden
            className="create-flow-modal studio-storyboard-editor-modal"
            onCancel={onClose}
        >
            <Input.TextArea
                autoFocus
                rows={7}
                value={input}
                placeholder={placeholder}
                onChange={(event) => setDraft({source: value, value: event.target.value})}
            />
            <footer>
                <span>{translate('components.studio.composer.studio.storyboard.script.editors.68571e6f')}</span>
                <Button type="primary" onClick={() => onSave(input.trim())}>
                    {translate('components.studio.composer.studio.storyboard.script.editors.5b4f366c')}
                </Button>
            </footer>
        </Modal>
    )
}

export function StudioStoryboardDialogueModal({
    row,
    onClose,
    onSave
}: {
    row?: StudioStoryboardTableRow
    onClose: () => void
    onSave: (items: StudioStoryboardDialogueItem[]) => void
}) {
    const translate = useTranslation()
    const sourceKey = `${row?.id || ''}:${JSON.stringify(row?.dialogue ?? [])}`
    const [draft, setDraft] = useState(() => ({sourceKey, items: row?.dialogue ?? []}))
    const items = draft.sourceKey === sourceKey ? draft.items : (row?.dialogue ?? [])
    const patch = (id: string, change: Partial<StudioStoryboardDialogueItem>) =>
        setDraft({
            sourceKey,
            items: items.map((item) => (item.id === id ? {...item, ...change} : item))
        })
    const add = (kind: 'dialogue' | 'narration') => {
        if (items.length >= 50) {
            message.info(translate('components.studio.composer.studio.storyboard.script.editors.5cb2989a'))
            return
        }
        setDraft({sourceKey, items: [...items, {id: `line-${Date.now()}-${items.length}`, kind, content: ''}]})
    }
    const limitReached = items.length >= 50
    return (
        <Modal
            open={Boolean(row)}
            title={
                row
                    ? translate('components.studio.composer.studio.storyboard.script.editors.31027092', {
                          p0: row.shot ?? ''
                      })
                    : ''
            }
            footer={null}
            width={720}
            destroyOnHidden
            className="create-flow-modal studio-storyboard-editor-modal"
            onCancel={onClose}
        >
            <div className="studio-storyboard-dialogue">
                {items.map((item) => (
                    <div key={item.id}>
                        <b className={item.kind === 'dialogue' ? 'is-dialogue' : 'is-narration'}>
                            {item.kind === 'dialogue'
                                ? translate('components.studio.composer.studio.storyboard.script.editors.6fd37d51')
                                : translate('components.studio.composer.studio.storyboard.script.editors.3bb1c2c0')}
                        </b>
                        {item.kind === 'dialogue' ? (
                            <Input
                                value={item.speaker}
                                placeholder={translate(
                                    'components.studio.composer.studio.storyboard.script.editors.58242635'
                                )}
                                onChange={(event) => patch(item.id, {speaker: event.target.value})}
                            />
                        ) : null}
                        <Input
                            value={item.content}
                            placeholder={
                                item.kind === 'dialogue'
                                    ? translate('components.studio.composer.studio.storyboard.script.editors.5f0843f7')
                                    : translate('components.studio.composer.studio.storyboard.script.editors.0a31b3a2')
                            }
                            onChange={(event) => patch(item.id, {content: event.target.value})}
                        />
                        <button
                            type="button"
                            onClick={() => setDraft({sourceKey, items: items.filter((line) => line.id !== item.id)})}
                        >
                            ×
                        </button>
                    </div>
                ))}
                {!items.length ? (
                    <p>{translate('components.studio.composer.studio.storyboard.script.editors.331e8ee5')}</p>
                ) : null}
                <footer>
                    <div>
                        <Button
                            disabled={limitReached}
                            title={
                                limitReached
                                    ? translate('components.studio.composer.studio.storyboard.script.editors.5dbac4f1')
                                    : undefined
                            }
                            onClick={() => add('dialogue')}
                        >
                            <PlusOutlined />
                            {translate('components.studio.composer.studio.storyboard.script.editors.ee673ebb')}
                        </Button>
                        <Button
                            disabled={limitReached}
                            title={
                                limitReached
                                    ? translate('components.studio.composer.studio.storyboard.script.editors.5dbac4f1')
                                    : undefined
                            }
                            onClick={() => add('narration')}
                        >
                            <PlusOutlined />
                            {translate('components.studio.composer.studio.storyboard.script.editors.ab51ad87')}
                        </Button>
                    </div>
                    <Button type="primary" onClick={() => onSave(items)}>
                        {translate('components.studio.composer.studio.storyboard.script.editors.5b4f366c')}
                    </Button>
                </footer>
            </div>
        </Modal>
    )
}

export function StudioStoryboardMovementModal({
    row,
    options,
    onClose,
    onSave
}: {
    row?: StudioStoryboardTableRow
    options: Array<{label: string; value: string; imageUrl?: string}>
    onClose: () => void
    onSave: (value: string) => void
}) {
    const translate = useTranslation()
    const sourceKey = `${row?.id || ''}:${row?.cameraMovement || ''}`
    const [draft, setDraft] = useState(() => ({sourceKey, value: row?.cameraMovement ?? ''}))
    const value = draft.sourceKey === sourceKey ? draft.value : (row?.cameraMovement ?? '')
    return (
        <Modal
            open={Boolean(row)}
            title={
                row
                    ? translate('components.studio.composer.studio.storyboard.script.editors.14774176', {
                          p0: row.shot ?? ''
                      })
                    : ''
            }
            footer={null}
            width={820}
            destroyOnHidden
            className="create-flow-modal studio-storyboard-editor-modal"
            onCancel={onClose}
        >
            <div className="studio-storyboard-movement-grid">
                {options.map((option) => (
                    <button
                        key={option.value}
                        type="button"
                        className={value === option.value ? 'is-active' : ''}
                        onClick={() =>
                            setDraft({
                                sourceKey,
                                value: option.value
                            })
                        }
                    >
                        {option.imageUrl ? (
                            <img src={option.imageUrl} alt="" />
                        ) : (
                            <i>
                                <AudioOutlined />
                            </i>
                        )}
                        <span>{option.label}</span>
                    </button>
                ))}
                {!options.length ? (
                    <p>{translate('components.studio.composer.studio.storyboard.script.editors.130c4a1d')}</p>
                ) : null}
            </div>
            <footer className="studio-storyboard-editor-modal__footer">
                <Button onClick={onClose}>
                    {translate('components.studio.composer.studio.storyboard.script.editors.000894d0')}
                </Button>
                <Button type="primary" disabled={!value} onClick={() => onSave(value)}>
                    {translate('components.studio.composer.studio.storyboard.script.editors.5b4f366c')}
                </Button>
            </footer>
        </Modal>
    )
}

export function StudioStoryboardPromptModal({
    row,
    promptMode,
    smartDisabledReason,
    loading,
    streamPreview,
    onMode,
    onClose,
    onPatch,
    onSynthesize,
    onStop
}: {
    row?: StudioStoryboardTableRow
    promptMode: 'smart' | 'balanced'
    smartDisabledReason: string | null
    loading: boolean
    streamPreview: string
    onMode: (mode: 'smart' | 'balanced') => void
    onClose: () => void
    onPatch: (patch: Partial<StudioStoryboardTableRow>) => void
    onSynthesize: () => void
    onStop: () => void
}) {
    const translate = useTranslation()
    const sourceKey = `${row?.id || ''}:${row?.finalPrompt || ''}:${row?.motionPrompt || ''}`
    const [draft, setDraft] = useState(() => ({
        sourceKey,
        finalPrompt: row?.finalPrompt ?? '',
        motionPrompt: row?.motionPrompt ?? ''
    }))
    const value =
        draft.sourceKey === sourceKey
            ? draft
            : {sourceKey, finalPrompt: row?.finalPrompt ?? '', motionPrompt: row?.motionPrompt ?? ''}
    const smartDisabled = promptMode === 'smart' && Boolean(smartDisabledReason)
    const close = () => {
        if (loading) {
            message.info(translate('components.studio.composer.studio.storyboard.script.editors.e5b78dcc'))
            return
        }
        onPatch({finalPrompt: value.finalPrompt, motionPrompt: value.motionPrompt})
        onClose()
    }
    return (
        <Modal
            open={Boolean(row)}
            title={
                row
                    ? translate('components.studio.composer.studio.storyboard.script.editors.e30d9ba9', {
                          p0: row.shot ?? ''
                      })
                    : ''
            }
            footer={null}
            width={780}
            destroyOnHidden
            closable={!loading}
            keyboard={!loading}
            mask={{closable: !loading}}
            className="create-flow-modal studio-storyboard-prompt-modal"
            onCancel={close}
        >
            <div className="studio-storyboard-prompt-editor">
                <label>
                    <span>
                        {translate('components.studio.composer.studio.storyboard.script.editors.1c275293')}
                        <small>
                            {translate('components.studio.composer.studio.storyboard.script.editors.50e6766d')}
                        </small>
                    </span>
                    <Input.TextArea
                        disabled={loading}
                        rows={7}
                        value={value.finalPrompt}
                        placeholder={translate('components.studio.composer.studio.storyboard.script.editors.8cbfc6d7')}
                        onChange={(event) => setDraft({...value, finalPrompt: event.target.value})}
                        onBlur={() => onPatch({finalPrompt: value.finalPrompt})}
                    />
                </label>
                <label>
                    <span>
                        {translate('components.studio.composer.studio.storyboard.script.editors.dc405eaa')}
                        <small>
                            {translate('components.studio.composer.studio.storyboard.script.editors.50e6766d')}
                        </small>
                    </span>
                    <Input.TextArea
                        disabled={loading}
                        rows={7}
                        value={value.motionPrompt}
                        placeholder={translate('components.studio.composer.studio.storyboard.script.editors.cab8017c')}
                        onChange={(event) => setDraft({...value, motionPrompt: event.target.value})}
                        onBlur={() => onPatch({motionPrompt: value.motionPrompt})}
                    />
                </label>
                {smartDisabled ? <p className="studio-storyboard-synthesis__warning">{smartDisabledReason}</p> : null}
                {loading ? <StudioStoryboardStream content={streamPreview} /> : null}
                <footer>
                    <StudioStoryboardPromptMode value={promptMode} disabled={loading} onChange={onMode} />
                    {loading ? (
                        <Button danger onClick={onStop}>
                            {translate('components.studio.composer.studio.storyboard.script.editors.803bdf43')}
                        </Button>
                    ) : (
                        <Button
                            type="primary"
                            title={smartDisabled ? smartDisabledReason || undefined : undefined}
                            disabled={smartDisabled}
                            onClick={onSynthesize}
                        >
                            {row?.finalPrompt
                                ? translate('components.studio.composer.studio.storyboard.script.editors.fe0b2712')
                                : translate('components.studio.composer.studio.storyboard.script.editors.61a9db0e')}
                        </Button>
                    )}
                </footer>
            </div>
        </Modal>
    )
}

export function StudioStoryboardAssetPickerModal({
    openKind,
    nodes,
    onClose,
    onSelect
}: {
    openKind: StudioStoryboardAssetKind | null
    nodes: StudioCanvasNode[]
    onClose: () => void
    onSelect: (node: StudioCanvasNode) => void
}) {
    const translate = useTranslation()
    const label =
        openKind === 'scene'
            ? translate('components.studio.composer.studio.storyboard.script.editors.9b3f6f21')
            : openKind === 'character'
              ? translate('components.studio.composer.studio.storyboard.script.editors.f07d3c17')
              : openKind === 'prop'
                ? translate('components.studio.composer.studio.storyboard.script.editors.fc405cb4')
                : ''
    return (
        <Modal
            open={Boolean(openKind)}
            title={translate('components.studio.composer.studio.storyboard.script.editors.c54fc161', {p0: label ?? ''})}
            footer={null}
            width={960}
            destroyOnHidden
            className="create-flow-modal studio-storyboard-asset-picker"
            onCancel={onClose}
        >
            <div className="studio-storyboard-asset-picker__grid">
                {nodes.map((node) => (
                    <button key={node.id} type="button" onClick={() => onSelect(node)}>
                        <img src={node.data.mediaUrl} alt={node.data.title} />
                        <span>{node.data.title}</span>
                    </button>
                ))}
                {!nodes.length ? (
                    <div className="studio-storyboard-asset-picker__empty">
                        {translate('components.studio.composer.studio.storyboard.script.editors.a42211dd')}
                    </div>
                ) : null}
            </div>
        </Modal>
    )
}

export function StudioStoryboardPromptMode({
    value,
    disabled = false,
    onChange
}: {
    value: 'smart' | 'balanced'
    disabled?: boolean
    onChange: (value: 'smart' | 'balanced') => void
}) {
    const translate = useTranslation()
    return (
        <div className="studio-storyboard-prompt-mode">
            <button
                type="button"
                disabled={disabled}
                className={value === 'smart' ? 'is-active' : ''}
                title={translate('components.studio.composer.studio.storyboard.script.editors.ef664cf1')}
                onClick={() => onChange('smart')}
            >
                <i />
                {translate('components.studio.composer.studio.storyboard.script.editors.1f6f7140')}
            </button>
            <button
                type="button"
                disabled={disabled}
                className={value === 'balanced' ? 'is-active' : ''}
                onClick={() => onChange('balanced')}
            >
                <i />
                {translate('components.studio.composer.studio.storyboard.script.editors.ca665694')}
            </button>
        </div>
    )
}

export function StudioStoryboardStream({content}: {content: string}) {
    const translate = useTranslation()
    return (
        <div className="studio-storyboard-stream" aria-live="polite">
            <header>
                <Spin size="small" />
                <strong>{translate('components.studio.composer.studio.storyboard.script.editors.a6f22aee')}</strong>
            </header>
            <pre>{content || translate('components.studio.composer.studio.storyboard.script.editors.0752b5a9')}</pre>
        </div>
    )
}
