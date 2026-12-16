import type {DirectorSceneData, NodeData, NodeKind, Skill, Template, Zone} from '@/types'
import {translate as translateGlobal} from '@/locales'
import {DEFAULT_DIRECTOR_OBSERVER_CAMERA} from '@/utils/studio/director-camera-pose'
import {createDirectorEnvironmentLights, DIRECTOR_ENVIRONMENT_COLORS} from '@/utils/studio/director-environment'

export interface StudioNodeMeta {
    labelKey: string
    shortLabelKey: string
    descriptionKey: string
    defaultPromptKey: string
    label: string
    shortLabel: string
    description: string
    color: string
    generatable: boolean
    defaultPrompt: string
}

function createStudioNodeMeta(
    input: Omit<StudioNodeMeta, 'label' | 'shortLabel' | 'description' | 'defaultPrompt'>
): StudioNodeMeta {
    const meta = {...input} as StudioNodeMeta
    Object.defineProperties(meta, {
        label: {
            enumerable: true,
            get: () => translateGlobal(input.labelKey)
        },
        shortLabel: {
            enumerable: true,
            get: () => translateGlobal(input.shortLabelKey)
        },
        description: {
            enumerable: true,
            get: () => translateGlobal(input.descriptionKey)
        },
        defaultPrompt: {
            enumerable: true,
            get: () => (input.defaultPromptKey ? translateGlobal(input.defaultPromptKey) : '')
        }
    })
    return meta
}

export const STUDIO_NODE_META: Record<NodeKind, StudioNodeMeta> = {
    image: createStudioNodeMeta({
        labelKey: 'components.utils.studio.catalog.1f7ddfb7',
        shortLabelKey: 'components.utils.studio.catalog.da013ba9',
        descriptionKey: 'components.utils.studio.catalog.4774cb8c',
        color: '#72a6ba',
        generatable: true,
        defaultPromptKey: ''
    }),
    video: createStudioNodeMeta({
        labelKey: 'components.utils.studio.catalog.f0387568',
        shortLabelKey: 'components.utils.studio.catalog.57e590a5',
        descriptionKey: 'components.utils.studio.catalog.432c72ef',
        color: '#7d91c7',
        generatable: true,
        defaultPromptKey: 'components.utils.studio.catalog.971b2547'
    }),
    smart_edit: createStudioNodeMeta({
        labelKey: 'components.utils.studio.catalog.61bbce2a',
        shortLabelKey: 'components.utils.studio.catalog.fbf6db48',
        descriptionKey: 'components.utils.studio.catalog.fd0321f8',
        color: '#6b8f71',
        generatable: false,
        defaultPromptKey: 'components.utils.studio.catalog.7d74ce5f'
    }),
    frame_breakdown: createStudioNodeMeta({
        labelKey: 'components.utils.studio.catalog.dbe2873e',
        shortLabelKey: 'components.utils.studio.catalog.a448dfde',
        descriptionKey: 'components.utils.studio.catalog.bff18914',
        color: '#5da7b2',
        generatable: false,
        defaultPromptKey: ''
    }),
    text: createStudioNodeMeta({
        labelKey: 'components.utils.studio.catalog.2a405997',
        shortLabelKey: 'components.utils.studio.catalog.1ec62a3a',
        descriptionKey: 'components.utils.studio.catalog.d23ec8e1',
        color: '#8f8bd9',
        generatable: true,
        defaultPromptKey: 'components.utils.studio.catalog.e16c4b7d'
    }),
    storyboard_script: createStudioNodeMeta({
        labelKey: 'components.utils.studio.catalog.e84170b9',
        shortLabelKey: 'components.utils.studio.catalog.c4ca1aa1',
        descriptionKey: 'components.utils.studio.catalog.83bcaf0e',
        color: '#8f8bd9',
        generatable: true,
        defaultPromptKey: 'components.utils.studio.catalog.8acbecbc'
    }),
    director: createStudioNodeMeta({
        labelKey: 'components.utils.studio.catalog.2c6bdb8a',
        shortLabelKey: 'components.utils.studio.catalog.29e16464',
        descriptionKey: 'components.utils.studio.catalog.53cbcdae',
        color: '#b98270',
        generatable: true,
        defaultPromptKey: 'components.utils.studio.catalog.94836a14'
    }),
    style_library: createStudioNodeMeta({
        labelKey: 'components.utils.studio.catalog.5b74deba',
        shortLabelKey: 'components.utils.studio.catalog.36f3b186',
        descriptionKey: 'components.utils.studio.catalog.24abcc62',
        color: '#9b85b3',
        generatable: false,
        defaultPromptKey: ''
    }),
    official_asset: createStudioNodeMeta({
        labelKey: 'components.utils.studio.catalog.dd1b191c',
        shortLabelKey: 'components.utils.studio.catalog.99fded19',
        descriptionKey: 'components.utils.studio.catalog.94072869',
        color: '#b59a6f',
        generatable: false,
        defaultPromptKey: ''
    }),
    voice: createStudioNodeMeta({
        labelKey: 'components.utils.studio.catalog.4ff8df03',
        shortLabelKey: 'components.utils.studio.catalog.264c2355',
        descriptionKey: 'components.utils.studio.catalog.57ae84be',
        color: '#6fa99e',
        generatable: true,
        defaultPromptKey: 'components.utils.studio.catalog.5cc1ee08'
    }),
    note: createStudioNodeMeta({
        labelKey: 'components.utils.studio.catalog.593cfdc4',
        shortLabelKey: 'components.utils.studio.catalog.ce9b338d',
        descriptionKey: 'components.utils.studio.catalog.3a79577f',
        color: '#818b99',
        generatable: true,
        defaultPromptKey: 'components.utils.studio.catalog.8568c198'
    })
}

