'use client'

import {useTranslation} from '@/locales'
import {LinkOutlined} from '@ant-design/icons'
import type {CanvasNode as StudioCanvasNode} from '@/types'

export function StudioLibraryComposer({node}: {node: StudioCanvasNode}) {
    const translate = useTranslation()
    return (
        <div className="studio-composer studio-composer--library">
            <LinkOutlined />
            <div>
                <strong>{node.data.title}</strong>
                <span>{translate('components.studio.composer.studio.library.composer.67741b41')}</span>
            </div>
        </div>
    )
}
