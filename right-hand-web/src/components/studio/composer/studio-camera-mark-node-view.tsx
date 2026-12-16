'use client'

import {useTranslation} from '@/locales'
import type {MouseEvent} from 'react'
import {type NodeViewProps, NodeViewWrapper} from '@tiptap/react'
import {usePromptDictionary} from '@/hooks/use-prompt-dictionary'
import type {CameraMark as StudioCameraMark} from '@/utils/studio/camera-mark'
import type {StudioCameraMarkOptions} from './studio-camera-mark-extension'
import {StudioDictionaryPreview} from './studio-dictionary-preview'

function markFromAttrs(attrs: NodeViewProps['node']['attrs']): StudioCameraMark {
    return {
        id: String(attrs.id || ''),
        kind:
            attrs.kind === 'technique' || attrs.kind === 'shot_size' || attrs.kind === 'camera_angle'
                ? attrs.kind
                : 'motion',
        optionKey: String(attrs.optionKey || ''),
        label: String(attrs.label || ''),
        description: attrs.description || undefined
    }
}

export function StudioCameraMarkNodeView(props: NodeViewProps) {
    const translate = useTranslation()
    const mark = markFromAttrs(props.node.attrs)
    const {cameraMovementOptions, shootingTechniqueOptions, shotSizeOptions, cameraAngleOptions} = usePromptDictionary()
    const options = props.extension.options as StudioCameraMarkOptions
    const catalog =
        {
            motion: cameraMovementOptions,
            technique: shootingTechniqueOptions,
            shot_size: shotSizeOptions,
            camera_angle: cameraAngleOptions
        }[mark.kind] ?? cameraMovementOptions
    const rawUrl = String(catalog.find((item) => item.key === mark.optionKey)?.image || '').trim()

    return (
        <NodeViewWrapper
            as="span"
            className="studio-composer-mention"
            contentEditable={false}
            onClick={(event: MouseEvent<HTMLElement>) => {
                event.preventDefault()
                event.stopPropagation()
                options.onCameraMarkClick?.(mark)
            }}
        >
            <StudioDictionaryPreview
                key={rawUrl}
                url={rawUrl}
                label={translate('components.studio.composer.studio.camera.mark.node.view.9fcebed8', {
                    p0: mark.label ?? ''
                })}
                fallback={<i aria-hidden />}
            />
            <span className="studio-composer-mention__label">{mark.label}</span>
        </NodeViewWrapper>
    )
}