export function isStudioDefaultTitle(
    data: Pick<NodeData, 'kind' | 'title' | 'defaultTitleKey' | 'defaultTitleSource'>
): boolean {
    const meta = STUDIO_NODE_META[data.kind]
    if (data.defaultTitleKey === meta.labelKey) {
        return data.defaultTitleSource === undefined
            ? data.title === meta.label
            : data.title === data.defaultTitleSource
    }
    return data.title === meta.label
}

export function isStudioDefaultPrompt(
    data: Pick<NodeData, 'kind' | 'prompt' | 'defaultPromptKey' | 'defaultPromptSource'>
): boolean {
    const meta = STUDIO_NODE_META[data.kind]
    if (!meta.defaultPromptKey) return !data.prompt.trim()
    if (data.defaultPromptKey === meta.defaultPromptKey) {
        return data.defaultPromptSource === undefined
            ? data.prompt === meta.defaultPrompt
            : data.prompt === data.defaultPromptSource
    }
    return data.prompt === meta.defaultPrompt
}

type LocalizedWorldField = 'title' | 'caption' | 'name' | 'description'

function withLocalizedFields<T extends object>(base: T, keys: Partial<Record<LocalizedWorldField, string>>): T {
    for (const [field, key] of Object.entries(keys)) {
        if (!key) continue
        Object.defineProperty(base, field, {
            enumerable: true,
            configurable: true,
            get: () => translateGlobal(key)
        })
    }
    return base
}

function localizedZone(base: Omit<Zone, 'title' | 'caption'>, titleKey: string, captionKey: string): Zone {
    return withLocalizedFields({...base} as Zone, {title: titleKey, caption: captionKey})
}

