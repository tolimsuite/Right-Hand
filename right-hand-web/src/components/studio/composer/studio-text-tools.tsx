'use client'

import {useTranslation} from '@/locales'
import {useEffect, useRef, useState} from 'react'
import {FileTextOutlined} from '@ant-design/icons'
import {StudioChromeIcon} from '../theme/studio-chrome-icon'
import {message} from 'antd'
import type {CanvasProjectWorkspaceRuntime} from '@/hooks/studio/use-canvas-project-workspace'
import {apiErrorMessage} from '@/utils/api-error'
import {CanvasTooltip as StudioCanvasTooltip} from '@/components/canvas/chrome/canvas-tooltip'

export function StudioTextTools({nodeId, runtime}: {nodeId: string; runtime: CanvasProjectWorkspaceRuntime}) {
    const translate = useTranslation()
    const inputRef = useRef<HTMLInputElement>(null)
    const importFlight = useRef(false)
    const requestEpoch = useRef({value: 0})
    const mounted = useRef(true)
    useEffect(() => {
        mounted.current = true
        const epoch = requestEpoch.current
        return () => {
            mounted.current = false
            epoch.value++
        }
    }, [nodeId, runtime.project?.workspace.workspaceId])
    const [importing, setImporting] = useState(false)
    return (
        <div className="studio-text-tools">
            <input
                ref={inputRef}
                className="studio-text-tools__file"
                type="file"
                accept=".txt,.md,.pdf,.docx,text/plain,text/markdown,application/pdf,application/vnd.openxmlformats-officedocument.wordprocessingml.document"
                aria-label={translate('components.studio.composer.studio.text.tools.0a9dc04d')}
                onChange={async (event) => {
                    const file = event.currentTarget.files?.[0]
                    event.currentTarget.value = ''
                    if (!file || importFlight.current || runtime.attachmentUploadDisabledReason) return
                    importFlight.current = true
                    const importEpoch = requestEpoch.current.value
                    setImporting(true)
                    try {
                        await runtime.importNodeText(nodeId, file)
                        if (mounted.current && requestEpoch.current.value === importEpoch)
                            message.success(translate('components.studio.composer.studio.text.tools.c11ca7a8'))
                    } catch (error) {
                        if (mounted.current && requestEpoch.current.value === importEpoch)
                            message.error(
                                apiErrorMessage(
                                    error,
                                    translate('components.studio.composer.studio.text.tools.17af86e9')
                                )
                            )
                    } finally {
                        importFlight.current = false
                        if (mounted.current) setImporting(false)
                    }
                }}
            />
            <StudioCanvasTooltip
                title={
                    runtime.attachmentUploadDisabledReason ||
                    (importing
                        ? translate('components.studio.composer.studio.text.tools.5e20d256')
                        : translate('components.studio.composer.studio.text.tools.0a9dc04d'))
                }
            >
                <button
                    type="button"
                    className="studio-text-tools__action"
                    disabled={Boolean(runtime.attachmentUploadDisabledReason) || importing}
                    onClick={() => inputRef.current?.click()}
                >
                    <StudioChromeIcon name="importText" fallback={<FileTextOutlined />} />{' '}
                    {importing
                        ? translate('components.studio.composer.studio.text.tools.00723b1d')
                        : translate('components.studio.composer.studio.text.tools.b8a4cb4c')}
                </button>
            </StudioCanvasTooltip>
        </div>
    )
}
