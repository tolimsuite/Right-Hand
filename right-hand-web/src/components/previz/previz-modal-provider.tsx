'use client'

import {StudioWorkspaceModalProvider} from '@/components/studio/shell/studio-workspace-modal-provider'
import type {ReactNode} from 'react'

export function PrevizModalProvider({children}: {children: ReactNode}) {
    return (
        <StudioWorkspaceModalProvider rootClassName="pv-modal create-flow-modal">
            {children}
        </StudioWorkspaceModalProvider>
    )
}
