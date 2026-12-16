'use client'
import {useTranslation} from '@/locales'
import {useCallback, useRef, useState} from 'react'
import {Button, Switch, Tour} from 'antd'
import {LeftOutlined, QuestionCircleOutlined, RightOutlined, VideoCameraOutlined} from '@ant-design/icons'
import {CanvasTooltip as StudioCanvasTooltip} from '@/components/canvas/chrome/canvas-tooltip'
import {useLocalOnboardingOnce} from '@/hooks/use-local-onboarding-once'
import type {DirectorSceneData} from '@/types'

const STEP_DEFINITIONS = [
    {
        titleKey: 'components.studio.director.director.previz.toolbar.522b8c14',
        descriptionKey: 'components.studio.director.director.previz.toolbar.05786c70',
        target: 'scene'
    },
    {
        titleKey: 'components.studio.director.director.previz.toolbar.e4cd9f8b',
        descriptionKey: 'components.studio.director.director.previz.toolbar.3ff36cd9',
        target: 'actor'
    },
    {
        titleKey: 'components.studio.director.director.previz.toolbar.a36f875d',
        descriptionKey: 'components.studio.director.director.previz.toolbar.6a9e94b4',
        target: 'camera'
    },
    {
        titleKey: 'components.studio.director.director.previz.toolbar.6bb928f5',
        descriptionKey: 'components.studio.director.director.previz.toolbar.2b82b942',
        target: 'timeline'
    },
    {
        titleKey: 'components.studio.director.director.previz.toolbar.383b8ec0',
        descriptionKey: 'components.studio.director.director.previz.toolbar.1ff2e097',
        target: 'ruler'
    },
    {
        titleKey: 'components.studio.director.director.previz.toolbar.6d7cf410',
        descriptionKey: 'components.studio.director.director.previz.toolbar.5548c834',
        target: 'playback'
    },
    {
        titleKey: 'components.studio.director.director.previz.toolbar.a4affa61',
        descriptionKey: 'components.studio.director.director.previz.toolbar.31361654',
        target: 'record'
    },
    {
        titleKey: 'components.studio.director.director.previz.toolbar.66ae41b2',
        descriptionKey: 'components.studio.director.director.previz.toolbar.3f1df4e8',
        target: 'save'
    },
    {
        titleKey: 'components.studio.director.director.previz.toolbar.e1394220',
        descriptionKey: 'components.studio.director.director.previz.toolbar.cde0068b',
        target: 'finish'
    }
] as const

