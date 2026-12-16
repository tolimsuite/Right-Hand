'use client'

import type {ReactNode} from 'react'
import './canvas-collapse-styles'

export function CanvasCollapse({open, children, id}: {open: boolean; children: ReactNode; id?: string}) {
    return (
        <div id={id} className={`canvas-collapse${open ? ' is-open' : ''}`} aria-hidden={!open} inert={!open}>
            <div>{children}</div>
        </div>
    )
}
