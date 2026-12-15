'use client'

import {translate as translateGlobal} from '@/locales'
import {message} from 'antd'
import {registerCharacterSettingProtectedBlots} from '@/utils/quill/character-setting-protected-blots'
import {
    type EditorChangeSource,
    type EditorSelectionRange,
    shouldRememberEditorSelection
} from '@/utils/quill/controlled-editor-sync'
import {createEditorTextSelection, type EditorTextSelectionChange} from '@/utils/quill/editor-text-selection'
import {readPromptAssetRefFromNode, registerPromptAssetRefBlot} from '@/utils/quill/prompt-asset-ref-blot'
import {registerPromptParamRefBlot} from '@/utils/quill/prompt-param-ref-blot'
import {type AsyncMountGate, createQuillSafely, shouldProceedQuillMount} from '@/utils/quill/quill-mount-guard'
import {
    findParamGroup,
    type PromptParamGroup,
    type PromptParamOption,
    type PromptParamType,
    readPromptParamRefFromNode as readParamRefFromNode
} from '@/utils/storyboard-prompt-param-ref'
import {
    deltaHasPositiveDelete,
    normalizeClipboardDelta,
    protectedEmbedMultiset,
    protectedMultisetLost,
    sanitizePastedHtml
} from './rich-text-editor-internals'


type QuillInstance = import('quill').default
type QuillCtorType = typeof import('quill').default

type MutableRef<T> = { current: T }

export interface RichTextEditorMountDeps {
    mountToken: number
    mountGate: AsyncMountGate
    getHost: () => HTMLElement | null
    getProps: () => {
        value: string
        placeholder: string
        disabled: boolean
        maxLength?: number
        lockCharacterSettingKeys: boolean
        enablePromptAssetRefs: boolean
        enablePromptParamRefs: boolean
        promptParamGroups: PromptParamGroup[]
        onTextSelectionChange?: (selection: EditorTextSelectionChange | null) => void
    }
    quillRef: MutableRef<QuillInstance | null>
    quillCtorRef: MutableRef<QuillCtorType | null>
    isReadyRef: MutableRef<boolean>
    syncingFromPropRef: MutableRef<boolean>
    lastEmittedFromLockModeRef: MutableRef<string | null>
    cleanupEditorInputListenersRef: MutableRef<(() => void) | null>
    cleanupAssetRefClickRef: MutableRef<(() => void) | null>
    lastSelectionRef: MutableRef<EditorSelectionRange | null>
    selectionRevisionRef: MutableRef<number>
    setIsComposing: (v: boolean) => void
    getPlainLen: (q: QuillInstance) => number
    getEmittedHtml: (q: QuillInstance) => string
    warnMaxLengthReached: () => void
    applyHtml: (html: string) => void
    emitModelValue: (html: string) => void
    openAssetPicker: (payload: { index: number; assetId?: string; rect: DOMRect }) => void
    openParamPicker: (payload: {
        index: number
        paramType: PromptParamType
        options: PromptParamOption[]
        key?: string
        rect: DOMRect
    }) => void
}

function nextTick(fn: () => void) {
    setTimeout(fn, 0)
}

