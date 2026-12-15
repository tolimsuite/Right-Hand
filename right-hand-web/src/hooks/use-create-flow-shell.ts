'use client'

import {useTranslation} from '@/locales'
import {useContext} from 'react'
import {createFlowShellContext, type CreateFlowShellContext} from '@/utils/create-flow-injection'

export function useCreateFlowShell(): CreateFlowShellContext {
    const translate = useTranslation()
    const ctx = useContext(createFlowShellContext)
    if (!ctx) {
        throw new Error(translate('components.supporting.hooks.use.create.flow.shell.045957ca'))
    }
    return ctx
}
