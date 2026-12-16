'use client'

import {translate as translateGlobal} from '@/locales'
import {Modal} from 'antd'
import type {ScriptDetailByProjectRequest, ScriptDetailRow} from '@/types/business-api'
import {userScriptDetailByProject, userScriptSave} from '@/utils/business-api'
import {
    clearStoryScriptLocalSnapshot,
    flushStoryScriptAutoSave,
    getStoryScriptWriteBaseline,
    isStoryScriptConflictError,
    setStoryScriptServerBaseline
} from '@/utils/story-script-persistence'

function chooseConflictResolution(): Promise<'keep-local' | 'use-server'> {
    return new Promise((resolve) => {
        Modal.confirm({
            title: translateGlobal('components.supporting.utils.story.script.version.save.978ffac3'),
            content: translateGlobal('components.supporting.utils.story.script.version.save.0e818d64'),
            okText: translateGlobal('components.supporting.utils.story.script.version.save.3b614400'),
            cancelText: translateGlobal('components.supporting.utils.story.script.version.save.81e1f99b'),
            closable: false,
            maskClosable: false,
            onOk: () => resolve('keep-local'),
            onCancel: () => resolve('use-server')
        })
    })
}

export async function saveStoryScriptAsNewVersion(
    ctx: ScriptDetailByProjectRequest,
    originalText: string,
    applyServerContent: (row: ScriptDetailRow | null) => void
): Promise<ScriptDetailRow | null> {
    const flushResult = await flushStoryScriptAutoSave(ctx)
    if (flushResult === 'conflict') return null
    if (flushResult === 'error')
        throw new Error(translateGlobal('components.supporting.utils.story.script.version.save.87beb31f'))

    for (let attempt = 0; attempt < 3; attempt += 1) {
        try {
            const row = await userScriptSave({
                ...ctx,
                originalText,
                ...getStoryScriptWriteBaseline(ctx)
            })
            setStoryScriptServerBaseline(ctx, row)
            clearStoryScriptLocalSnapshot(ctx)
            return row
        } catch (error: unknown) {
            if (!isStoryScriptConflictError(error)) throw error

            const latest = await userScriptDetailByProject(ctx, {force: true})
            const latestText = String(latest?.originalText ?? '')
            setStoryScriptServerBaseline(ctx, latest)
            if (latestText === originalText) {
                continue
            }

            const choice = await chooseConflictResolution()
            if (choice === 'use-server') {
                clearStoryScriptLocalSnapshot(ctx)
                applyServerContent(latest)
                return null
            }
        }
    }
    throw new Error(translateGlobal('components.supporting.utils.story.script.version.save.8f931b19'))
}