export const DEFAULT_STUDIO_ZONES: Zone[] = [
    localizedZone(
        {
            id: 'global-setting',
            color: '#8d96a5',
            position: {x: 0, y: 0},
            width: 330,
            height: 690,
            collapsed: false
        },
        'components.utils.studio.catalog.2217976b',
        'components.utils.studio.catalog.6393a508'
    ),
    localizedZone(
        {
            id: 'story-script',
            color: '#8d96a5',
            position: {x: 370, y: 0},
            width: 330,
            height: 690,
            collapsed: false
        },
        'components.utils.studio.catalog.9facb818',
        'components.utils.studio.catalog.2ddfa2b6'
    ),
    localizedZone(
        {
            id: 'scene-character',
            color: '#8d96a5',
            position: {x: 740, y: 0},
            width: 620,
            height: 690,
            collapsed: false
        },
        'components.utils.studio.catalog.3c80b8c5',
        'components.utils.studio.catalog.161ab797'
    ),
    localizedZone(
        {
            id: 'storyboard-script',
            color: '#8d96a5',
            position: {x: 1400, y: 0},
            width: 620,
            height: 690,
            collapsed: false
        },
        'components.utils.studio.catalog.b10c99d3',
        'components.utils.studio.catalog.df11c651'
    ),
    localizedZone(
        {
            id: 'storyboard-video',
            color: '#8d96a5',
            position: {x: 2060, y: 0},
            width: 620,
            height: 690,
            collapsed: false
        },
        'components.utils.studio.catalog.929a4756',
        'components.utils.studio.catalog.29dea2e5'
    ),
    localizedZone(
        {
            id: 'dubbing',
            color: '#8d96a5',
            position: {x: 2720, y: 0},
            width: 330,
            height: 690,
            collapsed: false
        },
        'components.utils.studio.catalog.3b60fa09',
        'components.utils.studio.catalog.ac095cf5'
    ),
    localizedZone(
        {
            id: 'preview',
            color: '#8d96a5',
            position: {x: 3090, y: 0},
            width: 330,
            height: 690,
            collapsed: false
        },
        'components.utils.studio.catalog.c7908b23',
        'components.utils.studio.catalog.18a3bfcf'
    )
]

function localizedTemplateNode(
    base: Omit<Template['nodes'][number], 'title'>,
    titleKey: string
): Template['nodes'][number] {
    return withLocalizedFields({...base} as Template['nodes'][number], {title: titleKey})
}

function localizedTemplate(
    base: Omit<Template, 'name' | 'description' | 'nodes'>,
    keys: {
        nameKey: string
        descriptionKey: string
        nodes: Template['nodes']
    }
): Template {
    return withLocalizedFields({...base, nodes: keys.nodes} as Template, {
        name: keys.nameKey,
        description: keys.descriptionKey
    })
}

function localizedSkill(base: Omit<Skill, 'name' | 'description'>, nameKey: string, descriptionKey: string): Skill {
    return withLocalizedFields({...base} as Skill, {name: nameKey, description: descriptionKey})
}

export const STUDIO_TEMPLATES: Template[] = [
    localizedTemplate(
        {
            id: 'short-drama',
            edges: [
                {sourceIndex: 0, targetIndex: 1, kind: 'reference'},
                {sourceIndex: 0, targetIndex: 2, kind: 'reference'},
                {sourceIndex: 1, targetIndex: 3, kind: 'reference'},
                {sourceIndex: 2, targetIndex: 3, kind: 'reference'},
                {sourceIndex: 3, targetIndex: 4, kind: 'reference'},
                {sourceIndex: 4, targetIndex: 5, kind: 'reference'},
                {sourceIndex: 5, targetIndex: 6, kind: 'sequence'}
            ]
        },
        {
            nameKey: 'components.utils.studio.catalog.7f6cb13f',
            descriptionKey: 'components.utils.studio.catalog.d9bc4a04',
            nodes: [
                localizedTemplateNode(
                    {
                        kind: 'storyboard_script',
                        zoneId: 'story-script',
                        position: {x: 405, y: 84}
                    },
                    'components.utils.studio.catalog.67149674'
                ),
                localizedTemplateNode(
                    {
                        kind: 'image',
                        imagePurpose: 'character',
                        zoneId: 'scene-character',
                        position: {x: 778, y: 84}
                    },
                    'components.utils.studio.catalog.9de030c1'
                ),
                localizedTemplateNode(
                    {
                        kind: 'image',
                        imagePurpose: 'scene',
                        zoneId: 'scene-character',
                        position: {x: 1030, y: 84}
                    },
                    'components.utils.studio.catalog.7a0b5452'
                ),
                localizedTemplateNode(
                    {
                        kind: 'director',
                        zoneId: 'storyboard-script',
                        position: {x: 1438, y: 360}
                    },
                    'components.utils.studio.catalog.008b6615'
                ),
                localizedTemplateNode(
                    {
                        kind: 'image',
                        imagePurpose: 'reference',
                        zoneId: 'scene-character',
                        position: {x: 1030, y: 360}
                    },
                    'components.utils.studio.catalog.54928d2b'
                ),
                localizedTemplateNode(
                    {
                        kind: 'image',
                        imagePurpose: 'storyboard',
                        zoneId: 'storyboard-video',
                        position: {x: 1732, y: 84},
                        mediaKind: 'image'
                    },
                    'components.utils.studio.catalog.5b40f090'
                ),
                localizedTemplateNode(
                    {
                        kind: 'video',
                        zoneId: 'storyboard-video',
                        position: {x: 1732, y: 360},
                        mediaKind: 'video'
                    },
                    'components.utils.studio.catalog.3d791037'
                )
            ]
        }
    ),
    localizedTemplate(
        {
            id: 'asset-board',
            edges: [
                {sourceIndex: 3, targetIndex: 0, kind: 'reference'},
                {sourceIndex: 3, targetIndex: 1, kind: 'reference'},
                {sourceIndex: 3, targetIndex: 2, kind: 'reference'}
            ]
        },
        {
            nameKey: 'components.utils.studio.catalog.a733d171',
            descriptionKey: 'components.utils.studio.catalog.6e8d9c8f',
            nodes: [
                localizedTemplateNode(
                    {
                        kind: 'image',
                        imagePurpose: 'character',
                        zoneId: 'scene-character',
                        position: {x: 778, y: 84}
                    },
                    'components.utils.studio.catalog.4fbbecf0'
                ),
                localizedTemplateNode(
                    {
                        kind: 'image',
                        imagePurpose: 'scene',
                        zoneId: 'scene-character',
                        position: {x: 1030, y: 84}
                    },
                    'components.utils.studio.catalog.6dbec5a1'
                ),
                localizedTemplateNode(
                    {
                        kind: 'image',
                        imagePurpose: 'prop',
                        zoneId: 'scene-character',
                        position: {x: 778, y: 360}
                    },
                    'components.utils.studio.catalog.792a2643'
                ),
                localizedTemplateNode(
                    {
                        kind: 'style_library',
                        zoneId: 'scene-character',
                        position: {x: 1030, y: 360}
                    },
                    'components.utils.studio.catalog.b6d0b3e6'
                )
            ]
        }
    )
]