export function DirectorPrevizToolbar({
    scene,
    onChange,
    recording,
    openingFinish,
    tutorialReady,
    onOpenRecording,
    onOpenFinish,
    onOpenTimeline
}: {
    scene: DirectorSceneData
    onChange: (s: DirectorSceneData) => void
    recording: boolean
    openingFinish: boolean
    tutorialReady: boolean
    onOpenRecording: () => void
    onOpenFinish: () => void
    onOpenTimeline: () => void
}) {
    const translate = useTranslation()
    const steps = STEP_DEFINITIONS.map((step) => ({
        title: translate(step.titleKey),
        description: translate(step.descriptionKey),
        target: step.target
    }))
    const toolbar = useRef<HTMLDivElement>(null)
    const [step, setStep] = useState(-1)
    const [moreOpen, setMoreOpen] = useState(false)
    const [manuallyOpened, setManuallyOpened] = useState(false)
    const open = useCallback(() => setStep(0), [])
    const finish = useLocalOnboardingOnce('studio_previz', tutorialReady && step < 0 && !manuallyOpened, open)
    const close = () => {
        setStep(-1)
        queueMicrotask(() => finish('skipped'))
    }
    const openTutorial = () => {
        setManuallyOpened(true)
        open()
    }

    return (
        <div
            ref={toolbar}
            className="director-toolbar"
            role="toolbar"
            aria-label={translate('components.studio.director.director.previz.toolbar.774acc76')}
        >
            <div className="director-toolbar__primary">
                <div
                    className="director-toolbar__cluster"
                    role="group"
                    aria-label={translate('components.studio.director.director.previz.toolbar.41c02ff6')}
                >
                    <StudioCanvasTooltip
                        title={translate('components.studio.director.director.previz.toolbar.a73a0d64')}
                    >
                        <Button
                            size="small"
                            type="primary"
                            icon={<VideoCameraOutlined />}
                            data-previz-step="record"
                            disabled={recording || openingFinish}
                            onClick={onOpenRecording}
                        >
                            {translate('components.studio.director.director.previz.toolbar.27527bee')}
                        </Button>
                    </StudioCanvasTooltip>
                    <StudioCanvasTooltip
                        title={translate('components.studio.director.director.previz.toolbar.0218f8f3')}
                    >
                        <Button
                            size="small"
                            data-previz-step="finish"
                            loading={openingFinish}
                            disabled={recording}
                            onClick={onOpenFinish}
                        >
                            {translate('components.studio.director.director.previz.toolbar.0aaa1c32')}
                        </Button>
                    </StudioCanvasTooltip>
                </div>
                <div className={`director-toolbar__more${moreOpen ? ' is-open' : ''}`}>
                    <div
                        id="director-toolbar-more-tray"
                        className="director-toolbar__more-tray"
                        aria-hidden={!moreOpen}
                        inert={!moreOpen}
                    >
                        <label className="director-toolbar__switch">
                            {translate('components.studio.director.director.previz.toolbar.50e1695b')}
                            <Switch
                                size="small"
                                checked={scene.viewportPrefs?.shading === 'xray'}
                                onChange={(checked) =>
                                    onChange({
                                        ...scene,
                                        viewportPrefs: {...scene.viewportPrefs!, shading: checked ? 'xray' : 'solid'}
                                    })
                                }
                            />
                        </label>
                        <label className="director-toolbar__switch">
                            {translate('components.studio.director.director.previz.toolbar.4ec6f13d')}
                            <Switch
                                size="small"
                                checked={scene.viewportPrefs?.showNameplates}
                                onChange={(showNameplates) =>
                                    onChange({...scene, viewportPrefs: {...scene.viewportPrefs!, showNameplates}})
                                }
                            />
                        </label>
                    </div>
                    <Button
                        size="small"
                        className={`director-toolbar__expand${moreOpen ? ' is-active' : ''}`}
                        aria-label={
                            moreOpen
                                ? translate('components.studio.director.director.previz.toolbar.56ece27a')
                                : translate('components.studio.director.director.previz.toolbar.1ebe4a49')
                        }
                        aria-expanded={moreOpen}
                        aria-controls="director-toolbar-more-tray"
                        onClick={() => setMoreOpen((open) => !open)}
                    >
                        {moreOpen ? <LeftOutlined /> : <RightOutlined />}
                    </Button>
                </div>
            </div>
            <StudioCanvasTooltip title={translate('components.studio.director.director.previz.toolbar.f470eb96')}>
                <Button
                    size="small"
                    type="text"
                    className="director-toolbar__help"
                    icon={<QuestionCircleOutlined />}
                    aria-label={translate('components.studio.director.director.previz.toolbar.f470eb96')}
                    onClick={openTutorial}
                />
            </StudioCanvasTooltip>
            <Tour
                open={step >= 0}
                current={Math.max(0, step)}
                onChange={(index) => {
                    if (steps[index]?.target === 'ruler' || steps[index]?.target === 'playback') onOpenTimeline()
                    setStep(index)
                }}
                onClose={close}
                onFinish={() => finish('completed')}
                steps={steps.map(({title, description, target}, index) => ({
                    title,
                    description,
                    target: () => {
                        const stage = toolbar.current?.closest('.director-stage')
                        return (
                            stage?.querySelector<HTMLElement>('[data-previz-step="' + target + '"]') ?? toolbar.current!
                        )
                    },
                    nextButtonProps: {
                        children:
                            index === steps.length - 1
                                ? translate('components.studio.director.director.previz.toolbar.1eb0133e')
                                : translate('components.studio.director.director.previz.toolbar.47f4f00a')
                    },
                    prevButtonProps: {
                        children: translate('components.studio.director.director.previz.toolbar.2c40d904')
                    }
                }))}
            />
        </div>
    )
}
