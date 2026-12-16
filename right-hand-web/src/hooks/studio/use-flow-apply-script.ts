'use client'

import {useI18n, useTranslation} from '@/locales'
import {useScriptLimits} from '@/hooks/use-script-limits'
import {useCallback} from 'react'
import {message, Modal} from 'antd'
import type {EditorTextSelection} from '@/utils/quill/editor-text-selection'
import {useCreationStore} from '@/stores/canvas/creation'
import {htmlPureTextCharCount, htmlToPlainText, isHtmlContentEmpty, scriptApiTextToEditorHtml} from '@/utils/html-plain'
import {saveStoryScriptAsNewVersion} from '@/utils/story-script-version-save'
import {selectFlowStepNode as selectStudioFlowStepNode} from '@/utils/studio/flow-node-selection'
import {dispatchStudioFlowAutoPipelinePrepare} from '@/utils/studio/flow-auto-pipeline-events'
import {useStudioFlowRuntime} from '@/components/studio/flow/studio-flow-runtime-provider'

export function useStudioFlowApplyScript(projectId: number | null, episodeId: number | null) {
    const i18n = useI18n()
    const translate = useTranslation()
    const scriptLimits = useScriptLimits()
    const runtime = useStudioFlowRuntime()

    return useCallback(
        (raw: string, _references?: EditorTextSelection[]) => {
            if (!projectId) {
                message.warning(translate('components.supporting.hooks.studio.use.flow.apply.script.03bbb419'))
                return
            }
            const nextHtml = scriptApiTextToEditorHtml(raw)
            if (!nextHtml) {
                message.warning(translate('components.supporting.hooks.studio.use.flow.apply.script.9ce2fc59'))
                return
            }
            const store = useCreationStore.getState()
            const projectType = store.currentProjectType
            const maxLength = projectType === 'series' ? scriptLimits?.episodeMaxChars : scriptLimits?.movieMaxChars
            if (maxLength !== undefined && htmlPureTextCharCount(nextHtml) > maxLength) {
                message.warning(
                    translate('components.supporting.hooks.studio.use.flow.apply.script.88525bf7', {
                        p0: i18n.formatNumber(maxLength)
                    })
                )
                return
            }

            const apply = async () => {
                const scopeEpisodeId = projectType === 'movie' ? 0 : Number(episodeId ?? store.currentEpisodeId ?? 0)
                const originalText = htmlToPlainText(nextHtml)
                try {
                    await saveStoryScriptAsNewVersion({projectId, episodeId: scopeEpisodeId}, originalText, (row) => {
                        if (row?.originalText) {
                            store.updateFormData({
                                storyScript: {content: scriptApiTextToEditorHtml(String(row.originalText))}
                            })
                        } else {
                            store.updateFormData({storyScript: {content: nextHtml}})
                        }
                    })
                    await runtime?.refresh({taskIntent: 'read'})
                    selectStudioFlowStepNode('story-script')
                    dispatchStudioFlowAutoPipelinePrepare({
                        projectId,
                        episodeId: scopeEpisodeId
                    })
                    message.success(translate('components.supporting.hooks.studio.use.flow.apply.script.a5b8d7d7'))
                } catch (error) {
                    message.error(
                        error instanceof Error
                            ? error.message
                            : translate('components.supporting.hooks.studio.use.flow.apply.script.9eac4215')
                    )
                }
            }

            const currentContent = store.formData.storyScript?.content
            if (isHtmlContentEmpty(currentContent)) {
                void apply()
                return
            }
            Modal.confirm({
                title: translate('components.supporting.hooks.studio.use.flow.apply.script.a28aa848'),
                content: translate('components.supporting.hooks.studio.use.flow.apply.script.0aa2cdfb'),
                okText: translate('components.supporting.hooks.studio.use.flow.apply.script.9d5c4bd1'),
                cancelText: translate('components.supporting.hooks.studio.use.flow.apply.script.000894d0'),
                className: 'create-flow-modal',
                onOk: () => apply()
            })
        },
        [episodeId, i18n, projectId, runtime, scriptLimits, translate]
    )
}
