'use client'

import {translate as translateGlobal, useTranslation} from '@/locales'
import {message} from 'antd'

export function ScriptNodePreview({
                                      content,
                                      badge,
                                      viewLabel: viewLabelProp,
                                      onView
                                  }: {
    content: string
    badge?: string
    viewLabel?: string
    onView: () => void
}) {
    const translate = useTranslation()
    const viewLabel = viewLabelProp ?? translate('components.canvas.node.script.script.node.preview.4908ca45')
    return (
        <div className="script-node-preview">
            {badge ? <span className="script-node-preview__badge">{badge}</span> : null}
            <p className="script-node-preview__body">
                {content}
            </p>
            <div className="script-node-preview__fade" aria-hidden/>
            <button
                type="button"
                className="script-node-preview__view nodrag"
                onClick={(event) => {
                    event.stopPropagation()
                    onView()
                }}
            >
                {viewLabel}
            </button>
        </div>
    )
}

export async function copyScriptText(content: string, label?: string): Promise<void> {
    const resolvedLabel = label ?? translateGlobal('components.canvas.node.script.script.node.preview.39fb1497')
    if (!content.trim()) {
        message.warning(translateGlobal('components.canvas.node.script.script.node.preview.e5f06bc7', {p0: resolvedLabel}))
        return
    }
    try {
        await navigator.clipboard.writeText(content)
        message.success(translateGlobal('components.canvas.node.script.script.node.preview.2043a7f1', {p0: resolvedLabel}))
    } catch {
        message.error(translateGlobal('components.canvas.node.script.script.node.preview.5d842f6e'))
    }
}
