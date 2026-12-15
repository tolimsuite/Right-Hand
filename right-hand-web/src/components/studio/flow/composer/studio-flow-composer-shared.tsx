'use client'

import {useTranslation} from '@/locales'
import type {CanvasNode as StudioCanvasNode} from "@/types"

export function StudioFlowComposerHeader({
                                             node,
                                             subtitle
                                         }: {
    node: StudioCanvasNode
    subtitle?: string
}) {
    const translate = useTranslation()
    const binding = node.data.flowBinding
    return (
        <div className="studio-flow-composer__heading">
            <span>{node.data.title}</span>
            <small>{subtitle ?? binding?.step ?? translate('components.studio.flow.composer.studio.flow.composer.shared.f10a7a0b')}</small>
        </div>
    )
}
