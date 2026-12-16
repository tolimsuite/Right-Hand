'use client'

import {useTranslation} from '@/locales'
import {DirectorPanelDescription} from './director-panel-description'

import {type ReactNode, useEffect, useRef} from 'react'
import {AppstoreAddOutlined, DeleteOutlined} from '@ant-design/icons'
import {App, Button} from 'antd'
import type {DirectorModelAsset, DirectorPropShape, DirectorSceneData} from '@/types'
import {createDirectorProp, DIRECTOR_PROP_SHAPES} from '@/utils/studio/director-scene'
import {addDirectorModelAssetInstance} from '@/utils/studio/director-model-assets'
import {DirectorBuiltinModelLibrary} from './director-builtin-model-library'
import {CanvasTooltip as StudioCanvasTooltip} from '@/components/canvas/chrome/canvas-tooltip'
import {DIRECTOR_PROP_SHAPE_LABEL_KEYS} from '@/utils/studio/director-label-keys'

interface DirectorAssetLibraryPanelProps {
    scene: DirectorSceneData
    onChange: (scene: DirectorSceneData) => void
    onSelectObject: (id: string | null) => void
    children?: ReactNode
    primitives?: ReactNode
}

export function DirectorAssetLibraryPanel({
    scene,
    onChange,
    onSelectObject,
    children,
    primitives
}: DirectorAssetLibraryPanelProps) {
    const translate = useTranslation()
    const {message} = App.useApp()
    const scrollRoot = useRef<HTMLDivElement>(null)
    const sceneRef = useRef(scene)
    useEffect(() => {
        sceneRef.current = scene
    }, [scene])
    const assets = (scene.modelAssets ?? []).filter((asset) => asset.source !== 'builtin')
    const addShape = (shape: DirectorPropShape) => {
        const current = sceneRef.current
        const object = createDirectorProp(current.objects.filter((item) => item.kind === 'prop').length + 1, shape)
        const nextPropIndex = current.objects.filter((item) => item.kind === 'prop').length + 1
        object.name = translate('components.studio.director.director.asset.library.panel.576b6f2b', {
            p0: translate(DIRECTOR_PROP_SHAPE_LABEL_KEYS[shape]),
            p1: nextPropIndex
        })
        const next = touchScene({...current, objects: [...current.objects, object]})
        sceneRef.current = next
        onChange(next)
        onSelectObject(object.id)
    }

    const addAssetToScene = (asset: DirectorModelAsset) => {
        try {
            const result = addDirectorModelAssetInstance(sceneRef.current, asset)
            sceneRef.current = result.scene
            onChange(result.scene)
            onSelectObject(result.object.id)
        } catch (error) {
            message.error(
                error instanceof Error
                    ? error.message
                    : translate('components.studio.director.director.asset.library.panel.a389613b')
            )
        }
    }

    const removeAsset = (assetId: string) => {
        onChange(
            touchScene({
                ...scene,
                modelAssets: (scene.modelAssets ?? []).filter((asset) => asset.id !== assetId),
                objects: scene.objects.map((object) =>
                    object.modelAssetId === assetId ? {...object, modelAssetId: undefined} : object
                )
            })
        )
        message.success(translate('components.studio.director.director.asset.library.panel.72be5af5'))
    }

    return (
        <div ref={scrollRoot} className="director-tool-panel director-tool-panel--scroll">
            {children}
            <section className="director-tool-section">
                <h3>{translate('components.studio.director.director.asset.library.panel.6dbcbb4f')}</h3>
                <div className="director-choice-list">
                    {DIRECTOR_PROP_SHAPES.map((item) => (
                        <button key={item.value} type="button" onClick={() => addShape(item.value)}>
                            <AppstoreAddOutlined aria-hidden />
                            <span>{translate(DIRECTOR_PROP_SHAPE_LABEL_KEYS[item.value])}</span>
                            <em>+</em>
                        </button>
                    ))}
                </div>
            </section>
            {primitives}
            <DirectorPanelDescription>
                {translate('components.studio.director.director.asset.library.panel.29cb35fc')}
            </DirectorPanelDescription>
            <section className="director-tool-section">
                <h3>{translate('components.studio.director.director.asset.library.panel.72e2518c')}</h3>
                <DirectorBuiltinModelLibrary
                    scene={scene}
                    onChange={onChange}
                    onSelectObject={onSelectObject}
                    scrollRoot={scrollRoot}
                />
            </section>
            <section className="director-tool-section">
                <h3>
                    {translate('components.studio.director.director.asset.library.panel.55bff3c5', {
                        p0: assets.length ?? ''
                    })}
                </h3>
                {assets.length ? (
                    <div className="director-project-models">
                        {assets.map((asset) => (
                            <article key={asset.id} className="director-project-model">
                                <AppstoreAddOutlined aria-hidden />
                                <button
                                    type="button"
                                    className="director-project-model__add"
                                    aria-label={translate(
                                        'components.studio.director.director.asset.library.panel.e056691e',
                                        {p0: asset.name ?? ''}
                                    )}
                                    onClick={() => addAssetToScene(asset)}
                                >
                                    <strong>{asset.name}</strong>
                                    <small>
                                        {asset.format.toUpperCase()} ·{' '}
                                        {asset.kind === 'actor'
                                            ? translate(
                                                  'components.studio.director.director.asset.library.panel.f07d3c17'
                                              )
                                            : translate(
                                                  'components.studio.director.director.asset.library.panel.fc405cb4'
                                              )}
                                    </small>
                                </button>
                                <StudioCanvasTooltip
                                    title={translate(
                                        'components.studio.director.director.asset.library.panel.14b8b9fe'
                                    )}
                                >
                                    <Button
                                        type="text"
                                        size="small"
                                        danger
                                        icon={<DeleteOutlined />}
                                        aria-label={translate(
                                            'components.studio.director.director.asset.library.panel.307d4e59',
                                            {p0: asset.name ?? ''}
                                        )}
                                        onClick={() => removeAsset(asset.id)}
                                    />
                                </StudioCanvasTooltip>
                            </article>
                        ))}
                    </div>
                ) : (
                    <div className="director-panel-empty">
                        <AppstoreAddOutlined />
                        <span>{translate('components.studio.director.director.asset.library.panel.652f403e')}</span>
                    </div>
                )}
            </section>
        </div>
    )
}

function touchScene(scene: DirectorSceneData): DirectorSceneData {
    return {...scene, updatedAt: new Date().toISOString()}
}
