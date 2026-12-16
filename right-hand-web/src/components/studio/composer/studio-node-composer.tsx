'use client'

import {useTranslation} from '@/locales'
import type {CanvasNode as StudioCanvasNode} from '@/types'
import type {ReactNode} from 'react'
import {useUiStore as useStudioUiStore} from '@/stores/canvas/ui'
import {StudioDirectorComposer} from './studio-director-composer'
import {StudioImageComposer} from './studio-image-composer'
import {StudioLibraryComposer} from './studio-library-composer'
import {StudioScriptComposer} from './studio-script-composer'
import {StudioSimpleComposer} from './studio-simple-composer'
import {StudioSmartEditComposer} from './studio-smart-edit-composer'
import {StudioVideoComposer} from './studio-video-composer'
import {StudioAudioComposer} from './studio-audio-composer'
import {StudioVideoSubjectComposer} from './studio-video-subject-composer'
import {StudioFlowComposerRouter} from '@/components/studio/flow/composer/studio-flow-composer-router'
import './studio-composer-styles'

export function StudioNodeComposer({node}: {node: StudioCanvasNode}) {
    const translate = useTranslation()
    const studioMode = useStudioUiStore((state) => state.canvasMode)
    if (node.data.flowBinding) return <StudioFlowComposerRouter node={node} />
    let content: ReactNode = null
    switch (node.data.kind) {
        case 'smart_edit':
            content = <StudioSmartEditComposer node={node} />
            break
        case 'image':
            content = <StudioImageComposer node={node} />
            break
        case 'video':
            content = node.data.videoSubjectEdit ? (
                <StudioVideoSubjectComposer node={node} />
            ) : node.data.generationOptions?.audioFunction === 'canvas.video.soundtrack' ? (
                <StudioAudioComposer node={node} />
            ) : (
                <StudioVideoComposer node={node} />
            )
            break
        case 'storyboard_script':
            content = <StudioScriptComposer node={node} />
            break
        case 'director':
            content = <StudioDirectorComposer node={node} />
            break
        case 'style_library':
        case 'official_asset':
            content = <StudioLibraryComposer node={node} />
            break
        case 'text':
        case 'voice':
        case 'note':
            content = <StudioSimpleComposer node={node} />
            break
    }
    if (studioMode !== 'flow') return content
    return (
        <div className="studio-composer-canvas-only">
            <div className="studio-composer-canvas-only__notice">
                <strong>{translate('components.studio.composer.studio.node.composer.398d4174')}</strong>
                <span>{translate('components.studio.composer.studio.node.composer.74ce244b')}</span>
            </div>
            {content}
        </div>
    )
}
