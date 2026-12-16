'use client'

import {useLocale, useTranslation} from '@/locales'
import {useEffect, useRef, useState} from 'react'
import {Button, Drawer, Input, message, Modal, Tag} from 'antd'
import {
    CloseOutlined,
    CopyOutlined,
    DeleteOutlined,
    FileAddOutlined,
    FileTextOutlined,
    HistoryOutlined,
    RedoOutlined,
    UndoOutlined
} from '@ant-design/icons'
import RichTextEditor from '@/components/share/editor/rich-text-editor'
import ImportScriptModal from './import-script-modal'
import {SelectAssetImageModal} from './select-asset-image-modal'
import {importStoryboardReferenceImages} from './edit-storyboard-image/storyboard-reference-images'
import type {StoryboardImageReference} from '@/types/business-api'
import {fetchUserStoryboardDetailOnce} from '@/utils/storyboard-detail-once'
import {htmlToPlainText, isHtmlContentEmpty} from '@/utils/html-plain'
import './storyboard-script-modal-styles'

interface Props {
    open: boolean
    panelTitle: string
    initialContent?: string
    onOpenChange: (value: boolean) => void
    storyboardId?: number
    onSave?: (payload: {
        title: string
        content: string
        scriptImageReferences?: StoryboardImageReference[]
    }) => void | Promise<boolean>
    onTitleChange?: (title: string) => void
}

interface HistoryVersion {
    id: string
    content: string
    createdAt: string
}

const maxHistorySize = 50

