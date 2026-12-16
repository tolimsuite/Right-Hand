'use client'

import {useTranslation} from '@/locales'
import {CanvasPopover as StudioCanvasPopover} from '@/components/canvas/chrome/canvas-popover'
import {useState} from 'react'
import {Slider} from 'antd'
import {
    AppstoreOutlined,
    ExperimentOutlined,
    PictureOutlined,
    SkinOutlined,
    UserOutlined,
    VideoCameraOutlined
} from '@ant-design/icons'
import type {
    CanvasNode as StudioCanvasNode,
    ImagePurpose as StudioImagePurpose,
    NodeData as StudioNodeData
} from '@/types'
import {StudioComposerChip} from './studio-composer-chip'
import {useUiStore as useStudioUiStore} from '@/stores/canvas/ui'
import {getComposerPopupContainer as getStudioComposerPopupContainer} from '@/utils/studio/composer-popup-container'
import {STUDIO_SCENE_PROMPT_PATTERN} from '@/utils/studio/studio-compatibility'
import {
    normalizeStudioBenchCameraHeight,
    normalizeStudioBenchMoods,
    normalizeStudioBenchShotSize,
    normalizeStudioBenchTexturePreset,
    STUDIO_BENCH_CAMERA_HEIGHT_OPTIONS,
    STUDIO_BENCH_MOOD_OPTIONS,
    STUDIO_BENCH_SHOT_SIZE_IDS,
    STUDIO_BENCH_SHOT_SIZE_OPTIONS,
    STUDIO_BENCH_TEXTURE_PRESET_IDS,
    STUDIO_BENCH_TEXTURE_PRESET_OPTIONS
} from '@/utils/studio/studio-bench-options'

type BenchTab = 'preset' | 'texture' | 'narrative'

