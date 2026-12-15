'use client'


import {useTranslation} from '@/locales'
import {Tooltip} from 'antd'
import {useEffect, useLayoutEffect, useRef} from 'react'
import type {CreationStep} from '@/types/creation'
import type {CreationFlowStepMeta} from '@/utils/create-flow-step-meta'

const checkIcon = (
    <svg className="flow-step__check" viewBox="0 0 20 20" aria-hidden="true">
        <circle cx="10" cy="10" r="9" fill="currentColor"/>
        <path d="m5.2 10.1 3.1 3.2 6.5-6.6" fill="none" strokeWidth="1.9" strokeLinecap="round" strokeLinejoin="round"/>
    </svg>
)

const ringIcon = (
    <svg className="flow-step__ring" viewBox="0 0 20 20" aria-hidden="true">
        <circle className="flow-step__ring-track" cx="10" cy="10" r="8.5"/>
        <circle className="flow-step__ring-arc" cx="10" cy="10" r="8.5"/>
    </svg>
)

export interface CreateFlowStepStripProps {
    displaySteps: CreationFlowStepMeta[]
    flowStepIndex: number
    stepStatus: Array<'completed' | 'pending' | 'disabled' | 'active'>
    unlockedStepIndex: number
    stepRealIndex: (stepKey: CreationStep) => number
    isConnectorTrailDone: (index: number) => boolean
    isPillDisabled: (index: number) => boolean
    publishGuideActive?: boolean
    publishGuideTooltipOpen?: boolean
    isPreviewStep?: boolean
    highlightAll?: boolean
    sceneCharacterGenerating: boolean
    storyboardScriptGenerating: boolean
    storyboardVideoGenerating: boolean
    dubbingGenerating: boolean
    onPillClick: (index: number) => void
    onPillIntent: (step: CreationStep) => void
}

