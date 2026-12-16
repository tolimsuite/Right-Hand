'use client'

import {useTranslation} from '@/locales'
import {useRef} from 'react'
import {CloudUploadOutlined} from '@ant-design/icons'
import {useUiStore as useStudioUiStore} from '@/stores/canvas/ui'
import type {CanvasNode as StudioCanvasNode} from '@/types'
import {upsertComposerRef} from '@/utils/studio/composer-refs'
import {createTrackedObjectUrl} from '@/utils/object-url'
import {StudioComposerChip} from './studio-composer-chip'
import {StudioComposerFrame} from './studio-composer-frame'

export function StudioDirectorComposer({node}: {node: StudioCanvasNode}) {
    const translate = useTranslation()
    const inputRef = useRef<HTMLInputElement>(null)
    const updateNodeData = useStudioUiStore((state) => state.updateNodeData)
    return (
        <>
            <StudioComposerFrame
                node={node}
                placeholder={translate('components.studio.composer.studio.director.composer.164a003f')}
                bottomLeft={
                    <StudioComposerChip
                        icon={<CloudUploadOutlined />}
                        label={translate('components.studio.composer.studio.director.composer.8394d9a1')}
                        arrow={false}
                        onClick={() => inputRef.current?.click()}
                    />
                }
            />
            <input
                ref={inputRef}
                hidden
                type="file"
                accept="image/*"
                onChange={(event) => {
                    const file = event.target.files?.[0]
                    if (!file) return
                    const previewUrl = createTrackedObjectUrl(file)
                    updateNodeData(node.id, {
                        prompt: translate('components.studio.composer.studio.director.composer.e726ff21', {
                            p0: file.name ?? ''
                        }),
                        composerRefs: upsertComposerRef(node.data.composerRefs, {
                            id: `upload:${file.name}:${file.lastModified}`,
                            kind: 'upload',
                            title: file.name,
                            mediaKind: 'image',
                            previewUrl,
                            channel: 'attachment'
                        })
                    })
                    event.target.value = ''
                }}
            />
        </>
    )
}
