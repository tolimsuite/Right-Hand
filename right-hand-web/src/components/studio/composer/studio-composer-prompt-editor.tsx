'use client'

import {useTranslation} from '@/locales'
import {forwardRef, useEffect, useImperativeHandle, useMemo, useRef, useState} from 'react'
import {createPortal} from 'react-dom'
import type {MenuProps} from 'antd'
import {Dropdown, message} from 'antd'
import Document from '@tiptap/extension-document'
import HardBreak from '@tiptap/extension-hard-break'
import Paragraph from '@tiptap/extension-paragraph'
import Placeholder from '@tiptap/extension-placeholder'
import Text from '@tiptap/extension-text'
import {Extension} from '@tiptap/core'
import {Plugin} from '@tiptap/pm/state'
import type {Node as ProseMirrorNode} from '@tiptap/pm/model'
import type {EditorView} from '@tiptap/pm/view'
import {EditorContent, useEditor} from '@tiptap/react'
import type {ComposerRef as StudioComposerRef} from '@/types'
import {
    getPromptMentionOffsets as studioPromptMentionOffsets,
    parsePromptToSpans as parseStudioPromptToSpans,
    promptSpansToTiptapDoc as studioPromptSpansToTiptapDoc,
    serializePromptSpans as serializeStudioPromptSpans,
    tiptapDocToPromptSpans as tiptapDocToStudioPromptSpans
} from '@/utils/studio/composer-prompt-doc'
import {findStudioImageOrdinals} from '@/utils/studio/composer-image-order'
import {detectStudioMention} from '@/utils/studio/mention'
import {type StudioComposerMentionAttrs, StudioComposerMentionExtension} from './studio-composer-mention-extension'
import {canApplyStudioComposerPromptChange} from '@/utils/studio/prompt-character-limit'
import {type CameraMark as StudioCameraMark, cameraMarkToken as studioCameraMarkToken} from '@/utils/studio/camera-mark'
import {StudioCameraMarkExtension} from './studio-camera-mark-extension'
import {appendComposerRefInstance} from '@/utils/studio/composer-refs'
import {CanvasTooltip as StudioCanvasTooltip} from '@/components/canvas/chrome/canvas-tooltip'
import {
    confirmStudioPastedMentions,
    pasteStudioPromptText,
    studioPastedMentionCandidates,
    StudioPastedMentions,
    studioPastedMentionsAt
} from './studio-composer-pasted-mentions'

export type StudioComposerPromptEditorHandle = {
    focus: () => void
    getPrompt: () => string
    getMentionIds: () => string[]
    getMentionOffsets: () => Map<string, number[]>
    hasPastedMentions: () => boolean
    setFromPrompt: (prompt: string, refs: StudioComposerRef[]) => void
    scrollToEnd: () => void
    insertMention: (ref: StudioComposerRef, replaceQuery: boolean) => boolean
    getElement: () => HTMLElement | undefined
    hasPendingMention: () => boolean
    insertCameraMark: (mark: StudioCameraMark) => void
    replaceCameraMark: (id: string, mark: StudioCameraMark) => void
    discardPendingMention: () => string | null
    removeMentionById: (id: string) => void
}

type PendingMentionRange = {
    doc: ProseMirrorNode
    from: number
    to: number
}

type PastedMentionHover = {
    id: string
    container: HTMLElement
    rect: DOMRect
    first: boolean
}

const pastedMentionElement = (target: EventTarget | null) =>
    target instanceof Element ? target.closest<HTMLElement>('[data-studio-pasted-mention]') : null

function studioClipboardLeafText(item: ProseMirrorNode): string {
    if (item.type.name === 'studioMention') return '@' + item.attrs.label
    if (item.type.name === 'studioCameraMark') return studioCameraMarkToken(item.attrs as StudioCameraMark)
    return item.type.name === 'hardBreak' ? '\n' : ''
}

