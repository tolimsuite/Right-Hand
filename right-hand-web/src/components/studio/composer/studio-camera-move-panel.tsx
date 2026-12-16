'use client'

import {useTranslation} from '@/locales'
import {useEffect, useId, useMemo, useRef, useState} from 'react'
import {Input, message, Modal} from 'antd'
import {SearchOutlined, VideoCameraOutlined} from '@ant-design/icons'
import {StudioChromeIcon} from '../theme/studio-chrome-icon'
import {usePromptDictionary} from '@/hooks/use-prompt-dictionary'
import type {SettingSelectOption} from '@/hooks/prompt-dictionary-vocabulary'
import type {CameraMarkKind as StudioCameraMarkKind} from '@/utils/studio/camera-mark'
import {StudioComposerChip} from './studio-composer-chip'
import {StudioDictionaryPreview} from './studio-dictionary-preview'
import {useStudioCameraLibrary} from './studio-camera-library-context'
import {useStudioComposerPresentation} from './studio-composer-presentation-context'
import {StudioSegmentedTabs} from './studio-segmented-tabs'

const cameraTabs: readonly {value: StudioCameraMarkKind; labelKey: string}[] = [
    {value: 'technique', labelKey: 'components.studio.composer.studio.camera.move.panel.a41f10b4'},
    {value: 'motion', labelKey: 'components.studio.composer.studio.camera.move.panel.e9a090a9'},
    {value: 'shot_size', labelKey: 'components.studio.composer.studio.camera.move.panel.d56da378'},
    {value: 'camera_angle', labelKey: 'components.studio.composer.studio.camera.move.panel.d8634fd3'}
]

function CameraOptionPreview({item}: {item: SettingSelectOption}) {
    const translate = useTranslation()
    const rawUrl = String(item.image ?? '').trim()
    const placeholder = (text: string) => (
        <i>
            <StudioChromeIcon name="cameraShot" size="1em" fallback={<VideoCameraOutlined />} />
            <small>{text}</small>
        </i>
    )
    return (
        <StudioDictionaryPreview
            key={rawUrl}
            url={rawUrl}
            label={translate('components.studio.composer.studio.camera.move.panel.9fcebed8', {p0: item.value ?? ''})}
            fallback={placeholder(translate('components.studio.composer.studio.camera.move.panel.f058848c'))}
            errorFallback={placeholder(translate('components.studio.composer.studio.camera.move.panel.25df5557'))}
        />
    )
}

export function StudioCameraMovePanel({imageOnly = false}: {imageOnly?: boolean}) {
    const translate = useTranslation()
    const defaultTab = imageOnly ? 'shot_size' : 'motion'
    const panelId = useId()
    const presentation = useStudioComposerPresentation()
    const library = useStudioCameraLibrary()
    const [open, setOpen] = useState(false)
    const [tab, setTab] = useState<StudioCameraMarkKind>(defaultTab)
    const [query, setQuery] = useState('')
    const [replaceId, setReplaceId] = useState<string | null>(null)
    const [activeKey, setActiveKey] = useState<string | null>(null)
    const seenRequest = useRef(0)
    const {ensureLoaded, cameraMovementOptions, shootingTechniqueOptions, shotSizeOptions, cameraAngleOptions} =
        usePromptDictionary()
    const tabOptions = cameraTabs.map((item) => ({value: item.value, label: translate(item.labelKey)}))

    useEffect(() => {
        void ensureLoaded()
    }, [ensureLoaded])

    useEffect(() => {
        const request = library?.request
        if (!request || request.seq === seenRequest.current) return
        seenRequest.current = request.seq
        setTab(request.tab)
        setReplaceId(request.replaceId ?? null)
        setActiveKey(request.optionKey ?? null)
        setQuery('')
        setOpen(true)
    }, [library?.request])

    const options = useMemo(() => {
        const source =
            {
                motion: cameraMovementOptions,
                technique: shootingTechniqueOptions,
                shot_size: shotSizeOptions,
                camera_angle: cameraAngleOptions
            }[tab] ?? []
        const keyword = query.trim()
        return source.filter((item) => item.key !== 'none' && (!keyword || item.value.includes(keyword)))
    }, [cameraAngleOptions, cameraMovementOptions, query, shootingTechniqueOptions, shotSizeOptions, tab])

    const chooseTab = (next: StudioCameraMarkKind) => {
        setTab(next)
        setQuery('')
    }

    const pick = (item: SettingSelectOption) => {
        if (!item.description?.trim()) {
            message.warning(translate('components.studio.composer.studio.camera.move.panel.7619d814'))
            return
        }
        const mark = {
            kind: tab,
            optionKey: item.key,
            label: item.value,
            ...(item.description ? {description: item.description} : {})
        }
        if (replaceId) library?.replaceMark(replaceId, mark)
        else library?.insertMark(mark)
        setOpen(false)
    }

    return (
        <>
            <StudioComposerChip
                icon={
                    <StudioChromeIcon
                        name={imageOnly ? 'cameraShot' : 'cameraMove'}
                        fallback={<VideoCameraOutlined />}
                    />
                }
                label={
                    imageOnly
                        ? translate('components.studio.composer.studio.camera.move.panel.292e280c')
                        : translate('components.studio.composer.studio.camera.move.panel.6e0af0ad')
                }
                active={open}
                onClick={() => {
                    setTab(defaultTab)
                    setReplaceId(null)
                    setActiveKey(null)
                    setQuery('')
                    setOpen(true)
                }}
            />
            <Modal
                getContainer={
                    presentation?.centered ? () => presentation.getOverlayContainer() ?? document.body : undefined
                }
                open={open}
                title={
                    <div className="studio-camera-library__heading">
                        <StudioSegmentedTabs
                            options={imageOnly ? tabOptions.slice(2) : tabOptions}
                            value={tab}
                            onChange={chooseTab}
                            ariaLabel={translate('components.studio.composer.studio.camera.move.panel.cafabe08')}
                            panelId={panelId}
                        />
                        <Input
                            allowClear
                            prefix={<SearchOutlined />}
                            placeholder={translate('components.studio.composer.studio.camera.move.panel.fc53966b')}
                            aria-label={translate('components.studio.composer.studio.camera.move.panel.63815644')}
                            value={query}
                            onChange={(event) => setQuery(event.target.value)}
                        />
                    </div>
                }
                footer={null}
                width="min(840px, calc(100vw - 32px))"
                centered
                destroyOnHidden
                className="create-flow-modal studio-camera-library"
                onCancel={() => setOpen(false)}
            >
                <div
                    className="studio-camera-library__grid"
                    id={panelId}
                    role="tabpanel"
                    aria-labelledby={`${panelId}-tab-${tab}`}
                >
                    {options.length ? (
                        options.map((item) => (
                            <button
                                key={item.key}
                                type="button"
                                className={activeKey === item.key ? 'is-active' : ''}
                                aria-pressed={activeKey === item.key}
                                onClick={() => pick(item)}
                            >
                                <span className="studio-camera-library__media">
                                    <CameraOptionPreview item={item} />
                                </span>
                                <span>{item.value}</span>
                            </button>
                        ))
                    ) : (
                        <p>
                            {query.trim()
                                ? translate('components.studio.composer.studio.camera.move.panel.355ae11b')
                                : translate('components.studio.composer.studio.camera.move.panel.89d9ae34')}
                        </p>
                    )}
                </div>
            </Modal>
        </>
    )
}
