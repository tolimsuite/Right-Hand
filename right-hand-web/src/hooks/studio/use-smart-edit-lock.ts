'use client'

import {useTranslation} from '@/locales'
import {useEffect, useState} from 'react'
import {useCanvasProjectRuntime} from '@/components/studio/free/canvas-project-runtime-context'
import type {CanvasNodeEditLease} from '@/utils/canvas/canvas-edit-lease-manager'

export {shouldLockSmartEdit} from '@/utils/studio/smart-edit-lock'

export function useSmartEditLock(nodeId: string, enabled: boolean) {
    const translate = useTranslation()
    const runtime = useCanvasProjectRuntime()
    const acquire = runtime?.acquireNodeEditLease
    const available = !runtime || runtime.canMutate
    const workspaceId = runtime?.project?.workspace.workspaceId
    const [state, setState] = useState({key: '', ready: false, error: ''})
    const key = `${workspaceId || 'local'}:${nodeId}`
    useEffect(() => {
        if (!enabled || !available) return
        if (!acquire) return
        let active = true,
            renewing = false
        let lease: CanvasNodeEditLease | null = null
        let interval: ReturnType<typeof setInterval> | undefined
        setState({key, ready: false, error: ''})
        void acquire(nodeId)
            .then((result) => {
                if (!active) {
                    void result?.release().catch(() => undefined)
                    return
                }
                lease = result
                setState({key, ready: true, error: ''})
                if (lease)
                    interval = setInterval(() => {
                        if (renewing || !lease) return
                        renewing = true
                        void lease
                            .renew()
                            .catch(() => {
                                if (active)
                                    setState({
                                        key,
                                        ready: false,
                                        error: translate(
                                            'components.supporting.hooks.studio.use.smart.edit.lock.7f792a2b'
                                        )
                                    })
                                clearInterval(interval)
                            })
                            .finally(() => {
                                renewing = false
                            })
                    }, 5000)
            })
            .catch((error: unknown) => {
                if (active)
                    setState({
                        key,
                        ready: false,
                        error:
                            error instanceof Error
                                ? error.message
                                : translate('components.supporting.hooks.studio.use.smart.edit.lock.7665dfd5')
                    })
            })
        return () => {
            active = false
            clearInterval(interval)
            void lease?.release().catch(() => undefined)
        }
    }, [acquire, available, enabled, key, nodeId])
    const lock = runtime?.collaboration?.locks.find((item) => String(item.objectId) === nodeId)
    return {
        readOnly: !available || (Boolean(acquire) && (state.key !== key || !state.ready)),
        message: !available
            ? translate('components.supporting.hooks.studio.use.smart.edit.lock.e8186de7')
            : !acquire
              ? ''
              : state.key === key && state.error
                ? `${lock?.nickName ? translate('components.supporting.hooks.studio.use.smart.edit.lock.b1a81a79', {p0: lock.nickName ?? ''}) : ''}${state.error}`
                : state.key !== key || !state.ready
                  ? translate('components.supporting.hooks.studio.use.smart.edit.lock.f7c76da6')
                  : ''
    }
}