export async function mountRichTextEditorQuill(deps: RichTextEditorMountDeps): Promise<void> {
    const {mountToken, mountGate} = deps

    try {
        const [{default: Quill}] = await Promise.all([
            import('quill'),
            import('quill/dist/quill.snow.css')
        ])

        if (
            !shouldProceedQuillMount({
                token: mountToken,
                gate: mountGate,
                container: deps.getHost()
            })
        ) {
            return
        }

        const p0 = deps.getProps()

        registerCharacterSettingProtectedBlots(Quill)
        if (p0.enablePromptAssetRefs) {
            registerPromptAssetRefBlot(Quill)
        }
        if (p0.enablePromptParamRefs) {
            registerPromptParamRefBlot(Quill)
        }
        deps.quillCtorRef.current = Quill

        const instance = createQuillSafely(
            (container) =>
                new Quill(container, {
                    theme: 'snow',
                    modules: {toolbar: false},
                    placeholder: p0.placeholder,
                    readOnly: p0.disabled
                }),
            deps.getHost()
        )
        if (!instance || !mountGate.isCurrent(mountToken)) {
            deps.quillCtorRef.current = null
            if (mountGate.isCurrent(mountToken) && !instance) {
                console.error('[RichTextEditor] Quill mount failed: invalid container')
            }
            return
        }
        deps.quillRef.current = instance
        const quill = instance

        const Delta = Quill.import('delta') as typeof import('quill-delta').default
        const editorRoot = quill.root as HTMLElement
        editorRoot.addEventListener(
            'paste',
            (e) => {
                const html = e.clipboardData?.getData('text/html')
                if (!html?.trim()) return
                e.preventDefault()
                e.stopImmediatePropagation()
                const range = quill.getSelection(true)
                if (!range) return
                const sanitized = sanitizePastedHtml(html)
                const text = e.clipboardData?.getData('text/plain') ?? ''
                const pastedDelta = quill.clipboard.convert({html: sanitized, text})
                const normalized = normalizeClipboardDelta(Delta, pastedDelta)
                quill.updateContents(
                    new Delta().retain(range.index).delete(range.length).concat(normalized),
                    'user'
                )
                quill.setSelection(range.index + normalized.length(), 0, 'silent')
                quill.scrollSelectionIntoView()
            },
            true
        )
        quill.clipboard.addMatcher(Node.ELEMENT_NODE, (node, delta) => {
            const p = deps.getProps()
            if (node instanceof HTMLElement && node.tagName === 'SPAN') {
                const DeltaCtor = Quill.import('delta') as typeof import('quill-delta').default
                if (p.enablePromptAssetRefs && node.classList.contains('scp-prompt-asset-ref')) {
                    return new DeltaCtor().insert({promptAssetRef: readPromptAssetRefFromNode(node)})
                }
                if (p.enablePromptParamRefs && node.classList.contains('scp-prompt-param-ref')) {
                    return new DeltaCtor().insert({promptParamRef: readParamRefFromNode(node)})
                }
                if (p.lockCharacterSettingKeys) {
                    if (node.classList.contains('scp-char-setting-section')) {
                        return new DeltaCtor().insert({characterSettingSection: node.textContent ?? ''})
                    }
                    if (node.classList.contains('scp-char-setting-key')) {
                        return new DeltaCtor().insert({characterSettingKey: node.textContent ?? ''})
                    }
                }
            }
            return normalizeClipboardDelta(Delta, delta)
        })

        const SILENT = Quill.sources.SILENT

        function restoreCaretAfterProtectedRollback(q: QuillInstance) {
            const len = q.getLength()
            const maxIdx = Math.max(0, len - 1)
            const clamp = (i: number) => Math.max(0, Math.min(i, maxIdx))

            const range = q.getSelection()
            if (!range || range.index < 0 || range.index >= len) {
                q.setSelection(clamp(len - 2), 0, SILENT)
                q.focus()
                return
            }

            const {index} = range
            const leafPair = q.getLeaf(index) as
                | [InstanceType<typeof import('parchment').LeafBlot>, number]
                | undefined
            if (!leafPair) {
                q.focus()
                return
            }
            const [leaf, offset] = leafPair
            const blotName = (leaf.constructor as { blotName?: string }).blotName
            if (blotName === 'characterSettingKey' || blotName === 'characterSettingSection') {
                const leafLen = typeof leaf.length === 'function' ? leaf.length() : 1
                const afterEmb = index - offset + leafLen
                q.setSelection(clamp(afterEmb), 0, SILENT)
            }
            q.focus()
        }

        let composing = false

        const setComposition = (value: boolean) => {
            composing = value
            editorRoot.toggleAttribute('data-rte-composing', value)
            deps.setIsComposing(value)
        }
        const onCompositionStart = () => setComposition(true)
        const onCompositionEnd = () => setComposition(false)
        const onBlur = () => {
            if (composing) setComposition(false)
        }

        editorRoot.addEventListener('compositionstart', onCompositionStart)
        editorRoot.addEventListener('compositionend', onCompositionEnd)
        editorRoot.addEventListener('blur', onBlur)

        let activeTextSelectionRange: EditorSelectionRange | null = null
        let selectionAnchorFrame = 0

        const emitTextSelection = () => {
            const onTextSelectionChange = deps.getProps().onTextSelectionChange
            if (!onTextSelectionChange || !activeTextSelectionRange?.length) return
            const documentText = quill.getText(0, Math.max(0, quill.getLength() - 1))
            const selection = createEditorTextSelection(
                documentText,
                activeTextSelectionRange.index,
                activeTextSelectionRange.length
            )
            if (!selection) {
                onTextSelectionChange(null)
                return
            }
            const endBounds = quill.getBounds(
                activeTextSelectionRange.index + activeTextSelectionRange.length,
                0
            )
            if (!endBounds) {
                onTextSelectionChange(null)
                return
            }
            const containerRect = quill.container.getBoundingClientRect()
            onTextSelectionChange({
                selection,
                anchor: {
                    left: containerRect.left + endBounds.left,
                    top: containerRect.top + endBounds.top,
                    bottom: containerRect.top + endBounds.bottom
                }
            })
        }

        const refreshSelectionAnchor = () => {
            if (!activeTextSelectionRange?.length || selectionAnchorFrame) return
            selectionAnchorFrame = window.requestAnimationFrame(() => {
                selectionAnchorFrame = 0
                emitTextSelection()
            })
        }

        const onSelectionChange = (
            range: EditorSelectionRange | null,
            _oldRange: EditorSelectionRange | null,
            source: EditorChangeSource
        ) => {
            if (
                range?.length === 0 &&
                source !== 'user' &&
                !deps.syncingFromPropRef.current &&
                activeTextSelectionRange
            ) {
                activeTextSelectionRange = null
                deps.getProps().onTextSelectionChange?.(null)
            }
            if (source === 'user') deps.selectionRevisionRef.current += 1
            const event = {range, source, syncingInternally: deps.syncingFromPropRef.current}
            if (!shouldRememberEditorSelection(event)) return
            deps.lastSelectionRef.current = {index: event.range.index, length: event.range.length}
            const onTextSelectionChange = deps.getProps().onTextSelectionChange
            if (!onTextSelectionChange) return
            if (event.range.length === 0) {
                activeTextSelectionRange = null
                onTextSelectionChange(null)
                return
            }
            activeTextSelectionRange = {index: event.range.index, length: event.range.length}
            emitTextSelection()
        }
        quill.on('selection-change', onSelectionChange)
        editorRoot.addEventListener('scroll', refreshSelectionAnchor, {passive: true})
        window.addEventListener('scroll', refreshSelectionAnchor, true)
        window.addEventListener('resize', refreshSelectionAnchor)

        deps.cleanupEditorInputListenersRef.current = () => {
            if (selectionAnchorFrame) window.cancelAnimationFrame(selectionAnchorFrame)
            editorRoot.removeEventListener('compositionstart', onCompositionStart)
            editorRoot.removeEventListener('compositionend', onCompositionEnd)
            editorRoot.removeEventListener('blur', onBlur)
            editorRoot.removeEventListener('scroll', refreshSelectionAnchor)
            window.removeEventListener('scroll', refreshSelectionAnchor, true)
            window.removeEventListener('resize', refreshSelectionAnchor)
            quill.off('selection-change', onSelectionChange)
        }

        if (p0.enablePromptAssetRefs) {
            const onAssetRefClick = (ev: MouseEvent) => {
                const target = ev.target as HTMLElement | null
                const el = target?.closest?.('.scp-prompt-asset-ref') as HTMLElement | null
                if (!el || !deps.quillRef.current || !deps.quillCtorRef.current) return
                ev.preventDefault()
                ev.stopPropagation()
                const blot = deps.quillCtorRef.current.find(el) as { length?: () => number } | null
                if (!blot) return
                deps.openAssetPicker({
                    index: deps.quillRef.current.getIndex(blot as never),
                    assetId: el.dataset.assetId,
                    rect: el.getBoundingClientRect()
                })
            }
            editorRoot.addEventListener('click', onAssetRefClick)
            deps.cleanupAssetRefClickRef.current = () =>
                editorRoot.removeEventListener('click', onAssetRefClick)
        }

        if (p0.enablePromptParamRefs) {
            const onParamRefClick = (ev: MouseEvent) => {
                const target = ev.target as HTMLElement | null
                const el = target?.closest?.('.scp-prompt-param-ref') as HTMLElement | null
                if (!el || !deps.quillRef.current || !deps.quillCtorRef.current) return
                ev.preventDefault()
                ev.stopPropagation()
                const blot = deps.quillCtorRef.current.find(el) as { length?: () => number } | null
                if (!blot) return
                const refValue = readParamRefFromNode(el)
                const group = findParamGroup(deps.getProps().promptParamGroups, refValue.paramType)
                if (!group?.options.length) return
                deps.openParamPicker({
                    index: deps.quillRef.current.getIndex(blot as never),
                    paramType: refValue.paramType,
                    options: group.options.filter((o) => o.key !== 'none'),
                    key: refValue.key,
                    rect: el.getBoundingClientRect()
                })
            }
            editorRoot.addEventListener('click', onParamRefClick)
            const prevCleanup = deps.cleanupAssetRefClickRef.current
            deps.cleanupAssetRefClickRef.current = () => {
                prevCleanup?.()
                editorRoot.removeEventListener('click', onParamRefClick)
            }
        }

        quill.on('text-change', (change, oldDelta, source) => {
            const q = deps.quillRef.current
            if (!q) return
            if (source === 'silent') return
            if (deps.syncingFromPropRef.current) return
            if (source === 'user') {
                activeTextSelectionRange = null
                deps.getProps().onTextSelectionChange?.(null)
            }
            const p = deps.getProps()

            if (p.lockCharacterSettingKeys && source === 'user' && deltaHasPositiveDelete(change)) {
                const mb = protectedEmbedMultiset(oldDelta)
                const ma = protectedEmbedMultiset(q.getContents())
                if (mb.size > 0 && protectedMultisetLost(mb, ma)) {
                    q.setContents(oldDelta, SILENT)
                    const rolled = deps.getEmittedHtml(q)
                    deps.lastEmittedFromLockModeRef.current = rolled
                    deps.emitModelValue(rolled)
                    nextTick(() => {
                        if (deps.quillRef.current) restoreCaretAfterProtectedRollback(deps.quillRef.current)
                        message.warning(translateGlobal('components.share.editor.rich.text.editor.mount.90aa3cac'))
                    })
                    return
                }
            }

            if (p.maxLength != null && p.maxLength > 0) {
                const len = deps.getPlainLen(q)
                if (len > p.maxLength) {
                    q.setContents(oldDelta, 'silent')
                    deps.warnMaxLengthReached()
                    return
                }
            }

            const html = deps.getEmittedHtml(q)
            if (p.lockCharacterSettingKeys) {
                deps.lastEmittedFromLockModeRef.current = html
            }
            deps.emitModelValue(html)
            if (source === 'user') {
                queueMicrotask(() => {
                    const activeQuill = deps.quillRef.current
                    if (!activeQuill || deps.syncingFromPropRef.current || !activeQuill.hasFocus()) return
                    const range = activeQuill.getSelection(false)
                    if (range != null && range.index >= 0) {
                        deps.lastSelectionRef.current = {index: range.index, length: range.length}
                    }
                })
            }
        })

        if (!mountGate.isCurrent(mountToken) || !deps.quillRef.current) {
            deps.quillRef.current = null
            deps.quillCtorRef.current = null
            return
        }

        deps.applyHtml(deps.getProps().value || '')

        if (!mountGate.isCurrent(mountToken)) {
            deps.quillRef.current = null
            deps.quillCtorRef.current = null
            return
        }
        deps.isReadyRef.current = true
    } catch (err) {
        deps.cleanupEditorInputListenersRef.current?.()
        deps.cleanupEditorInputListenersRef.current = null
        deps.cleanupAssetRefClickRef.current?.()
        deps.cleanupAssetRefClickRef.current = null
        deps.quillRef.current = null
        deps.quillCtorRef.current = null
        deps.isReadyRef.current = false
        if (!mountGate.isCurrent(mountToken)) return
        const msg = err instanceof Error ? err.message : String(err)
        if (/invalid quill container/i.test(msg)) {
            console.error('[RichTextEditor] Quill mount failed:', msg)
            return
        }
        throw err
    }
}
