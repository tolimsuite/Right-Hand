import type {NodeData, NodeKind} from '@/types'
import {translate as translateGlobal} from '@/locales'
import type {StudioEmptyPresetId} from './node-empty-next-steps'

export interface StudioEmptyPresetNode {
    role: string
    kind: NodeKind
    offset: {x: number; y: number}
    data: Partial<NodeData>
}

export interface StudioEmptyPreset {
    id: StudioEmptyPresetId
    anchorKind: NodeKind
    anchorRole: string
    anchorPatch?: Partial<NodeData>
    nodes: readonly StudioEmptyPresetNode[]
    edges: ReadonlyArray<{sourceRole: string; targetRole: string}>
    selectRole: string
    sourceScriptRole?: string
}

const copy = (key: string) => translateGlobal(`components.utils.studio.empty.presets.${key}`)

function sampleSourceImage(): string {
    const label = copy('86d781fd').replaceAll('&', '&amp;').replaceAll('<', '&lt;').replaceAll('>', '&gt;')
    const svg = `<svg xmlns="http://www.w3.org/2000/svg" width="640" height="420" viewBox="0 0 640 420"><defs><linearGradient id="sky" x1="0" y1="0" x2="1" y2="1"><stop stop-color="#60708d"/><stop offset="1" stop-color="#c9a77d"/></linearGradient></defs><rect width="640" height="420" fill="url(#sky)"/><circle cx="500" cy="92" r="54" fill="#fff2c4" opacity=".8"/><path d="M0 310 135 190l92 82 96-150 112 142 92-92 113 138v110H0Z" fill="#26364d" opacity=".84"/><text x="28" y="384" fill="#fff" font-family="Arial,sans-serif" font-size="22" opacity=".88">${label}</text></svg>`
    return `data:image/svg+xml;charset=utf-8,${encodeURIComponent(svg)}`
}