export const StudioComposerPromptEditor = forwardRef<
    StudioComposerPromptEditorHandle,
    {
        placeholder?: string
        readOnly?: boolean
        initialPrompt: string
        initialRefs: StudioComposerRef[]
        onPromptChange?: (prompt: string, mentionIds: string[]) => void
        onBlurCommit?: (prompt: string) => void
        onMentionTrigger?: (query: string, caretRect: DOMRect | null) => void
        onMentionDismiss?: () => void
        onMentionChipClick?: (attrs: StudioComposerMentionAttrs, rect: DOMRect) => void
        resolvePastedMentions?: () => StudioComposerRef[]
        resolveNumberedImages?: () => StudioComposerRef[]
        onPastedMentionsInserted?: (prompt: string, refs: StudioComposerRef[], offsets: Map<string, number[]>) => void
        onCameraMarkClick?: (mark: StudioCameraMark) => void
        onSubmit?: () => void
        onRejectedLength?: (length: number, limit: number) => void
        resolveMaxLength?: (prompt: string) => number
    }
>(function StudioComposerPromptEditor(
    {
        placeholder,
        readOnly = false,
        initialPrompt,
        initialRefs,
        onPromptChange,
        onBlurCommit,
        onMentionTrigger,
        onMentionDismiss,
        onMentionChipClick,
        resolvePastedMentions,
        resolveNumberedImages,
        onPastedMentionsInserted,
        onCameraMarkClick,
        onSubmit,
        resolveMaxLength,
        onRejectedLength
    },
    ref
) {
    const translate = useTranslation()
    const refsByIdRef = useRef(new Map(initialRefs.map((item) => [item.id, item])))
    const lastIncomingPrompt = useRef(initialPrompt)
    const applyingRef = useRef(false)
    const mountedRef = useRef(false)
    const blurSequenceRef = useRef(0)
    const pendingMentionRangeRef = useRef<PendingMentionRange | null>(null)
    const suppressMentionDetectionRef = useRef(false)
    const onPromptChangeRef = useRef(onPromptChange)
    const onBlurCommitRef = useRef(onBlurCommit)
    const onMentionTriggerRef = useRef(onMentionTrigger)
    const onMentionDismissRef = useRef(onMentionDismiss)
    const onMentionChipClickRef = useRef(onMentionChipClick)
    const resolvePastedMentionsRef = useRef(resolvePastedMentions)
    const resolveNumberedImagesRef = useRef(resolveNumberedImages)
    const onPastedMentionsInsertedRef = useRef(onPastedMentionsInserted)
    const [pastedHover, setPastedHover] = useState<PastedMentionHover | null>(null)
    const hoveredPasteId = useRef<string | null>(null)
    const onCameraMarkClickRef = useRef(onCameraMarkClick)
    const onSubmitRef = useRef(onSubmit)
    const rejectedLengthRef = useRef(onRejectedLength)
    rejectedLengthRef.current = onRejectedLength
    const resolveMaxLengthRef = useRef(resolveMaxLength)
    const placeholderRef = useRef(placeholder ?? '')
    const [contextSelection, setContextSelection] = useState<{from: number; to: number}>({from: 0, to: 0})

    useEffect(() => {
        mountedRef.current = true
        return () => {
            mountedRef.current = false
            blurSequenceRef.current += 1
        }
    }, [])

    useEffect(() => {
        onPromptChangeRef.current = onPromptChange
        onBlurCommitRef.current = onBlurCommit
        onMentionTriggerRef.current = onMentionTrigger
        onMentionDismissRef.current = onMentionDismiss
        onMentionChipClickRef.current = onMentionChipClick
        resolvePastedMentionsRef.current = resolvePastedMentions
        resolveNumberedImagesRef.current = resolveNumberedImages
        onPastedMentionsInsertedRef.current = onPastedMentionsInserted
        onCameraMarkClickRef.current = onCameraMarkClick
        onSubmitRef.current = onSubmit
        resolveMaxLengthRef.current = resolveMaxLength
    }, [
        onBlurCommit,
        onCameraMarkClick,
        onMentionChipClick,
        onMentionDismiss,
        onMentionTrigger,
        onPastedMentionsInserted,
        onPromptChange,
        onSubmit,
        resolveMaxLength,
        resolveNumberedImages,
        resolvePastedMentions
    ])

    useEffect(() => {
        refsByIdRef.current = new Map(initialRefs.map((item) => [item.id, item]))
    }, [initialRefs])

    const initialContent = useMemo(
        () => studioPromptSpansToTiptapDoc(parseStudioPromptToSpans(initialPrompt, initialRefs)),
        []
    )

    const promptLengthGuard = useMemo(
        () =>
            Extension.create({
                name: 'studioPromptLengthGuard',
                addProseMirrorPlugins() {
                    return [
                        new Plugin({
                            filterTransaction: (transaction, state) => {
                                if (!transaction.docChanged || !resolveMaxLengthRef.current) return true
                                const previousPrompt = serializeStudioPromptSpans(
                                    tiptapDocToStudioPromptSpans(state.doc.toJSON(), refsByIdRef.current)
                                )
                                const nextPrompt = serializeStudioPromptSpans(
                                    tiptapDocToStudioPromptSpans(transaction.doc.toJSON(), refsByIdRef.current)
                                )
                                const accepted = canApplyStudioComposerPromptChange(
                                    previousPrompt,
                                    nextPrompt,
                                    resolveMaxLengthRef.current
                                )
                                if (!accepted)
                                    rejectedLengthRef.current?.(
                                        nextPrompt.length,
                                        resolveMaxLengthRef.current(nextPrompt)
                                    )
                                return accepted
                            }
                        })
                    ]
                }
            }),
        []
    )

    const editor = useEditor({
        immediatelyRender: false,
        editable: !readOnly,
        extensions: [
            Document,
            Paragraph,
            Text,
            HardBreak,
            StudioPastedMentions,
            Placeholder.configure({placeholder: () => placeholderRef.current}),
            promptLengthGuard,
            StudioComposerMentionExtension.configure({
                onMentionClick: (attrs, rect) => {
                    onMentionChipClickRef.current?.(attrs, rect)
                }
            }),
            StudioCameraMarkExtension.configure({
                onCameraMarkClick: (mark) => {
                    onCameraMarkClickRef.current?.(mark)
                }
            })
        ],
        content: initialContent,
        editorProps: {
            attributes: {
                class: 'studio-composer-prompt-editor__tiptap tiptap',
                'aria-multiline': 'true'
            },
            handlePaste: (view, event, slice) => {
                if (!view.editable || !resolvePastedMentionsRef.current) return false
                const text =
                    event.clipboardData?.getData('text/plain') ||
                    slice.content.textBetween(0, slice.content.size, '\n', studioClipboardLeafText)
                if (!text) return false
                pasteText(view, text)
                return true
            },
            handleDOMEvents: {
                mousedown: (view, event) => {
                    if (!view.editable || event.button !== 0 || !pastedMentionElement(event.target)) return false
                    event.preventDefault()
                    return true
                },
                click: (view, event) => {
                    const id = pastedMentionElement(event.target)?.dataset.studioPastedMention
                    if (!view.editable || !id) return false
                    event.preventDefault()
                    confirmPaste(view, id, false)
                    return true
                }
            },
            handleKeyDown: (view, event) => {
                if (
                    view.editable &&
                    event.key === 'Tab' &&
                    !event.isComposing &&
                    !event.ctrlKey &&
                    !event.metaKey &&
                    !event.altKey
                ) {
                    const pending = studioPastedMentionsAt(view)
                    const caret = view.state.selection.from
                    const target =
                        pending.find((item) => item.id === hoveredPasteId.current) ??
                        pending.find((item) => item.from <= caret && caret < item.to) ??
                        pending[0]
                    if (target && (!event.shiftKey || target === pending[0])) {
                        event.preventDefault()
                        confirmPaste(view, target.id, event.shiftKey)
                        return true
                    }
                }
                if (event.key === 'Enter' && !event.shiftKey && !event.isComposing && onSubmitRef.current) {
                    event.preventDefault()
                    onSubmitRef.current()
                    return true
                }
                return false
            }
        },
        onUpdate: ({editor: current}) => {
            if (applyingRef.current) return
            hidePastedTooltip()
            const spans = tiptapDocToStudioPromptSpans(current.getJSON(), refsByIdRef.current)
            const prompt = serializeStudioPromptSpans(spans)
            const mentionIds = spans
                .filter((span): span is Extract<typeof span, {type: 'mention'}> => span.type === 'mention')
                .map((span) => span.ref.id)
            onPromptChangeRef.current?.(prompt, mentionIds)
            if (!suppressMentionDetectionRef.current) detectMentionTrigger(current)
        },
        onBlur: ({editor: current, event}) => {
            if (
                applyingRef.current ||
                pendingMentionRangeRef.current ||
                (event.relatedTarget instanceof Element && event.relatedTarget.closest('.studio-mention-panel'))
            )
                return
            const spans = tiptapDocToStudioPromptSpans(current.getJSON(), refsByIdRef.current)
            const prompt = serializeStudioPromptSpans(spans)
            const document = current.state.doc
            const sequence = ++blurSequenceRef.current
            const commit = onBlurCommitRef.current
            queueMicrotask(() => {
                if (
                    !mountedRef.current ||
                    current.isDestroyed ||
                    sequence !== blurSequenceRef.current ||
                    current.state.doc !== document
                )
                    return
                commit?.(prompt)
            })
        },
        onSelectionUpdate: ({editor: current}) => {
            if (!applyingRef.current && !suppressMentionDetectionRef.current) detectMentionTrigger(current)
        }
    })

    useEffect(() => {
        if (!editor) return
        let cancelled = false
        const document = editor.state.doc
        queueMicrotask(() => {
            if (cancelled || editor.isDestroyed || applyingRef.current || editor.state.doc !== document) return
            const currentSpans = tiptapDocToStudioPromptSpans(editor.getJSON(), refsByIdRef.current)
            const current = serializeStudioPromptSpans(currentSpans)
            const incomingPromptChanged = lastIncomingPrompt.current !== initialPrompt
            lastIncomingPrompt.current = initialPrompt
            if (current !== initialPrompt && !incomingPromptChanged) return
            const nextSpans = parseStudioPromptToSpans(initialPrompt, initialRefs)
            if (
                current === initialPrompt &&
                JSON.stringify([...studioPromptMentionOffsets(currentSpans)]) ===
                    JSON.stringify([...studioPromptMentionOffsets(nextSpans)])
            )
                return
            applyingRef.current = true
            try {
                hidePastedTooltip()
                pendingMentionRangeRef.current = null
                onMentionDismissRef.current?.()
                editor.commands.setContent(studioPromptSpansToTiptapDoc(nextSpans))
            } finally {
                applyingRef.current = false
            }
        })
        return () => {
            cancelled = true
        }
    }, [editor, initialPrompt, initialRefs])

    function hidePastedTooltip() {
        if (!hoveredPasteId.current) return
        hoveredPasteId.current = null
        setPastedHover(null)
    }

    function pasteText(view: EditorView, text: string) {
        pendingMentionRangeRef.current = null
        onMentionDismissRef.current?.()
        suppressMentionDetectionRef.current = true
        try {
            pasteStudioPromptText(
                view,
                text,
                resolvePastedMentionsRef.current?.() ?? [],
                resolveNumberedImagesRef.current?.()
            )
        } finally {
            suppressMentionDetectionRef.current = false
        }
    }

    function confirmPaste(view: EditorView, id: string, all: boolean) {
        const liveCandidates = studioPastedMentionCandidates(
            resolvePastedMentionsRef.current?.() ?? [],
            resolveNumberedImagesRef.current?.()
        )
        suppressMentionDetectionRef.current = true
        try {
            const added = confirmStudioPastedMentions(view, id, all, (sourceId, token) => {
                const candidate = liveCandidates.resolve(token)
                if (candidate?.id !== sourceId) return undefined
                const {ref} = appendComposerRefInstance(undefined, {...candidate, channel: 'mention'})
                return ref
            })
            if (added.length) {
                added.forEach((ref) => refsByIdRef.current.set(ref.id, ref))
                const spans = tiptapDocToStudioPromptSpans(view.state.doc.toJSON(), refsByIdRef.current)
                onPastedMentionsInsertedRef.current?.(
                    serializeStudioPromptSpans(spans),
                    added,
                    studioPromptMentionOffsets(spans)
                )
            }
            hidePastedTooltip()
            view.focus()
        } finally {
            suppressMentionDetectionRef.current = false
        }
    }

    function detectMentionTrigger(current: NonNullable<typeof editor>) {
        if (!onMentionTriggerRef.current) return
        const {selection} = current.state
        if (
            !selection.empty ||
            studioPastedMentionsAt(current.view).some(
                (item) => item.from <= selection.from && selection.from <= item.to
            )
        ) {
            pendingMentionRangeRef.current = null
            onMentionDismissRef.current?.()
            return
        }
        const {$from, from} = selection
        const textBefore = $from.parent.textBetween(0, $from.parentOffset, '\n', '\0')
        const mention = detectStudioMention(textBefore, textBefore.length)
        if (!mention) {
            pendingMentionRangeRef.current = null
            onMentionDismissRef.current?.()
            return
        }
        const start = $from.start() + mention.start
        pendingMentionRangeRef.current = {doc: current.state.doc, from: start, to: from}
        const coords = current.view.coordsAtPos(start)
        onMentionTriggerRef.current(mention.query, new DOMRect(coords.left, coords.top, 0, coords.bottom - coords.top))
    }

    useImperativeHandle(
        ref,
        () => ({
            focus: () => editor?.commands.focus(),
            getElement: () => editor?.view.dom,
            hasPendingMention: () =>
                Boolean(pendingMentionRangeRef.current && pendingMentionRangeRef.current.doc === editor?.state.doc),
            getPrompt: () => {
                if (!editor) return ''
                const spans = tiptapDocToStudioPromptSpans(editor.getJSON(), refsByIdRef.current)
                return serializeStudioPromptSpans(spans)
            },
            getMentionIds: () => {
                if (!editor) return []
                const spans = tiptapDocToStudioPromptSpans(editor.getJSON(), refsByIdRef.current)
                return spans
                    .filter((span): span is Extract<typeof span, {type: 'mention'}> => span.type === 'mention')
                    .map((span) => span.ref.id)
            },
            getMentionOffsets: () =>
                editor
                    ? studioPromptMentionOffsets(tiptapDocToStudioPromptSpans(editor.getJSON(), refsByIdRef.current))
                    : new Map(),
            hasPastedMentions: () => Boolean(editor && studioPastedMentionsAt(editor.view).length),
            setFromPrompt: (prompt, refs) => {
                if (!editor) return
                refsByIdRef.current = new Map(refs.map((item) => [item.id, item]))
                pendingMentionRangeRef.current = null
                applyingRef.current = true
                try {
                    editor.commands.setContent(studioPromptSpansToTiptapDoc(parseStudioPromptToSpans(prompt, refs)))
                } finally {
                    applyingRef.current = false
                }
            },
            scrollToEnd: () => {
                const scrolling = editor?.view.dom.parentElement
                if (!scrolling) return
                scrolling.scrollTop = scrolling.scrollHeight
            },
            insertMention: (mentionRef, replaceQuery) => {
                if (!editor?.isEditable) return false
                const {doc, selection} = editor.state
                const pending = pendingMentionRangeRef.current
                if (replaceQuery && pending?.doc !== doc) return false
                const {from, to} = replaceQuery && pending ? pending : selection
                applyingRef.current = true
                try {
                    editor.commands.insertStudioMention(
                        {
                            id: mentionRef.id,
                            label: mentionRef.title,
                            previewUrl: mentionRef.previewUrl ?? null,
                            mediaKind: mentionRef.mediaKind,
                            sourceKey: mentionRef.sourceKey ?? null
                        },
                        {from, to}
                    )
                    if (editor.state.doc === doc) return false
                    refsByIdRef.current.set(mentionRef.id, mentionRef)
                    pendingMentionRangeRef.current = null
                    return true
                } finally {
                    applyingRef.current = false
                }
            },
            discardPendingMention: () => {
                if (!editor) return null
                const pendingRange = pendingMentionRangeRef.current
                pendingMentionRangeRef.current = null
                if (pendingRange?.doc !== editor.state.doc) return null
                const pendingText = editor.state.doc.textBetween(pendingRange.from, pendingRange.to)
                if (resolveNumberedImagesRef.current && findStudioImageOrdinals(pendingText)[0]?.start === 0)
                    return null
                suppressMentionDetectionRef.current = true
                try {
                    editor.commands.deleteRange(pendingRange)
                } finally {
                    suppressMentionDetectionRef.current = false
                }
                const spans = tiptapDocToStudioPromptSpans(editor.getJSON(), refsByIdRef.current)
                return serializeStudioPromptSpans(spans)
            },
            insertCameraMark: (mark) => {
                if (!editor) return
                applyingRef.current = true
                try {
                    editor.chain().focus().insertStudioCameraMark(mark).run()
                } finally {
                    applyingRef.current = false
                }
            },
            replaceCameraMark: (id, mark) => {
                if (!editor) return
                applyingRef.current = true
                try {
                    editor.commands.replaceStudioCameraMark(id, mark)
                } finally {
                    applyingRef.current = false
                }
            },
            removeMentionById: (id) => {
                if (!editor) return
                const {doc} = editor.state
                let found: {from: number; to: number} | null = null
                doc.descendants((node, pos) => {
                    if (found) return false
                    if (node.type.name === 'studioMention' && node.attrs.id === id) {
                        found = {from: pos, to: pos + node.nodeSize}
                        return false
                    }
                    return true
                })
                if (found) {
                    editor.chain().focus().deleteRange(found).run()
                    refsByIdRef.current.delete(id)
                }
            }
        }),
        [editor]
    )

    useEffect(() => {
        editor?.setEditable(!readOnly)
    }, [editor, readOnly])

    useEffect(() => {
        placeholderRef.current = placeholder ?? ''
        if (editor && !editor.isDestroyed) editor.view.dispatch(editor.state.tr.setMeta('addToHistory', false))
    }, [editor, placeholder])

    if (!editor) return <div className="studio-composer-prompt-editor is-loading" />

    const copySelection = async (range: {from: number; to: number}) => {
        if (range.from === range.to) return false
        const text = editor.state.doc.textBetween(range.from, range.to, '\n', studioClipboardLeafText)
        try {
            if (!navigator.clipboard?.writeText) throw new Error('Clipboard API unavailable')
            await navigator.clipboard.writeText(text)
            return true
        } catch {
            editor.chain().focus().setTextSelection(range).run()
            try {
                return document.execCommand('copy')
            } catch {
                return false
            }
        }
    }

    const handleContextMenuAction: NonNullable<MenuProps['onClick']> = async ({key}) => {
        onMentionDismissRef.current?.()
        if (key === 'select-all') {
            editor.chain().focus().selectAll().run()
            return
        }
        if (key === 'copy' || key === 'cut') {
            const copied = await copySelection(contextSelection)
            if (!copied) {
                message.warning(translate('components.studio.composer.studio.composer.prompt.editor.3457f793'))
                return
            }
            if (key === 'cut') {
                editor.chain().focus().setTextSelection(contextSelection).deleteSelection().run()
            }
            return
        }
        if (key === 'paste') {
            try {
                const doc = editor.state.doc
                const text = await navigator.clipboard.readText()
                if (editor.isDestroyed || !editor.isEditable || editor.state.doc !== doc) return
                editor.chain().focus().setTextSelection(contextSelection).run()
                pasteText(editor.view, text)
            } catch {
                message.warning(translate('components.studio.composer.studio.composer.prompt.editor.1710f2c3'))
            }
        }
    }

    const hasSelection = contextSelection.from !== contextSelection.to
    const contextMenu: MenuProps = {
        items: [
            {
                key: 'copy',
                label: translate('components.studio.composer.studio.composer.prompt.editor.16fafb4f'),
                extra: 'Ctrl+C',
                disabled: !hasSelection
            },
            {
                key: 'cut',
                label: translate('components.studio.composer.studio.composer.prompt.editor.be1f1654'),
                extra: 'Ctrl+X',
                disabled: readOnly || !hasSelection
            },
            {
                key: 'paste',
                label: translate('components.studio.composer.studio.composer.prompt.editor.98713386'),
                extra: 'Ctrl+V',
                disabled: readOnly
            },
            {type: 'divider'},
            {
                key: 'select-all',
                label: translate('components.studio.composer.studio.composer.prompt.editor.3775f48b'),
                extra: 'Ctrl+A'
            }
        ],
        onClick: (info) => {
            void handleContextMenuAction(info)
        }
    }

    return (
        <Dropdown
            trigger={['contextMenu']}
            placement="bottomLeft"
            menu={contextMenu}
            classNames={{
                root: 'studio-canvas-menu-overlay studio-canvas-menu-overlay--canvas studio-composer-context-menu'
            }}
        >
            <div
                className={`studio-composer-prompt-editor${readOnly ? ' is-readonly' : ''}`}
                onContextMenuCapture={() => {
                    const {from, to} = editor.state.selection
                    setContextSelection({from, to})
                }}
                onContextMenu={(event) => event.preventDefault()}
                onScrollCapture={hidePastedTooltip}
                onMouseOver={(event) => {
                    const element = pastedMentionElement(event.target)
                    const id = element?.dataset.studioPastedMention
                    const container = element?.closest<HTMLElement>('[data-canvas-free-theme-scope]') ?? document.body
                    if (!element || !id || hoveredPasteId.current === id || !editor.isEditable) return
                    hoveredPasteId.current = id
                    setPastedHover({
                        id,
                        container,
                        rect: element.getBoundingClientRect(),
                        first: studioPastedMentionsAt(editor.view)[0]?.id === id
                    })
                }}
                onMouseOut={(event) => {
                    if (
                        pastedMentionElement(event.relatedTarget)?.dataset.studioPastedMention !==
                        hoveredPasteId.current
                    )
                        hidePastedTooltip()
                }}
            >
                <EditorContent className="studio-composer-prompt-editor__viewport" editor={editor} />
                {pastedHover
                    ? createPortal(
                          <StudioCanvasTooltip
                              open
                              placement="top"
                              title={
                                  pastedHover.first
                                      ? translate('components.studio.composer.studio.composer.prompt.editor.55f5c92d')
                                      : translate('components.studio.composer.studio.composer.prompt.editor.f22f3bd0')
                              }
                          >
                              <span
                                  aria-hidden="true"
                                  className="studio-composer-pasted-mention-anchor"
                                  style={{
                                      left: pastedHover.rect.left,
                                      top: pastedHover.rect.top,
                                      width: pastedHover.rect.width
                                  }}
                              />
                          </StudioCanvasTooltip>,
                          pastedHover.container,
                          pastedHover.id
                      )
                    : null}
            </div>
        </Dropdown>
    )
})