export function StoryboardScriptModal({
    open,
    panelTitle = '',
    initialContent = '',
    storyboardId,
    onOpenChange,
    onSave,
    onTitleChange
}: Props) {
    const translate = useTranslation()
    const locale = useLocale()
    const [localTitle, setLocalTitle] = useState(panelTitle)
    const [localContent, setLocalContent] = useState(initialContent)
    const [showHistoryPanel, setShowHistoryPanel] = useState(false)
    const [showImportModal, setShowImportModal] = useState(false)
    const [selectedHistoryId, setSelectedHistoryId] = useState<string | null>(null)
    const [scriptReferences, setScriptReferences] = useState<StoryboardImageReference[]>()
    const [showReferencePicker, setShowReferencePicker] = useState(false)
    const [saving, setSaving] = useState(false)
    const [importing, setImporting] = useState(false)
    const referenceScope = useRef<{projectId: number; episodeId: number} | null>(null)

    useEffect(() => {
        if (!open || !storyboardId) return
        let active = true
        void fetchUserStoryboardDetailOnce(storyboardId).then(
            (row) => {
                if (!active) return
                referenceScope.current = {projectId: Number(row.projectId), episodeId: Number(row.episodeId ?? 0)}
                setScriptReferences(row.scriptImageReferences ?? [])
            },
            () => {
                if (active) message.warning(translate('components.steps.storyboard.script.modal.08ccd151'))
            }
        )
        return () => {
            active = false
            referenceScope.current = null
        }
    }, [open, storyboardId])

    const [historyStack, setHistoryStack] = useState<string[]>([])
    const [historyIndex, setHistoryIndex] = useState(-1)
    const [historyVersions, setHistoryVersions] = useState<HistoryVersion[]>([])

    const historyStackRef = useRef(historyStack)
    historyStackRef.current = historyStack
    const historyIndexRef = useRef(historyIndex)
    historyIndexRef.current = historyIndex
    const localContentRef = useRef(localContent)
    localContentRef.current = localContent

    const canUndo = historyIndex > 0
    const canRedo = historyIndex < historyStack.length - 1

    useEffect(() => {
        setLocalTitle(panelTitle ?? '')
    }, [panelTitle])

    useEffect(() => {
        if (!open) setShowHistoryPanel(false)
    }, [open])

    useEffect(() => {
        if (localContentRef.current !== initialContent) {
            setLocalContent(initialContent)
            if (historyStackRef.current.length === 0) {
                setHistoryStack([initialContent])
                setHistoryIndex(0)
            }
        }
    }, [initialContent])

    const saveToHistory = (content: string) => {
        const stack = historyStackRef.current
        const index = historyIndexRef.current
        if (stack[index] === content) return
        const next = stack.slice(0, index + 1)
        next.push(content)
        if (next.length > maxHistorySize) {
            next.shift()
            setHistoryStack(next)
        } else {
            setHistoryStack(next)
            setHistoryIndex(next.length - 1)
        }
    }

    const handleContentChange = (value: string) => {
        setLocalContent(value)
        if (historyStackRef.current.length === 0 || historyStackRef.current[historyIndexRef.current] !== value) {
            saveToHistory(value)
        }
    }

    const handleUndo = () => {
        if (canUndo) {
            const nextIndex = historyIndexRef.current - 1
            setHistoryIndex(nextIndex)
            setLocalContent(historyStackRef.current[nextIndex])
        }
    }

    const handleRedo = () => {
        if (canRedo) {
            const nextIndex = historyIndexRef.current + 1
            setHistoryIndex(nextIndex)
            setLocalContent(historyStackRef.current[nextIndex])
        }
    }

    const handleCopy = async () => {
        if (isHtmlContentEmpty(localContentRef.current)) {
            message.warning(translate('components.steps.storyboard.script.modal.86b07cf5'))
            return
        }
        try {
            await navigator.clipboard.writeText(htmlToPlainText(localContentRef.current))
            message.success(translate('components.steps.storyboard.script.modal.00a405d6'))
        } catch {
            message.error(translate('components.steps.storyboard.script.modal.d84a4a0c'))
        }
    }

    const handleClear = () => {
        if (isHtmlContentEmpty(localContentRef.current)) return
        Modal.confirm({
            title: translate('components.steps.storyboard.script.modal.7e8f756b'),
            content: translate('components.steps.storyboard.script.modal.fbd05f2d'),
            onOk: () => {
                setLocalContent('')
                saveToHistory('')
                message.success(translate('components.steps.storyboard.script.modal.e31a8c94'))
            }
        })
    }

    const selectHistoryVersion = (_version: HistoryVersion) => {}

    const restoreVersion = (version: HistoryVersion) => {
        setLocalContent(version.content)
        saveToHistory(version.content)
        message.success(translate('components.steps.storyboard.script.modal.c05de1cc'))
        setShowHistoryPanel(false)
    }

    const deleteVersion = (id: string) => {
        setHistoryVersions((prev) => prev.filter((v) => v.id !== id))
        if (selectedHistoryId === id) setSelectedHistoryId(null)
        message.success(translate('components.steps.storyboard.script.modal.aa89f19c'))
    }

    const formatTime = (time: string) => {
        return new Date(time).toLocaleString(locale, {
            year: 'numeric',
            month: '2-digit',
            day: '2-digit',
            hour: '2-digit',
            minute: '2-digit'
        })
    }

    const getPreview = (content: string) => {
        const plain = htmlToPlainText(content)
        if (!plain) return translate('components.steps.storyboard.script.modal.f7d248c1')
        return plain.length > 100 ? plain.substring(0, 100) + '...' : plain
    }

    const handleImport = (content: string) => {
        setLocalContent(content)
        saveToHistory(content)
        message.success(translate('components.steps.storyboard.script.modal.ff69099d'))
        setShowImportModal(false)
    }

    const handleSave = async () => {
        const title = localTitle?.trim() || translate('components.steps.storyboard.script.modal.e62776b1')
        setSaving(true)
        try {
            const saved = await onSave?.({
                title,
                content: localContentRef.current,
                scriptImageReferences: scriptReferences
            })
            if (saved !== false) {
                onTitleChange?.(title)
                onOpenChange(false)
            }
        } finally {
            setSaving(false)
        }
    }

    const handleCancel = () => {
        onOpenChange(false)
    }

    return (
        <Modal
            open={open}
            width={1000}
            footer={null}
            title={null}
            closable={false}
            className="storyboard-script-modal"
            wrapClassName="create-flow-modal storyboard-script-modal-wrap"
            onCancel={handleCancel}
        >
            <div className="setting-modal-shell">
                <header className="setting-modal-header">
                    <div className="modal-title-row">
                        <span className="modal-title-prefix">
                            {translate('components.steps.storyboard.script.modal.51ac5518')}
                        </span>
                        <Input
                            value={localTitle}
                            onChange={(e) => setLocalTitle(e.target.value)}
                            className="modal-title-input"
                            placeholder={translate('components.steps.storyboard.script.modal.e62776b1')}
                        />
                    </div>
                    <button
                        type="button"
                        className="setting-modal-close"
                        aria-label={translate('components.steps.storyboard.script.modal.5d549bfd')}
                        onClick={handleCancel}
                    >
                        <CloseOutlined />
                    </button>
                </header>

                <div className="setting-modal-body">
                    <div className="modal-content">
                        <div className="toolbar">
                            <div className="toolbar-left">
                                <button
                                    className="toolbar-btn"
                                    type="button"
                                    disabled={!canUndo}
                                    title={translate('components.steps.storyboard.script.modal.041da4d4')}
                                    onClick={handleUndo}
                                >
                                    <UndoOutlined />
                                    <span>{translate('components.steps.storyboard.script.modal.041da4d4')}</span>
                                </button>
                                <button
                                    className="toolbar-btn"
                                    type="button"
                                    disabled={!canRedo}
                                    title={translate('components.steps.storyboard.script.modal.57d02f90')}
                                    onClick={handleRedo}
                                >
                                    <RedoOutlined />
                                    <span>{translate('components.steps.storyboard.script.modal.57d02f90')}</span>
                                </button>
                                <button
                                    className="toolbar-btn"
                                    type="button"
                                    title={translate('components.steps.storyboard.script.modal.16fafb4f')}
                                    onClick={handleCopy}
                                >
                                    <CopyOutlined />
                                    <span>{translate('components.steps.storyboard.script.modal.16fafb4f')}</span>
                                </button>
                                <button
                                    className="toolbar-btn"
                                    type="button"
                                    title={translate('components.steps.storyboard.script.modal.289268fd')}
                                    onClick={handleClear}
                                >
                                    <DeleteOutlined />
                                    <span>{translate('components.steps.storyboard.script.modal.289268fd')}</span>
                                </button>
                            </div>
                            <div className="toolbar-right">
                                <Button icon={<FileAddOutlined />} onClick={() => setShowImportModal(true)}>
                                    {translate('components.steps.storyboard.script.modal.9763634a')}
                                </Button>
                                <Button icon={<HistoryOutlined />} onClick={() => setShowHistoryPanel(true)}>
                                    {translate('components.steps.storyboard.script.modal.ffc1ec94')}
                                </Button>
                            </div>
                        </div>

                        <div className="editor-container">
                            <RichTextEditor
                                value={localContent}
                                onChange={handleContentChange}
                                className="script-editor"
                                placeholder={translate('components.steps.storyboard.script.modal.46474fd7')}
                                minHeight="0"
                                maxLength={10000}
                            />
                        </div>
                        {storyboardId && (
                            <div className="toolbar">
                                <Button
                                    type="default"
                                    loading={importing}
                                    disabled={!scriptReferences}
                                    onClick={() => setShowReferencePicker(true)}
                                >
                                    {translate('components.steps.storyboard.script.modal.a05fd000')}
                                </Button>
                                {scriptReferences?.map((reference, index) => (
                                    <Tag
                                        key={reference.imageId ?? reference.sourceUrl}
                                        closable
                                        onClose={() =>
                                            setScriptReferences((items) =>
                                                items?.filter((_, position) => position !== index)
                                            )
                                        }
                                    >
                                        {reference.name}
                                    </Tag>
                                ))}
                            </div>
                        )}
                    </div>

                    <div className="modal-footer">
                        <Button onClick={handleCancel}>
                            <div className="text-gradient">
                                {translate('components.steps.storyboard.script.modal.000894d0')}
                            </div>
                        </Button>
                        <Button type="primary" loading={saving} disabled={importing} onClick={handleSave}>
                            {translate('components.steps.storyboard.script.modal.5b4f366c')}
                        </Button>
                    </div>
                </div>
            </div>

            <Drawer
                open={showHistoryPanel}
                onClose={() => setShowHistoryPanel(false)}
                destroyOnHidden
                placement="right"
                size={400}
                rootClassName="storyboard-script-history-drawer"
                rootStyle={{pointerEvents: 'none'}}
                styles={{mask: {pointerEvents: showHistoryPanel ? 'auto' : 'none'}}}
                title={
                    <div className="drawer-title">
                        <HistoryOutlined />
                        <span>{translate('components.steps.storyboard.script.modal.ffc1ec94')}</span>
                    </div>
                }
            >
                {historyVersions.length === 0 ? (
                    <div className="empty-history">
                        <FileTextOutlined className="empty-icon" />
                        <p>{translate('components.steps.storyboard.script.modal.ad79e7f9')}</p>
                    </div>
                ) : (
                    <div className="history-list">
                        {historyVersions.map((version, index) => (
                            <div
                                key={version.id}
                                className={selectedHistoryId === version.id ? 'history-item active' : 'history-item'}
                                onClick={() => selectHistoryVersion(version)}
                            >
                                <div className="history-header">
                                    <span className="history-title">
                                        {translate('components.steps.storyboard.script.modal.9c54b4a5', {
                                            p0: historyVersions.length - index
                                        })}
                                    </span>
                                    <span className="history-time">{formatTime(version.createdAt)}</span>
                                </div>
                                <div className="history-preview">{getPreview(version.content)}</div>
                                <div className="history-actions">
                                    <Button
                                        size="small"
                                        type="link"
                                        onClick={(e) => {
                                            e.stopPropagation()
                                            restoreVersion(version)
                                        }}
                                    >
                                        {translate('components.steps.storyboard.script.modal.a961402b')}
                                    </Button>
                                    <Button
                                        size="small"
                                        type="link"
                                        danger
                                        onClick={(e) => {
                                            e.stopPropagation()
                                            deleteVersion(version.id)
                                        }}
                                    >
                                        {translate('components.steps.storyboard.script.modal.274c0925')}
                                    </Button>
                                </div>
                            </div>
                        ))}
                    </div>
                )}
            </Drawer>

            <ImportScriptModal
                open={showImportModal}
                acceptAssetType="script"
                onOpenChange={setShowImportModal}
                onImport={handleImport}
            />
            {showReferencePicker && (
                <SelectAssetImageModal
                    open
                    type="reference"
                    onOpenChange={setShowReferencePicker}
                    onConfirm={async (items) => {
                        const scope = referenceScope.current
                        if (!scope?.projectId) return
                        setImporting(true)
                        try {
                            const result = await importStoryboardReferenceImages(
                                scope,
                                items,
                                () => referenceScope.current === scope
                            )
                            if (referenceScope.current !== scope) return
                            setScriptReferences((current) => {
                                const selected = new Map(
                                    (current ?? []).map((ref) => [String(ref.imageId ?? ref.sourceUrl), ref])
                                )
                                for (const image of result.images) {
                                    selected.set(image.id, {
                                        index: 0,
                                        name: image.promptReferenceName,
                                        imageId: image.id,
                                        sourceUrl: image.url
                                    })
                                }
                                return [...selected.values()].map((reference, index) => ({
                                    ...reference,
                                    index: index + 1
                                }))
                            })
                            if (result.failures.length) {
                                message.error(result.failures.join(translate('components.shared.9b091a81')))
                            }
                        } catch (cause) {
                            if (referenceScope.current === scope)
                                message.error(
                                    cause instanceof Error
                                        ? cause.message
                                        : translate('components.steps.storyboard.script.modal.79e3bb8e')
                                )
                        } finally {
                            if (referenceScope.current === scope) setImporting(false)
                        }
                    }}
                />
            )}
        </Modal>
    )
}

export default StoryboardScriptModal
