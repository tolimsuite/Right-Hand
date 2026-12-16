import type {NodeKind} from '@/types'
import {translate as translateGlobal} from '@/locales'

export type StudioEmptyPresetId =
    | 'text-to-video'
    | 'image-to-prompt'
    | 'text-to-audio'
    | 'image-to-image'
    | 'image-hd'
    | 'image-to-video'
    | 'first-frame-to-video'
    | 'first-last-frame-to-video'
    | 'audio-image-to-video'
    | 'script-to-storyboard'
    | 'characters-to-storyboard'

export type StudioNodeEmptyNextStepAction =
    | {type: 'enter-text-rich-edit'}
    | {type: 'apply-preset'; presetId: StudioEmptyPresetId}
    | {type: 'upload-then-link-img2img'}
    | {type: 'open-storyboard-workflow'}

export interface StudioNodeEmptyNextStep {
    id: string
    label: string
    action: StudioNodeEmptyNextStepAction
}

const NEXT_STEP_SPECS: Partial<
    Record<
        NodeKind,
        ReadonlyArray<{
            id: string
            labelKey: string
            action: StudioNodeEmptyNextStepAction
        }>
    >
> = {
    text: [
        {
            id: 'write',
            labelKey: 'components.utils.studio.node.empty.next.steps.d1062f89',
            action: {type: 'enter-text-rich-edit'}
        },
        {
            id: 'text-video',
            labelKey: 'components.utils.studio.node.empty.next.steps.1cf4d965',
            action: {type: 'apply-preset', presetId: 'text-to-video'}
        },
        {
            id: 'image-prompt',
            labelKey: 'components.utils.studio.node.empty.next.steps.6c947036',
            action: {type: 'apply-preset', presetId: 'image-to-prompt'}
        },
        {
            id: 'text-audio',
            labelKey: 'components.utils.studio.node.empty.next.steps.b92a6b69',
            action: {type: 'apply-preset', presetId: 'text-to-audio'}
        }
    ],
    image: [
        {
            id: 'image-image',
            labelKey: 'components.utils.studio.node.empty.next.steps.e58cf130',
            action: {type: 'upload-then-link-img2img'}
        },
        {
            id: 'image-hd',
            labelKey: 'components.utils.studio.node.empty.next.steps.70b26cf9',
            action: {type: 'apply-preset', presetId: 'image-hd'}
        }
    ],
    video: [
        {
            id: 'image-video',
            labelKey: 'components.utils.studio.node.empty.next.steps.50a2e36d',
            action: {type: 'apply-preset', presetId: 'image-to-video'}
        },
        {
            id: 'first-video',
            labelKey: 'components.utils.studio.node.empty.next.steps.99852c38',
            action: {type: 'apply-preset', presetId: 'first-frame-to-video'}
        },
        {
            id: 'first-last-video',
            labelKey: 'components.utils.studio.node.empty.next.steps.f137d9af',
            action: {type: 'apply-preset', presetId: 'first-last-frame-to-video'}
        }
    ],
    voice: [
        {
            id: 'audio-video',
            labelKey: 'components.utils.studio.node.empty.next.steps.bd9133f3',
            action: {type: 'apply-preset', presetId: 'audio-image-to-video'}
        }
    ],
    storyboard_script: [
        {
            id: 'write-storyboard',
            labelKey: 'components.utils.studio.node.empty.next.steps.66d8f505',
            action: {type: 'open-storyboard-workflow'}
        },
        {
            id: 'script-storyboard',
            labelKey: 'components.utils.studio.node.empty.next.steps.5d8f5aec',
            action: {type: 'apply-preset', presetId: 'script-to-storyboard'}
        },
        {
            id: 'characters-storyboard',
            labelKey: 'components.utils.studio.node.empty.next.steps.c1c2d7fa',
            action: {type: 'apply-preset', presetId: 'characters-to-storyboard'}
        }
    ]
}

export function studioNodeEmptyNextSteps(kind: NodeKind): readonly StudioNodeEmptyNextStep[] {
    return (NEXT_STEP_SPECS[kind] ?? []).map(({labelKey, ...step}) => ({
        ...step,
        label: translateGlobal(labelKey)
    }))
}
