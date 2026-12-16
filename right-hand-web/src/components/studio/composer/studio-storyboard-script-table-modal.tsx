'use client'

import {translate as translateGlobal, useTranslation} from '@/locales'
import {useState} from 'react'
import {Button, Input, InputNumber, Modal, Space} from 'antd'
import type {
    CanvasNode as StudioCanvasNode,
    StoryboardDialogueItem as StudioStoryboardDialogueItem,
    StoryboardTableRow as StudioStoryboardTableRow
} from '@/types'
import {STUDIO_STORYBOARD_NARRATOR_SPEAKER_ID} from '@/utils/studio/studio-compatibility'

const DIALOGUE_SEPARATOR_PATTERN = /[:：]/

export function StudioStoryboardScriptTableModal({
    open,
    node,
    onClose,
    onSave
}: {
    open: boolean
    node: StudioCanvasNode
    onClose: () => void
    onSave: (rows: StudioStoryboardTableRow[]) => void
}) {
    const translate = useTranslation()
    const [rows, setRows] = useState<StudioStoryboardTableRow[]>(() => rowsFromNode(node))

    const patchRow = (id: string, patch: Partial<StudioStoryboardTableRow>) => {
        setRows((current) => current.map((row) => (row.id === id ? {...row, ...patch} : row)))
    }
    const addRow = () => setRows((current) => [...current, createRow(current.length + 1)])

    return (
        <Modal
            open={open}
            width="100%"
            title={translate('components.studio.composer.studio.storyboard.script.table.modal.235445aa', {
                p0: node.data.title ?? ''
            })}
            footer={null}
            style={{top: 0, maxWidth: '100vw', paddingBottom: 0}}
            className="create-flow-modal studio-storyboard-table-modal"
            onCancel={onClose}
        >
            <div className="studio-storyboard-table">
                <div className="studio-storyboard-table__toolbar">
                    <span>{translate('components.studio.composer.studio.storyboard.script.table.modal.5454ebbf')}</span>
                    <Button onClick={addRow}>
                        {translate('components.studio.composer.studio.storyboard.script.table.modal.c6a5317a')}
                    </Button>
                </div>
                <div className="studio-storyboard-table__grid">
                    <header>
                        <span>
                            {translate('components.studio.composer.studio.storyboard.script.table.modal.c99a548e')}
                        </span>
                        <span>
                            {translate('components.studio.composer.studio.storyboard.script.table.modal.d56da378')}
                        </span>
                        <span>
                            {translate('components.studio.composer.studio.storyboard.script.table.modal.a0a3ea15')}
                        </span>
                        <span>
                            {translate('components.studio.composer.studio.storyboard.script.table.modal.5a5972d6')}
                        </span>
                        <span>
                            {translate('components.studio.composer.studio.storyboard.script.table.modal.1e1d27b2')}
                        </span>
                        <span>
                            {translate('components.studio.composer.studio.storyboard.script.table.modal.a32233bb')}
                        </span>
                        <span>
                            {translate('components.studio.composer.studio.storyboard.script.table.modal.6e0af0ad')}
                        </span>
                        <span>
                            {translate('components.studio.composer.studio.storyboard.script.table.modal.89508d9b')}
                        </span>
                        <span>
                            {translate('components.studio.composer.studio.storyboard.script.table.modal.bde9d36c')}
                        </span>
                        <span>
                            {translate('components.studio.composer.studio.storyboard.script.table.modal.e08c7e4a')}
                        </span>
                        <span>
                            {translate('components.studio.composer.studio.storyboard.script.table.modal.a96c09ca')}
                        </span>
                    </header>
                    {rows.map((row) => (
                        <div key={row.id}>
                            <Input
                                value={row.shot}
                                onChange={(event) => patchRow(row.id, {shot: event.target.value})}
                            />
                            <Input
                                value={row.shotSize}
                                onChange={(event) => patchRow(row.id, {shotSize: event.target.value})}
                            />
                            <Input.TextArea
                                autoSize={{minRows: 2, maxRows: 5}}
                                value={row.description}
                                onChange={(event) => patchRow(row.id, {description: event.target.value})}
                            />
                            <Input.TextArea
                                autoSize={{minRows: 2, maxRows: 5}}
                                value={row.lighting}
                                onChange={(event) => patchRow(row.id, {lighting: event.target.value})}
                            />
                            <Input.TextArea
                                autoSize={{minRows: 2, maxRows: 6}}
                                value={dialogueToText(row.dialogue)}
                                placeholder={translate(
                                    'components.studio.composer.studio.storyboard.script.table.modal.21eee565'
                                )}
                                onChange={(event) =>
                                    patchRow(row.id, {dialogue: dialogueFromText(event.target.value, row.id)})
                                }
                            />
                            <Input.TextArea
                                autoSize={{minRows: 2, maxRows: 5}}
                                value={row.soundEffect}
                                onChange={(event) => patchRow(row.id, {soundEffect: event.target.value})}
                            />
                            <Input.TextArea
                                autoSize={{minRows: 2, maxRows: 5}}
                                value={row.cameraMovement}
                                onChange={(event) => patchRow(row.id, {cameraMovement: event.target.value})}
                            />
                            <Space.Compact>
                                <InputNumber
                                    min={0.5}
                                    max={120}
                                    step={0.5}
                                    value={row.duration}
                                    onChange={(value) => patchRow(row.id, {duration: Number(value) || 1})}
                                />
                                <Button disabled tabIndex={-1}>
                                    {translate(
                                        'components.studio.composer.studio.storyboard.script.table.modal.5de8eb9e'
                                    )}
                                </Button>
                            </Space.Compact>
                            <Input.TextArea
                                autoSize={{minRows: 2, maxRows: 6}}
                                value={row.finalPrompt}
                                onChange={(event) => patchRow(row.id, {finalPrompt: event.target.value})}
                            />
                            <Input.TextArea
                                autoSize={{minRows: 2, maxRows: 6}}
                                value={row.motionPrompt}
                                onChange={(event) => patchRow(row.id, {motionPrompt: event.target.value})}
                            />
                            <Button
                                danger
                                type="text"
                                onClick={() => setRows((current) => current.filter((item) => item.id !== row.id))}
                            >
                                {translate('components.studio.composer.studio.storyboard.script.table.modal.274c0925')}
                            </Button>
                        </div>
                    ))}
                </div>
                <footer>
                    <Button onClick={onClose}>
                        {translate('components.studio.composer.studio.storyboard.script.table.modal.000894d0')}
                    </Button>
                    <Button type="primary" disabled={!rows.length} onClick={() => onSave(rows)}>
                        {translate('components.studio.composer.studio.storyboard.script.table.modal.d52eb3b4')}
                    </Button>
                </footer>
            </div>
        </Modal>
    )
}

