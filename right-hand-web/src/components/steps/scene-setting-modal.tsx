'use client'

import {useLocale, useTranslation} from '@/locales'
import type {KeyboardEvent as ReactKeyboardEvent} from 'react'
import {useEffect, useRef, useState} from 'react'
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
import type {InputRef} from 'antd'
import {Button, Drawer, Input, message, Modal, Tooltip} from 'antd'
import RichTextEditor from '@/components/share/editor/rich-text-editor'
import ImportScriptModal from './import-script-modal'
import {htmlToPlainText, isHtmlContentEmpty} from '@/utils/html-plain'
import {
    decorateCharacterSettingHtml,
    decoratePropSettingHtml,
    decorateSceneSettingHtml
} from '@/utils/character-setting-profile'
import {getLegacyAssetTitlePrefix, getLegacyAssetTitleSuffix} from '@/utils/steps/legacy-zh'
import './scene-setting-modal-styles'

interface Props {
    open: boolean
    sceneName: string
    initialContent?: string
    settingVariant?: 'scene' | 'character' | 'prop'
    promptOnly?: boolean
    editable?: boolean
    readOnlyTip?: string
    onOpenChange: (value: boolean) => void
    onSyncTitle?: (assetDisplayName: string) => void
    onSave?: (content: string) => void
    onSaveAndUpdate?: (content: string) => void
}

interface HistoryVersion {
    id: string
    content: string
    createdAt: string
}

function buildFullDisplayName(prefix: string, suffixTrimmed: string): string {
    if (!suffixTrimmed) return ''
    return prefix ? `${prefix} ${suffixTrimmed}` : suffixTrimmed
}

const maxHistorySize = 50