export function StudioBenchPanel({
    node,
    onChange,
    onDerive
}: {
    node: StudioCanvasNode
    onChange: (options: NonNullable<StudioNodeData['generationOptions']>, imagePurpose?: StudioImagePurpose) => void
    onDerive: (
        options: NonNullable<StudioNodeData['generationOptions']>,
        imagePurpose: StudioImagePurpose,
        label: string
    ) => void
}) {
    const translate = useTranslation()
    const [tab, setTab] = useState<BenchTab>('preset')
    const studioMode = useStudioUiStore((state) => state.canvasMode)
    const value = node.data.generationOptions ?? {}
    const texture = value.texture ?? {sharpness: 50, contrast: 50, grain: 20}
    const narrative = value.narrative ?? {moods: []}
    const texturePreset = normalizeStudioBenchTexturePreset(texture.preset)
    const shotSize = normalizeStudioBenchShotSize(narrative.shotSize)
    const cameraHeight = normalizeStudioBenchCameraHeight(narrative.cameraHeight)
    const moods = normalizeStudioBenchMoods(narrative.moods)
    const sceneLike = node.data.imagePurpose === 'scene' || STUDIO_SCENE_PROMPT_PATTERN.test(node.data.prompt)
    return (
        <StudioCanvasPopover
            trigger="click"
            nodePlacement
            arrow={false}
            getPopupContainer={getStudioComposerPopupContainer}
            classNames={{root: 'studio-composer-popover studio-composer-popover--canvas'}}
            content={
                <div className="studio-bench-panel">
                    <nav>
                        <button
                            type="button"
                            className={tab === 'preset' ? 'is-active' : ''}
                            onClick={() => setTab('preset')}
                        >
                            {translate('components.studio.composer.studio.bench.panel.ae1ccd32')}
                        </button>
                        <button
                            type="button"
                            className={tab === 'texture' ? 'is-active' : ''}
                            onClick={() => setTab('texture')}
                        >
                            {translate('components.studio.composer.studio.bench.panel.78e1d078')}
                        </button>
                        <button
                            type="button"
                            className={tab === 'narrative' ? 'is-active' : ''}
                            onClick={() => setTab('narrative')}
                        >
                            {translate('components.studio.composer.studio.bench.panel.481026b6')}
                        </button>
                    </nav>
                    {tab === 'preset' && studioMode === 'flow' ? (
                        <div className="studio-bench-panel__preset-groups">
                            <PresetGroup title={translate('components.studio.composer.studio.bench.panel.481026b6')}>
                                <PresetChoice
                                    icon={<VideoCameraOutlined />}
                                    label={translate('components.studio.composer.studio.bench.panel.7b5f0281')}
                                    description={translate('components.studio.composer.studio.bench.panel.328cdb0b')}
                                    onClick={() =>
                                        onDerive(
                                            {
                                                ...value,
                                                benchPreset: 'multi_camera'
                                            },
                                            'storyboard',
                                            translate('components.studio.composer.studio.bench.panel.7b5f0281')
                                        )
                                    }
                                />
                                <PresetChoice
                                    icon={<AppstoreOutlined />}
                                    label={translate('components.studio.composer.studio.bench.panel.e1a1d4c5')}
                                    description={translate('components.studio.composer.studio.bench.panel.02177adf')}
                                    onClick={() =>
                                        onDerive(
                                            {
                                                ...value,
                                                benchPreset: 'quad_grid'
                                            },
                                            'storyboard',
                                            translate('components.studio.composer.studio.bench.panel.e1a1d4c5')
                                        )
                                    }
                                />
                            </PresetGroup>
                            <PresetGroup title={translate('components.studio.composer.studio.bench.panel.f381bbc4')}>
                                <PresetChoice
                                    icon={<VideoCameraOutlined />}
                                    label={translate('components.studio.composer.studio.bench.panel.c3d2e55b')}
                                    description={translate('components.studio.composer.studio.bench.panel.b2e0f44f')}
                                    onClick={() =>
                                        onDerive(
                                            {
                                                ...value,
                                                narrative: {...narrative, shotSize: STUDIO_BENCH_SHOT_SIZE_IDS.wide}
                                            },
                                            'scene',
                                            translate('components.studio.composer.studio.bench.panel.c3d2e55b')
                                        )
                                    }
                                />
                                <PresetChoice
                                    icon={<AppstoreOutlined />}
                                    label={translate('components.studio.composer.studio.bench.panel.b12c9b29')}
                                    description={translate('components.studio.composer.studio.bench.panel.812fb3ae')}
                                    onClick={() =>
                                        onDerive(
                                            {
                                                ...value,
                                                benchPreset: 'multi_camera'
                                            },
                                            sceneLike ? 'scene' : 'storyboard',
                                            translate('components.studio.composer.studio.bench.panel.b12c9b29')
                                        )
                                    }
                                />
                            </PresetGroup>
                            <PresetGroup title={translate('components.studio.composer.studio.bench.panel.78e1d078')}>
                                <PresetChoice
                                    icon={<UserOutlined />}
                                    label={translate('components.studio.composer.studio.bench.panel.614d8262')}
                                    description={translate('components.studio.composer.studio.bench.panel.a760db52')}
                                    onClick={() =>
                                        onDerive(
                                            {
                                                ...value,
                                                texture: {
                                                    ...texture,
                                                    preset: STUDIO_BENCH_TEXTURE_PRESET_IDS.portrait
                                                }
                                            },
                                            'character',
                                            translate('components.studio.composer.studio.bench.panel.614d8262')
                                        )
                                    }
                                />
                                <PresetChoice
                                    icon={<SkinOutlined />}
                                    label={translate('components.studio.composer.studio.bench.panel.e17c83b8')}
                                    description={translate('components.studio.composer.studio.bench.panel.9e42a35c')}
                                    onClick={() =>
                                        onDerive(
                                            {
                                                ...value,
                                                texture: {
                                                    ...texture,
                                                    preset: STUDIO_BENCH_TEXTURE_PRESET_IDS.cinematicLighting
                                                }
                                            },
                                            node.data.imagePurpose ?? 'generic',
                                            translate('components.studio.composer.studio.bench.panel.e17c83b8')
                                        )
                                    }
                                />
                            </PresetGroup>
                            <PresetGroup title={translate('components.studio.composer.studio.bench.panel.1f375faa')}>
                                <PresetChoice
                                    icon={<UserOutlined />}
                                    label={translate('components.studio.composer.studio.bench.panel.8747c5e1')}
                                    description={translate('components.studio.composer.studio.bench.panel.34c9561c')}
                                    onClick={() =>
                                        onDerive(
                                            {
                                                ...value,
                                                benchPreset: 'three_view'
                                            },
                                            'character',
                                            translate('components.studio.composer.studio.bench.panel.8747c5e1')
                                        )
                                    }
                                />
                                <PresetChoice
                                    icon={<PictureOutlined />}
                                    label={translate('components.studio.composer.studio.bench.panel.0a53809c')}
                                    description={translate('components.studio.composer.studio.bench.panel.44c75f45')}
                                    onClick={() =>
                                        onDerive(
                                            {
                                                ...value,
                                                benchPreset: 'quad_grid'
                                            },
                                            'scene',
                                            translate('components.studio.composer.studio.bench.panel.0a53809c')
                                        )
                                    }
                                />
                            </PresetGroup>
                        </div>
                    ) : tab === 'preset' ? (
                        <div className="studio-bench-panel__preset-groups">
                            <PresetGroup title={translate('components.studio.composer.studio.bench.panel.a7d96273')}>
                                <PresetChoice
                                    icon={<UserOutlined />}
                                    label={translate('components.studio.composer.studio.bench.panel.8747c5e1')}
                                    description={translate('components.studio.composer.studio.bench.panel.bda7b3b0')}
                                    onClick={() =>
                                        onChange(
                                            {
                                                ...value,
                                                benchPreset: 'three_view'
                                            },
                                            'character'
                                        )
                                    }
                                />
                                <PresetChoice
                                    icon={<VideoCameraOutlined />}
                                    label={translate('components.studio.composer.studio.bench.panel.681dbb1a')}
                                    description={translate('components.studio.composer.studio.bench.panel.46f37c9d')}
                                    onClick={() => onChange({...value, benchPreset: 'multi_camera'})}
                                />
                                {sceneLike ? (
                                    <PresetChoice
                                        icon={<AppstoreOutlined />}
                                        label={translate('components.studio.composer.studio.bench.panel.8de07fec')}
                                        description={translate(
                                            'components.studio.composer.studio.bench.panel.a02dadfe'
                                        )}
                                        onClick={() =>
                                            onChange(
                                                {
                                                    ...value,
                                                    benchPreset: 'quad_grid'
                                                },
                                                'scene'
                                            )
                                        }
                                    />
                                ) : null}
                            </PresetGroup>
                        </div>
                    ) : null}
                    {tab === 'texture' ? (
                        <div className="studio-bench-panel__sliders">
                            <div className="studio-bench-panel__choices">
                                {STUDIO_BENCH_TEXTURE_PRESET_OPTIONS.map((option) => (
                                    <Choice
                                        key={option.id}
                                        active={texturePreset === option.id}
                                        label={translate(option.labelKey)}
                                        onClick={() =>
                                            onChange({
                                                ...value,
                                                texture: {
                                                    ...texture,
                                                    preset: option.id
                                                }
                                            })
                                        }
                                    />
                                ))}
                            </div>
                            <label>
                                {translate('components.studio.composer.studio.bench.panel.6f845bae')}
                                <Slider
                                    value={texture.sharpness}
                                    onChange={(sharpness) =>
                                        onChange({
                                            ...value,
                                            texture: {...texture, sharpness}
                                        })
                                    }
                                />
                            </label>
                            <label>
                                {translate('components.studio.composer.studio.bench.panel.c8006b29')}
                                <Slider
                                    value={texture.contrast}
                                    onChange={(contrast) => onChange({...value, texture: {...texture, contrast}})}
                                />
                            </label>
                            <label>
                                {translate('components.studio.composer.studio.bench.panel.954c36a3')}
                                <Slider
                                    value={texture.grain}
                                    onChange={(grain) => onChange({...value, texture: {...texture, grain}})}
                                />
                            </label>
                        </div>
                    ) : null}
                    {tab === 'narrative' ? (
                        <div className="studio-bench-panel__narrative">
                            <div>
                                <span>{translate('components.studio.composer.studio.bench.panel.d56da378')}</span>
                                {STUDIO_BENCH_SHOT_SIZE_OPTIONS.map((option) => (
                                    <Choice
                                        key={option.id}
                                        active={shotSize === option.id}
                                        label={translate(option.labelKey)}
                                        onClick={() =>
                                            onChange({
                                                ...value,
                                                narrative: {...narrative, shotSize: option.id}
                                            })
                                        }
                                    />
                                ))}
                            </div>
                            <div>
                                <span>{translate('components.studio.composer.studio.bench.panel.4845319e')}</span>
                                {STUDIO_BENCH_CAMERA_HEIGHT_OPTIONS.map((option) => (
                                    <Choice
                                        key={option.id}
                                        active={cameraHeight === option.id}
                                        label={translate(option.labelKey)}
                                        onClick={() =>
                                            onChange({
                                                ...value,
                                                narrative: {...narrative, cameraHeight: option.id}
                                            })
                                        }
                                    />
                                ))}
                            </div>
                            <div>
                                <span>{translate('components.studio.composer.studio.bench.panel.f45bf0b3')}</span>
                                {STUDIO_BENCH_MOOD_OPTIONS.map((option) => (
                                    <Choice
                                        key={option.id}
                                        active={moods.includes(option.id)}
                                        label={translate(option.labelKey)}
                                        onClick={() => {
                                            const nextMoods = moods.includes(option.id)
                                                ? moods.filter((item) => item !== option.id)
                                                : [...moods, option.id]
                                            onChange({...value, narrative: {...narrative, moods: nextMoods}})
                                        }}
                                    />
                                ))}
                            </div>
                        </div>
                    ) : null}
                </div>
            }
        >
            <StudioComposerChip
                icon={<ExperimentOutlined />}
                label={translate('components.studio.composer.studio.bench.panel.bde193ad')}
            />
        </StudioCanvasPopover>
    )
}

function Choice({active, label, onClick}: {active?: boolean; label: string; onClick: () => void}) {
    useTranslation()
    return (
        <button type="button" className={active ? 'is-active' : ''} onClick={onClick}>
            {label}
        </button>
    )
}

function PresetGroup({title, children}: {title: string; children: React.ReactNode}) {
    useTranslation()
    return (
        <section>
            <h4>{title}</h4>
            <div>{children}</div>
        </section>
    )
}

function PresetChoice({
    icon,
    label,
    description,
    onClick
}: {
    icon: React.ReactNode
    label: string
    description: string
    onClick: () => void
}) {
    useTranslation()
    return (
        <button type="button" onClick={onClick}>
            <i>{icon}</i>
            <span>
                <strong>{label}</strong>
                <small>{description}</small>
            </span>
        </button>
    )
}