export function storyboardRowsToPrompt(rows: StudioStoryboardTableRow[]): string {
    return rows
        .map((row) =>
            [
                row.shot || translateGlobal('components.studio.composer.studio.storyboard.script.table.modal.292e280c'),
                row.shotSize ||
                    translateGlobal('components.studio.composer.studio.storyboard.script.table.modal.784c644b'),
                row.description ||
                    translateGlobal('components.studio.composer.studio.storyboard.script.table.modal.0c72f5ab'),
                row.lighting
                    ? translateGlobal('components.studio.composer.studio.storyboard.script.table.modal.007283b6', {
                          p0: row.lighting ?? ''
                      })
                    : '',
                row.dialogue.length
                    ? translateGlobal('components.studio.composer.studio.storyboard.script.table.modal.86250da1', {
                          p0:
                              dialogueToText(row.dialogue).replace(
                                  /\n/g,
                                  translateGlobal('components.shared.9b091a81')
                              ) ?? ''
                      })
                    : '',
                row.soundEffect
                    ? translateGlobal('components.studio.composer.studio.storyboard.script.table.modal.f8db34fd', {
                          p0: row.soundEffect ?? ''
                      })
                    : '',
                row.cameraMovement
                    ? translateGlobal('components.studio.composer.studio.storyboard.script.table.modal.2af40560', {
                          p0: row.cameraMovement ?? ''
                      })
                    : '',
                translateGlobal('components.studio.composer.studio.storyboard.script.table.modal.931659a2', {
                    p0: (row.duration || 1) ?? ''
                }),
                row.finalPrompt
                    ? translateGlobal('components.studio.composer.studio.storyboard.script.table.modal.df9f8f32', {
                          p0: row.finalPrompt ?? ''
                      })
                    : '',
                row.motionPrompt
                    ? translateGlobal('components.studio.composer.studio.storyboard.script.table.modal.81924ec8', {
                          p0: row.motionPrompt ?? ''
                      })
                    : ''
            ]
                .filter(Boolean)
                .join('｜')
        )
        .join('\n')
}

