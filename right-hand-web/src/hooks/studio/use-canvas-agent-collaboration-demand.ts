'use client'

import {useEffect} from 'react'
import {useCanvasProjectRuntime} from '@/components/studio/free/canvas-project-runtime-context'

export function useCanvasAgentCollaborationDemand() {
    const runtime = useCanvasProjectRuntime()
    const canEdit = runtime?.canEdit === true
    const retain = runtime?.retainCanvasCollaboration
    useEffect(() => {
        if (!canEdit || !retain) return
        return retain()
    }, [canEdit, retain])
}