export function SceneSettingModal({
    open,
    sceneName,
    initialContent = '',
    settingVariant = 'scene',
    promptOnly = false,
    editable = true,
    readOnlyTip: readOnlyTipProp,
    onOpenChange,
    onSyncTitle,
    onSave,
    onSaveAndUpdate
}: Props) {
    const translate = useTranslation()
    const locale = useLocale()
    const readOnlyTip = readOnlyTipProp ?? translate('components.steps.scene.setting.modal.4e884b21')
    const titlePrefix = getLegacyAssetTitlePrefix((sceneName || '').trim(), settingVariant)

    const titleInputPlaceholder = (() => {
        const v = settingVariant
        const label =
            v === 'scene'
                ? translate('components.steps.scene.setting.modal.9b3f6f21')
                : v === 'character'
                  ? translate('components.steps.scene.setting.modal.f07d3c17')
                  : translate('components.steps.scene.setting.modal.fc405cb4')
        return translate('components.steps.scene.setting.modal.f2725bb5', {p0: label ?? ''})
    })()

    const editingNameSuffixRef = useRef('')
    const [editingNameSuffix, setEditingNameSuffixState] = useState('')
    const setEditingNameSuffix = (v: string) => {
        editingNameSuffixRef.current = v
        setEditingNameSuffixState(v)
    }

    const resolvedFullAssetName = () => buildFullDisplayName(titlePrefix, (editingNameSuffixRef.current || '').trim())

    const titleSuffixDisplay = getLegacyAssetTitleSuffix((sceneName || '').trim(), settingVariant)

    const [editingTitleField, setEditingTitleField] = useState(false)
    const titleInputRef = useRef<InputRef | null>(null)

    function startTitleEdit() {
        setEditingNameSuffix(titleSuffixDisplay)
        setEditingTitleField(true)
        requestAnimationFrame(() => {
            const root = titleInputRef.current?.nativeElement
            const el = root?.querySelector?.('input') as HTMLInputElement | undefined
            el?.focus()
            el?.select?.()
        })
    }

    function handleTitleSuffixCommit() {
        const full = resolvedFullAssetName()
        const current = (sceneName || '').trim()
        setEditingTitleField(false)
        if (!full) {
            message.warning(translate('components.steps.scene.setting.modal.9b221f0f'))
            setEditingNameSuffix(getLegacyAssetTitleSuffix(current, settingVariant))
            return
        }
        if (full === current) {
            setEditingNameSuffix(getLegacyAssetTitleSuffix(current, settingVariant))
            return
        }
        onSyncTitle?.(full)
    }

    const showSceneDualSave = settingVariant === 'scene'

    const primarySyncLabel = promptOnly
        ? translate('components.steps.scene.setting.modal.d6292d66')
        : settingVariant === 'character'
          ? translate('components.steps.scene.setting.modal.1d1c3c9a')
          : translate('components.steps.scene.setting.modal.8a90e0f0')

    const usesStructuredSettingLock =
        !promptOnly && (settingVariant === 'character' || settingVariant === 'scene' || settingVariant === 'prop')

    const settingWarmTip = (() => {
        if (promptOnly) return ''
        if (settingVariant === 'character') {
            return translate('components.steps.scene.setting.modal.f3f92628')
        }
        if (settingVariant === 'scene') {
            return translate('components.steps.scene.setting.modal.7348041b')
        }
        if (settingVariant === 'prop') {
            return translate('components.steps.scene.setting.modal.f179d7c1')
        }
        return ''
    })()

    const localContentRef = useRef(initialContent)
    const [localContent, setLocalContentState] = useState(initialContent)
    const setLocalContent = (v: string) => {
        localContentRef.current = v
        setLocalContentState(v)
    }
    const [showHistoryPanel, setShowHistoryPanel] = useState(false)
    const [showImportModal, setShowImportModal] = useState(false)
    const [selectedHistoryId, setSelectedHistoryId] = useState<string | null>(null)

    const historyStackRef = useRef<string[]>([])
    const historyIndexRef = useRef(-1)

    function saveToHistory(content: string) {
        if (historyStackRef.current[historyIndexRef.current] === content) {
            return
        }

        historyStackRef.current = historyStackRef.current.slice(0, historyIndexRef.current + 1)
        historyStackRef.current.push(content)

        if (historyStackRef.current.length > maxHistorySize) {
            historyStackRef.current.shift()
        } else {
            historyIndexRef.current = historyStackRef.current.length - 1
        }
    }

    const [historyVersions, setHistoryVersions] = useState<HistoryVersion[]>([])

    const canUndo = historyIndexRef.current > 0
    const canRedo = historyIndexRef.current < historyStackRef.current.length - 1

    useEffect(() => {
        const newVal = initialContent
        if (localContentRef.current !== newVal) {
            setLocalContent(newVal)
            if (historyStackRef.current.length === 0) {
                historyStackRef.current = [newVal]
                historyIndexRef.current = 0
            }
        }
    }, [initialContent])

    useEffect(() => {
        if (!open) {
            setEditingTitleField(false)
            setShowHistoryPanel(false)
            return
        }
        setEditingTitleField(false)
        setEditingNameSuffix(getLegacyAssetTitleSuffix((sceneName || '').trim(), settingVariant))
        const timer = window.setTimeout(() => {
            const raw = localContentRef.current || ''
            let decorated = raw
            if (usesStructuredSettingLock && settingVariant === 'character') {
                decorated = decorateCharacterSettingHtml(raw)
            } else if (usesStructuredSettingLock && settingVariant === 'scene') {
                decorated = decorateSceneSettingHtml(raw)
            } else if (usesStructuredSettingLock && settingVariant === 'prop') {
                decorated = decoratePropSettingHtml(raw)
            }
            if (decorated !== raw) {
                setLocalContent(decorated)
                saveToHistory(decorated)
            }
        }, 0)
        return () => window.clearTimeout(timer)
    }, [open])

    const handleContentChange = (value: string) => {
        setLocalContent(value)
        if (
            historyStackRef.current.length === 0 ||
            historyStackRef.current[historyIndexRef.current] !== localContentRef.current
        ) {
            saveToHistory(localContentRef.current)
        }
    }

    const handleUndo = () => {
        if (!editable) return
        if (historyIndexRef.current > 0) {
            historyIndexRef.current--
            const content = historyStackRef.current[historyIndexRef.current]
            setLocalContent(content)
        }
    }

    const handleRedo = () => {
        if (!editable) return
        if (historyIndexRef.current < historyStackRef.current.length - 1) {
            historyIndexRef.current++
            const content = historyStackRef.current[historyIndexRef.current]
            setLocalContent(content)
        }
    }

    const handleCopy = async () => {
        if (isHtmlContentEmpty(localContentRef.current)) {
            message.warning(translate('components.steps.scene.setting.modal.86b07cf5'))
            return
        }

        try {
            await navigator.clipboard.writeText(htmlToPlainText(localContentRef.current))
            message.success(translate('components.steps.scene.setting.modal.00a405d6'))
        } catch {
            message.error(translate('components.steps.scene.setting.modal.d84a4a0c'))
        }
    }

    const handleClear = () => {
        if (!editable) return
        if (isHtmlContentEmpty(localContentRef.current)) {
            return
        }

        Modal.confirm({
            title: translate('components.steps.scene.setting.modal.7e8f756b'),
            content: translate('components.steps.scene.setting.modal.55186051'),
            onOk: () => {
                setLocalContent('')
                saveToHistory('')
                message.success(translate('components.steps.scene.setting.modal.e31a8c94'))
            }
        })
    }

    const selectHistoryVersion = (version: HistoryVersion) => {
        setSelectedHistoryId(version.id)
    }

    const restoreVersion = (version: HistoryVersion) => {
        if (!editable) return
        setLocalContent(version.content)
        saveToHistory(version.content)
        message.success(translate('components.steps.scene.setting.modal.c05de1cc'))
        setShowHistoryPanel(false)
    }

    const deleteVersion = (id: string) => {
        setHistoryVersions((prev) => prev.filter((v) => v.id !== id))
        if (selectedHistoryId === id) {
            setSelectedHistoryId(null)
        }
        message.success(translate('components.steps.scene.setting.modal.aa89f19c'))
    }

    const formatTime = (time: string) => {
        const date = new Date(time)
        return date.toLocaleString(locale, {
            year: 'numeric',
            month: '2-digit',
            day: '2-digit',
            hour: '2-digit',
            minute: '2-digit'
        })
    }

    const getPreview = (content: string) => {
        const plain = htmlToPlainText(content)
        if (!plain) return translate('components.steps.scene.setting.modal.f7d248c1')
        return plain.length > 100 ? plain.substring(0, 100) + '...' : plain
    }

    const handleImport = (content: string) => {
        if (!editable) return
        setLocalContent(content)
        saveToHistory(content)
        message.success(translate('components.steps.scene.setting.modal.ff69099d'))
        setShowImportModal(false)
    }

    const handleSaveOnly = () => {
        if (!editable) return
        onSave?.(localContentRef.current)
    }

    const handleSaveAndUpdate = () => {
        if (!editable) return
        onSaveAndUpdate?.(localContentRef.current)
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
            className={`scene-setting-modal${usesStructuredSettingLock ? ' scene-setting-modal--structured' : ''}`}
            wrapClassName="create-flow-modal scene-setting-modal-wrap"
            onCancel={handleCancel}
        >
            <div className="setting-modal-shell">
                <header className="setting-modal-header">
                    <div className="modal-title-row" onMouseDown={(e) => e.stopPropagation()}>
                        {titlePrefix ? <span className="modal-title-prefix">{titlePrefix}</span> : null}
                        {editingTitleField ? (
                            <Input
                                ref={titleInputRef}
                                value={editingNameSuffix}
                                className="modal-title-input"
                                size="small"
                                variant="borderless"
                                placeholder={titleInputPlaceholder}
                                onChange={(e) => setEditingNameSuffix(e.target.value)}
                                onBlur={handleTitleSuffixCommit}
                                onPressEnter={(e) => {
                                    e.preventDefault()
                                    handleTitleSuffixCommit()
                                }}
                                onClick={(e) => e.stopPropagation()}
                            />
                        ) : (
                            <span
                                className="modal-title-editable"
                                role="button"
                                tabIndex={0}
                                title={titleSuffixDisplay || translate('components.steps.scene.setting.modal.36f2a72c')}
                                onClick={(e) => {
                                    e.stopPropagation()
                                    startTitleEdit()
                                }}
                                onKeyDown={(e: ReactKeyboardEvent) => {
                                    if (e.key !== 'Enter') return
                                    e.preventDefault()
                                    startTitleEdit()
                                }}
                            >
                                {titleSuffixDisplay || translate('components.steps.scene.setting.modal.0177fcda')}
                            </span>
                        )}
                    </div>
                    <button
                        type="button"
                        className="setting-modal-close"
                        aria-label={translate('components.steps.scene.setting.modal.5d549bfd')}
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
                                    onClick={handleUndo}
                                    disabled={!editable || !canUndo}
                                    title={translate('components.steps.scene.setting.modal.041da4d4')}
                                >
                                    <UndoOutlined />
                                    <span>{translate('components.steps.scene.setting.modal.041da4d4')}</span>
                                </button>
                                <button
                                    className="toolbar-btn"
                                    onClick={handleRedo}
                                    disabled={!editable || !canRedo}
                                    title={translate('components.steps.scene.setting.modal.57d02f90')}
                                >
                                    <RedoOutlined />
                                    <span>{translate('components.steps.scene.setting.modal.57d02f90')}</span>
                                </button>
                                <button
                                    className="toolbar-btn"
                                    onClick={handleCopy}
                                    title={translate('components.steps.scene.setting.modal.16fafb4f')}
                                >
                                    <CopyOutlined />
                                    <span>{translate('components.steps.scene.setting.modal.16fafb4f')}</span>
                                </button>
                                <button
                                    className="toolbar-btn"
                                    onClick={handleClear}
                                    disabled={!editable}
                                    title={translate('components.steps.scene.setting.modal.289268fd')}
                                >
                                    <DeleteOutlined />
                                    <span>{translate('components.steps.scene.setting.modal.289268fd')}</span>
                                </button>
                            </div>
                            <div className="toolbar-right">
                                <Button
                                    icon={<FileAddOutlined />}
                                    disabled={!editable}
                                    onClick={() => setShowImportModal(true)}
                                >
                                    {translate('components.steps.scene.setting.modal.9763634a')}
                                </Button>
                                <Button icon={<HistoryOutlined />} onClick={() => setShowHistoryPanel(true)}>
                                    {translate('components.steps.scene.setting.modal.ffc1ec94')}
                                </Button>
                            </div>
                        </div>

                        <div className="editor-container">
                            <RichTextEditor
                                value={localContent}
                                className={`script-editor${usesStructuredSettingLock ? ' script-editor--structured-setting' : ''}`}
                                placeholder={translate('components.steps.scene.setting.modal.d34a6b8e')}
                                minHeight="0"
                                maxLength={10000}
                                disabled={!editable}
                                lockCharacterSettingKeys={usesStructuredSettingLock}
                                onChange={handleContentChange}
                            />
                        </div>

                        {settingWarmTip ? (
                            <p className="setting-warm-tip" role="note">
                                {settingWarmTip}
                            </p>
                        ) : null}
                    </div>

                    <div className="modal-footer">
                        <Button onClick={handleCancel}>
                            <div className="text-gradient">
                                {translate('components.steps.scene.setting.modal.000894d0')}
                            </div>
                        </Button>
                        {showSceneDualSave ? (
                            editable ? (
                                <Button onClick={handleSaveOnly}>
                                    <div className="text-gradient">
                                        {translate('components.steps.scene.setting.modal.33537e9f')}
                                    </div>
                                </Button>
                            ) : (
                                <Tooltip title={readOnlyTip}>
                                    <span className="setting-save-disabled-tooltip">
                                        <Button disabled>
                                            <div className="text-gradient">
                                                {translate('components.steps.scene.setting.modal.33537e9f')}
                                            </div>
                                        </Button>
                                    </span>
                                </Tooltip>
                            )
                        ) : null}
                        {showSceneDualSave ? (
                            editable ? (
                                <Button type="primary" onClick={handleSaveAndUpdate}>
                                    {translate('components.steps.scene.setting.modal.5eb12e47')}
                                </Button>
                            ) : (
                                <Tooltip title={readOnlyTip}>
                                    <span className="setting-save-disabled-tooltip">
                                        <Button type="primary" disabled>
                                            {translate('components.steps.scene.setting.modal.5eb12e47')}
                                        </Button>
                                    </span>
                                </Tooltip>
                            )
                        ) : editable ? (
                            <Button type="primary" onClick={handleSaveOnly}>
                                {primarySyncLabel}
                            </Button>
                        ) : (
                            <Tooltip title={readOnlyTip}>
                                <span className="setting-save-disabled-tooltip">
                                    <Button type="primary" disabled>
                                        {primarySyncLabel}
                                    </Button>
                                </span>
                            </Tooltip>
                        )}
                    </div>
                </div>
            </div>

            <Drawer
                open={showHistoryPanel}
                onClose={() => setShowHistoryPanel(false)}
                destroyOnHidden
                placement="right"
                size={400}
                rootClassName="scene-setting-history-drawer"
                rootStyle={{pointerEvents: 'none'}}
                styles={{mask: {pointerEvents: showHistoryPanel ? 'auto' : 'none'}}}
                title={
                    <div className="drawer-title">
                        <HistoryOutlined />
                        <span>{translate('components.steps.scene.setting.modal.ffc1ec94')}</span>
                    </div>
                }
            >
                {historyVersions.length === 0 ? (
                    <div className="empty-history">
                        <FileTextOutlined className="empty-icon" />
                        <p>{translate('components.steps.scene.setting.modal.ad79e7f9')}</p>
                    </div>
                ) : (
                    <div className="history-list">
                        {historyVersions.map((version, index) => (
                            <div
                                key={version.id}
                                className={`history-item${selectedHistoryId === version.id ? ' active' : ''}`}
                                onClick={() => selectHistoryVersion(version)}
                            >
                                <div className="history-header">
                                    <span className="history-title">
                                        {translate('components.steps.scene.setting.modal.9c54b4a5', {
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
                                        {translate('components.steps.scene.setting.modal.a961402b')}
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
                                        {translate('components.steps.scene.setting.modal.274c0925')}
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
        </Modal>
    )
}

export default SceneSettingModal