function rowsFromNode(node: StudioCanvasNode): StudioStoryboardTableRow[] {
    const stored = node.data.storyboardRows
    if (Array.isArray(stored)) {
        const normalized = stored.flatMap((value, index) => {
            if (!value || typeof value !== 'object') return []
            const row = value as Partial<StudioStoryboardTableRow> & {title?: unknown}
            const descriptionParts = [row.title, row.description]
                .map((item) => String(item || '').trim())
                .filter(Boolean)
            return [
                {
                    id: String(row.id || `row-${index + 1}`),
                    shot: String(
                        row.shot ||
                            translateGlobal(
                                'components.studio.composer.studio.storyboard.script.table.modal.71f26509',
                                {p0: index + 1}
                            )
                    ),
                    duration: Number(row.duration) > 0 ? Number(row.duration) : 3,
                    description:
                        descriptionParts.length > 1
                            ? translateGlobal(
                                  'components.studio.composer.studio.storyboard.script.table.modal.376c2438',
                                  {
                                      p0: descriptionParts[0],
                                      p1: descriptionParts[1]
                                  }
                              )
                            : (descriptionParts[0] ?? ''),
                    shotSize: String(row.shotSize || ''),
                    lighting: String(row.lighting || ''),
                    dialogue: Array.isArray(row.dialogue) ? row.dialogue : [],
                    soundEffect: String(row.soundEffect || ''),
                    cameraMovement: String(row.cameraMovement || ''),
                    finalPrompt: String(row.finalPrompt || ''),
                    motionPrompt: String(row.motionPrompt || ''),
                    rowColor: row.rowColor
                }
            ]
        })
        if (normalized.length) return normalized
    }
    const localText = node.data.resultSummary || (node.data.status === 'success' ? node.data.prompt : '')
    const paragraphs = String(localText || '')
        .split(/\r?\n+/)
        .map((line) => line.trim())
        .filter(Boolean)
    if (paragraphs.length) return paragraphs.map((description, index) => ({...createRow(index + 1), description}))
    return [createRow(1)]
}

function createRow(index: number): StudioStoryboardTableRow {
    return {
        id: globalThis.crypto?.randomUUID?.() || `row-${Date.now()}-${index}`,
        shot: translateGlobal('components.studio.composer.studio.storyboard.script.table.modal.71f26509', {
            p0: index ?? ''
        }),
        shotSize: '',
        description: '',
        duration: 3,
        lighting: '',
        dialogue: [],
        soundEffect: '',
        cameraMovement: '',
        finalPrompt: '',
        motionPrompt: ''
    }
}

function dialogueToText(items: StudioStoryboardDialogueItem[]): string {
    return items
        .map((item) =>
            item.kind === 'narration'
                ? translateGlobal('components.studio.composer.studio.storyboard.script.table.modal.12099480', {
                      p0: item.content ?? ''
                  })
                : translateGlobal('components.studio.composer.studio.storyboard.script.table.modal.376c2438', {
                      p0:
                          (item.speaker ||
                              translateGlobal(
                                  'components.studio.composer.studio.storyboard.script.table.modal.f07d3c17'
                              )) ??
                          '',
                      p1: item.content ?? ''
                  })
        )
        .join('\n')
}

function dialogueFromText(value: string, rowId: string): StudioStoryboardDialogueItem[] {
    return value
        .split(/\r?\n/)
        .map((line) => line.trim())
        .filter(Boolean)
        .map((line, index) => {
            const separator = line.search(DIALOGUE_SEPARATOR_PATTERN)
            const speaker = separator >= 0 ? line.slice(0, separator).trim() : ''
            const content = separator >= 0 ? line.slice(separator + 1).trim() : line
            return speaker === STUDIO_STORYBOARD_NARRATOR_SPEAKER_ID
                ? {id: `${rowId}-dialogue-${index + 1}`, kind: 'narration' as const, content}
                : {
                      id: `${rowId}-dialogue-${index + 1}`,
                      kind: 'dialogue' as const,
                      speaker: speaker || undefined,
                      content
                  }
        })
}