function buildStudioEmptyPresets(): Record<StudioEmptyPresetId, StudioEmptyPreset> {
    const imageToPrompt = copy('9050471a')
    const sampleScript = copy('c47acefd')
    return {
        'text-to-video': {
            id: 'text-to-video',
            anchorKind: 'text',
            anchorRole: 'text',
            anchorPatch: {emptyNextStepConsumed: true},
            nodes: [
                {
                    role: 'video',
                    kind: 'video',
                    offset: {x: 370, y: 0},
                    data: {title: copy('1cf4d965'), prompt: copy('02182fa6'), status: 'empty'}
                }
            ],
            edges: [{sourceRole: 'text', targetRole: 'video'}],
            selectRole: 'video'
        },
        'image-to-prompt': {
            id: 'image-to-prompt',
            anchorKind: 'text',
            anchorRole: 'text',
            anchorPatch: {
                title: copy('6c947036'),
                prompt: imageToPrompt,
                status: 'empty',
                mediaKind: 'text',
                emptyNextStepConsumed: true
            },
            nodes: [
                {
                    role: 'image',
                    kind: 'image',
                    offset: {x: -330, y: 0},
                    data: {title: copy('036935c0'), imagePurpose: 'reference', status: 'empty'}
                }
            ],
            edges: [{sourceRole: 'image', targetRole: 'text'}],
            selectRole: 'text'
        },
        'text-to-audio': {
            id: 'text-to-audio',
            anchorKind: 'text',
            anchorRole: 'text',
            anchorPatch: {emptyNextStepConsumed: true},
            nodes: [
                {
                    role: 'audio',
                    kind: 'voice',
                    offset: {x: 370, y: 0},
                    data: {title: copy('b92a6b69'), prompt: copy('08655d62'), status: 'empty'}
                }
            ],
            edges: [{sourceRole: 'text', targetRole: 'audio'}],
            selectRole: 'audio'
        },
        'image-to-image': {
            id: 'image-to-image',
            anchorKind: 'image',
            anchorRole: 'target',
            anchorPatch: {
                title: copy('e58cf130'),
                imagePurpose: 'generic',
                prompt: copy('270847d7'),
                status: 'empty',
                emptyNextStepConsumed: true
            },
            nodes: [
                {
                    role: 'source',
                    kind: 'image',
                    offset: {x: -330, y: 0},
                    data: {title: copy('8a88562f'), imagePurpose: 'reference', status: 'empty'}
                }
            ],
            edges: [{sourceRole: 'source', targetRole: 'target'}],
            selectRole: 'target'
        },
        'image-hd': {
            id: 'image-hd',
            anchorKind: 'image',
            anchorRole: 'target',
            anchorPatch: {
                title: copy('70b26cf9'),
                imagePurpose: 'hd',
                prompt: copy('5f592c7c'),
                status: 'empty',
                emptyNextStepConsumed: true
            },
            nodes: [
                {
                    role: 'source',
                    kind: 'image',
                    offset: {x: -330, y: 0},
                    data: {
                        title: copy('2cc11d96'),
                        imagePurpose: 'reference',
                        mediaKind: 'image',
                        mediaUrl: sampleSourceImage(),
                        mediaAspectRatio: 640 / 420,
                        resultSummary: copy('83e5bdd8'),
                        status: 'success'
                    }
                }
            ],
            edges: [{sourceRole: 'source', targetRole: 'target'}],
            selectRole: 'target'
        },
        'image-to-video': {
            id: 'image-to-video',
            anchorKind: 'video',
            anchorRole: 'video',
            anchorPatch: {
                title: copy('50a2e36d'),
                prompt: copy('a1d0f41b'),
                status: 'empty',
                emptyNextStepConsumed: true
            },
            nodes: [
                {
                    role: 'image',
                    kind: 'image',
                    offset: {x: -330, y: 0},
                    data: {title: copy('323c7eb7'), imagePurpose: 'reference', status: 'empty'}
                }
            ],
            edges: [{sourceRole: 'image', targetRole: 'video'}],
            selectRole: 'video'
        },
        'first-frame-to-video': {
            id: 'first-frame-to-video',
            anchorKind: 'video',
            anchorRole: 'video',
            anchorPatch: {
                title: copy('99852c38'),
                prompt: copy('7b9a381d'),
                status: 'empty',
                emptyNextStepConsumed: true
            },
            nodes: [
                {
                    role: 'first',
                    kind: 'image',
                    offset: {x: -330, y: 0},
                    data: {title: copy('d4fc35fa'), imagePurpose: 'storyboard', status: 'empty'}
                }
            ],
            edges: [{sourceRole: 'first', targetRole: 'video'}],
            selectRole: 'video'
        },
        'first-last-frame-to-video': {
            id: 'first-last-frame-to-video',
            anchorKind: 'video',
            anchorRole: 'video',
            anchorPatch: {
                title: copy('f137d9af'),
                prompt: copy('d1958c8f'),
                generationOptions: {endFrameEnabled: true},
                status: 'empty',
                emptyNextStepConsumed: true
            },
            nodes: [
                {
                    role: 'first',
                    kind: 'image',
                    offset: {x: -330, y: -105},
                    data: {title: copy('d4fc35fa'), imagePurpose: 'storyboard', status: 'empty'}
                },
                {
                    role: 'last',
                    kind: 'image',
                    offset: {x: -330, y: 105},
                    data: {title: copy('2416d173'), imagePurpose: 'storyboard', status: 'empty'}
                }
            ],
            edges: [
                {sourceRole: 'first', targetRole: 'video'},
                {sourceRole: 'last', targetRole: 'video'}
            ],
            selectRole: 'video'
        },
        'audio-image-to-video': {
            id: 'audio-image-to-video',
            anchorKind: 'voice',
            anchorRole: 'audio',
            anchorPatch: {emptyNextStepConsumed: true},
            nodes: [
                {
                    role: 'image',
                    kind: 'image',
                    offset: {x: 0, y: 370},
                    data: {title: copy('094a22b8'), imagePurpose: 'reference', status: 'empty'}
                },
                {
                    role: 'video',
                    kind: 'video',
                    offset: {x: 370, y: 70},
                    data: {title: copy('bd9133f3'), prompt: copy('891aca4d'), status: 'empty'}
                }
            ],
            edges: [
                {sourceRole: 'audio', targetRole: 'video'},
                {sourceRole: 'image', targetRole: 'video'}
            ],
            selectRole: 'video'
        },
        'script-to-storyboard': {
            id: 'script-to-storyboard',
            anchorKind: 'storyboard_script',
            anchorRole: 'storyboard',
            anchorPatch: {
                title: copy('5d8f5aec'),
                prompt: copy('0687625c'),
                status: 'empty',
                mediaKind: 'text',
                emptyNextStepConsumed: true
            },
            nodes: [
                {
                    role: 'script',
                    kind: 'text',
                    offset: {x: -370, y: 0},
                    data: {title: copy('cc7f8df0'), documentContent: sampleScript, mediaKind: 'text', status: 'success'}
                }
            ],
            edges: [{sourceRole: 'script', targetRole: 'storyboard'}],
            selectRole: 'storyboard',
            sourceScriptRole: 'script'
        },
        'characters-to-storyboard': {
            id: 'characters-to-storyboard',
            anchorKind: 'storyboard_script',
            anchorRole: 'storyboard',
            anchorPatch: {
                title: copy('c1c2d7fa'),
                prompt: copy('26e21980'),
                status: 'empty',
                mediaKind: 'text',
                emptyNextStepConsumed: true
            },
            nodes: [
                {
                    role: 'character-a',
                    kind: 'image',
                    offset: {x: -330, y: -105},
                    data: {title: copy('4fbbecf0'), imagePurpose: 'character', status: 'empty'}
                },
                {
                    role: 'character-b',
                    kind: 'image',
                    offset: {x: -330, y: 105},
                    data: {title: copy('8f613691'), imagePurpose: 'character', status: 'empty'}
                }
            ],
            edges: [
                {sourceRole: 'character-a', targetRole: 'storyboard'},
                {
                    sourceRole: 'character-b',
                    targetRole: 'storyboard'
                }
            ],
            selectRole: 'storyboard'
        }
    }
}

export const STUDIO_EMPTY_PRESETS = Object.defineProperties(
    {},
    Object.fromEntries(
        (Object.keys(buildStudioEmptyPresets()) as StudioEmptyPresetId[]).map((id) => [
            id,
            {
                enumerable: true,
                get: () => buildStudioEmptyPresets()[id]
            }
        ])
    )
) as Record<StudioEmptyPresetId, StudioEmptyPreset>