export function CreateFlowStepStrip({
                                        displaySteps,
                                        flowStepIndex,
                                        stepStatus,
                                        unlockedStepIndex,
                                        stepRealIndex,
                                        isConnectorTrailDone: _isConnectorTrailDone,
                                        isPillDisabled,
                                        publishGuideActive = false,
                                        publishGuideTooltipOpen = false,
                                        isPreviewStep = false,
                                        highlightAll = false,
                                        sceneCharacterGenerating,
                                        storyboardScriptGenerating,
                                        storyboardVideoGenerating,
                                        dubbingGenerating,
                                        onPillClick,
                                        onPillIntent
                                    }: CreateFlowStepStripProps) {
    const translate = useTranslation()
    const scrollRef = useRef<HTMLDivElement>(null)

    function pillLoading(stepKey: CreationStep): boolean {
        if (stepKey === 'scene-character') return sceneCharacterGenerating
        if (stepKey === 'storyboard-script') return storyboardScriptGenerating
        if (stepKey === 'storyboard-video') return storyboardVideoGenerating
        if (stepKey === 'dubbing') return dubbingGenerating
        return false
    }

    useLayoutEffect(() => {
        const rail = scrollRef.current
        if (!rail) return
        const measure = () => {
            if (!rail.isConnected) return
            const boxOf = (node: HTMLElement | null) => {
                let box = node
                while (box && box.parentElement && box.parentElement !== rail) box = box.parentElement
                return box
            }
            const active = boxOf(rail.querySelector<HTMLElement>('[aria-current="step"]'))
            if (active) {
                rail.style.setProperty('--flow-tx', `${active.offsetLeft}px`)
                rail.style.setProperty('--flow-tw', `${active.offsetWidth}px`)
            }
        }
        measure()
        const observer = typeof ResizeObserver === 'undefined' ? null : new ResizeObserver(measure)
        observer?.observe(rail)
        rail.querySelectorAll('.flow-step').forEach((node) => observer?.observe(node))
        return () => observer?.disconnect()
    }, [
        flowStepIndex,
        unlockedStepIndex,
        displaySteps,
        stepStatus,
        sceneCharacterGenerating,
        storyboardScriptGenerating,
        storyboardVideoGenerating,
        dubbingGenerating
    ])

    useEffect(() => {
        const scroll = scrollRef.current
        if (!scroll) return
        const revealCurrent = () => {
            if (!scroll.isConnected) return
            scroll.querySelector<HTMLElement>('[aria-current="step"]')?.scrollIntoView?.({
                block: 'nearest', inline: 'nearest', behavior: 'auto'
            })
        }
        revealCurrent()
        const observer = typeof ResizeObserver === 'undefined' ? null : new ResizeObserver(revealCurrent)
        observer?.observe(scroll)
        return () => observer?.disconnect()
    }, [flowStepIndex, displaySteps.length])

    return (
        <nav className="create-workflow" data-onboarding="create-step-bar"
             aria-label={translate('components.create.create.flow.shell.create.flow.step.strip.2b02072f')}>
            <div className="create-workflow__scroll flow-rail" ref={scrollRef}>
                <span className="flow-rail__thumb" aria-hidden="true"/>
                {displaySteps.map((step) => {
                    const realIndex = stepRealIndex(step.key)
                    const isActive = flowStepIndex === realIndex
                    const loading = pillLoading(step.key)
                    const state = isActive
                        ? 'active'
                        : realIndex > unlockedStepIndex || stepStatus[realIndex] === 'disabled'
                            ? 'locked'
                            : stepStatus[realIndex] === 'completed'
                                ? 'done'
                                : 'open'
                    const statusText = loading
                        ? translate('components.create.create.flow.shell.create.flow.step.strip.11f883ff')
                        : state === 'done'
                            ? translate('components.create.create.flow.shell.create.flow.step.strip.5e7b376a')
                            : state === 'locked'
                                ? translate('components.create.create.flow.shell.create.flow.step.strip.607a2850')
                                : state === 'active'
                                    ? translate('components.create.create.flow.shell.create.flow.step.strip.dd702721')
                                    : translate('components.create.create.flow.shell.create.flow.step.strip.00687107')
                    const guideHere = Boolean(publishGuideTooltipOpen && isActive)
                    const classes = [
                        'flow-step',
                        loading ? 'is-generating' : '',
                        publishGuideActive && !isPreviewStep && isActive ? 'flow-step-pill--guide-breathing' : '',
                        highlightAll && isActive ? 'flow-step-pill--entry-breathing' : ''
                    ].filter(Boolean).join(' ')
                    return (
                        <Tooltip
                            key={step.key}
                            open={guideHere ? true : undefined}
                            title={guideHere ? translate('components.create.create.flow.shell.create.flow.step.strip.a4081873') : `${step.description} · ${statusText}`}
                            placement="bottom"
                            classNames={guideHere ? {root: 'publish-guide-tooltip'} : undefined}
                        >
                            <div className="flow-step-slot">
                                <button
                                    type="button"
                                    className={classes}
                                    data-state={state}
                                    aria-current={isActive ? 'step' : undefined}
                                    aria-busy={loading}
                                    aria-label={translate('common.accessible_with_detail', {
                                        p0: step.title,
                                        p1: statusText
                                    })}
                                    disabled={isPillDisabled(realIndex)}
                                    onPointerEnter={() => onPillIntent(step.key)}
                                    onPointerDown={() => onPillIntent(step.key)}
                                    onFocus={() => onPillIntent(step.key)}
                                    onClick={() => onPillClick(realIndex)}
                                >
                                    <span className="flow-step__hover" aria-hidden="true"/>
                                    <span className="flow-step__sheen" aria-hidden="true"/>
                                    <span className="flow-step__mark">
                    {ringIcon}
                                        {checkIcon}
                  </span>
                                    <span className="flow-step__label">{step.title}</span>
                                </button>
                            </div>
                        </Tooltip>
                    )
                })}
            </div>
        </nav>
    )
}