export const STUDIO_SKILLS: Skill[] = [
    localizedSkill(
        {
            id: 'skill-story-structure',
            action: 'structure_only',
            source: 'preset'
        },
        'components.utils.studio.catalog.885bbdfa',
        'components.utils.studio.catalog.5cd79f97'
    ),
    localizedSkill(
        {
            id: 'skill-assets',
            action: 'gen_assets',
            source: 'preset'
        },
        'components.utils.studio.catalog.796bbd9b',
        'components.utils.studio.catalog.22d60e7d'
    ),
    localizedSkill(
        {
            id: 'skill-unit-chain',
            action: 'gen_unit_chain',
            source: 'preset'
        },
        'components.utils.studio.catalog.c1021982',
        'components.utils.studio.catalog.cdb65ed1'
    ),
    localizedSkill(
        {
            id: 'skill-diagnose',
            action: 'diagnose',
            source: 'preset'
        },
        'components.utils.studio.catalog.7442bd5f',
        'components.utils.studio.catalog.6b980bb3'
    )
]

export const DEFAULT_DIRECTOR_SCENE: DirectorSceneData = withLocalizedFields(
    {
        id: 'director-scene-default',
        name: '',
        environmentColor: DIRECTOR_ENVIRONMENT_COLORS.studio,
        environmentPreset: 'studio',
        gridVisible: true,
        groundVisible: false,
        groundOpacity: 0.4,
        cameraBookmarks: [],
        sourceNodeIds: [],
        camera: {
            position: [0, 1.55, 5.4],
            target: [0, 1.05, 0],
            fov: 50
        },
        directorCamera: {
            ...DEFAULT_DIRECTOR_OBSERVER_CAMERA,
            position: [...DEFAULT_DIRECTOR_OBSERVER_CAMERA.position],
            target: [...DEFAULT_DIRECTOR_OBSERVER_CAMERA.target]
        },
        mainCameraPresent: false,
        objects: [],
        lights: createDirectorEnvironmentLights('studio'),
        updatedAt: new Date(0).toISOString()
    },
    {name: 'components.utils.studio.catalog.04cfb8a9'}
)
