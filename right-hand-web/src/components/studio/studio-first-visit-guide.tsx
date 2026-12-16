'use client'

import {useTranslation} from '@/locales'
import {useCallback, useLayoutEffect, useRef, useState} from 'react'
import {Button} from 'antd'
import {useLocalOnboardingOnce} from '@/hooks/use-local-onboarding-once'

const FREE_STEPS = [
    {
        target: '[data-guide="planning"]',
        titleKey: 'components.studio.studio.first.visit.guide.ad3fbbf9',
        textKey: 'components.studio.studio.first.visit.guide.6d31cb1f'
    },
    {
        target: '[data-guide="canvas"]',
        titleKey: 'components.studio.studio.first.visit.guide.85ea8754',
        textKey: 'components.studio.studio.first.visit.guide.9e37e9bc'
    },
    {
        target: '[data-guide="liquid-orb"]',
        titleKey: 'components.studio.studio.first.visit.guide.dbc40575',
        textKey: 'components.studio.studio.first.visit.guide.13fffa88'
    }
]

type GuideRect = {top: number; right: number; bottom: number; left: number; width: number; height: number}

function visibleTargetRect(selector: string): GuideRect | null {
    const target = document.querySelector<HTMLElement>(selector)
    if (!target) return null
    const rect = target.getBoundingClientRect()
    if (
        !rect.width ||
        !rect.height ||
        rect.right <= 0 ||
        rect.bottom <= 0 ||
        rect.left >= window.innerWidth ||
        rect.top >= window.innerHeight
    )
        return null
    const padding = 8
    const left = Math.max(8, rect.left - padding)
    const top = Math.max(8, rect.top - padding)
    const right = Math.min(window.innerWidth - 8, rect.right + padding)
    const bottom = Math.min(window.innerHeight - 8, rect.bottom + padding)
    if (right <= left || bottom <= top) return null
    return {left, top, right, bottom, width: right - left, height: bottom - top}
}

export function StudioFirstVisitGuide() {
    const translate = useTranslation()
    const steps = FREE_STEPS.map((step) => ({
        target: step.target,
        title: translate(step.titleKey),
        text: translate(step.textKey)
    }))
    const [step, setStep] = useState(-1)
    const [targetRect, setTargetRect] = useState<GuideRect | null>(null)
    const [cardSize, setCardSize] = useState<{width: number; height: number} | null>(null)
    const cardRef = useRef<HTMLElement | null>(null)
    const open = useCallback(() => setStep(0), [])
    const finish = useLocalOnboardingOnce('studio_free', step < 0, open)

    useLayoutEffect(() => {
        if (step < 0) return
        const target = FREE_STEPS[step]
        if (!target) return
        const measure = () => {
            setTargetRect(visibleTargetRect(target.target))
            const rect = cardRef.current?.getBoundingClientRect()
            setCardSize(rect ? {width: rect.width, height: rect.height} : null)
        }
        measure()
        const frame = window.requestAnimationFrame(measure)
        const observer = typeof ResizeObserver === 'undefined' ? null : new ResizeObserver(measure)
        if (cardRef.current) observer?.observe(cardRef.current)
        const node = document.querySelector<HTMLElement>(target.target)
        if (node) observer?.observe(node)
        window.addEventListener('resize', measure)
        window.addEventListener('scroll', measure, true)
        return () => {
            window.cancelAnimationFrame(frame)
            observer?.disconnect()
            window.removeEventListener('resize', measure)
            window.removeEventListener('scroll', measure, true)
        }
    }, [step])

    if (step < 0) return null
    const close = (status: 'completed' | 'skipped') => {
        finish(status)
        setStep(-1)
    }
    const item = steps[step]
    const gutter = 18
    let cardStyle: {left: number; top: number; bottom: 'auto'} | undefined
    if (
        cardSize &&
        targetRect &&
        targetRect.width < window.innerWidth / 2 &&
        targetRect.height < window.innerHeight / 2
    ) {
        const {width, height} = cardSize
        const clamp = (value: number, size: number, limit: number) =>
            Math.max(gutter, Math.min(value, limit - size - gutter))
        const sideX =
            targetRect.right + width + 2 * gutter <= window.innerWidth
                ? targetRect.right + gutter
                : targetRect.left - width - gutter
        const hasSide = sideX >= gutter
        const desiredY = hasSide
            ? targetRect.top + (targetRect.height - height) / 2
            : targetRect.top - height - gutter >= gutter
              ? targetRect.top - height - gutter
              : targetRect.bottom + gutter
        cardStyle = {
            left: clamp(hasSide ? sideX : targetRect.left + (targetRect.width - width) / 2, width, window.innerWidth),
            top: clamp(desiredY, height, window.innerHeight),
            bottom: 'auto'
        }
    }
    return (
        <div className="studio-first-guide-layer">
            {targetRect ? (
                <>
                    <i
                        className="studio-first-guide__shade"
                        style={{top: 0, right: 0, height: targetRect.top, left: 0}}
                    />
                    <i
                        className="studio-first-guide__shade"
                        style={{
                            top: targetRect.top,
                            width: targetRect.left,
                            bottom: window.innerHeight - targetRect.bottom,
                            left: 0
                        }}
                    />
                    <i
                        className="studio-first-guide__shade"
                        style={{
                            top: targetRect.top,
                            right: 0,
                            bottom: window.innerHeight - targetRect.bottom,
                            left: targetRect.right
                        }}
                    />
                    <i
                        className="studio-first-guide__shade"
                        style={{top: targetRect.bottom, right: 0, bottom: 0, left: 0}}
                    />
                    <i
                        className="studio-first-guide__spotlight"
                        style={{
                            top: targetRect.top,
                            left: targetRect.left,
                            width: targetRect.width,
                            height: targetRect.height
                        }}
                    />
                </>
            ) : null}
            <aside
                ref={cardRef}
                style={cardStyle}
                className="studio-first-guide"
                role="dialog"
                aria-label={translate('components.studio.studio.first.visit.guide.8dc53562')}
            >
                <span>
                    {step + 1} / {steps.length}
                </span>
                <strong>{item.title}</strong>
                <p>{item.text}</p>
                <div>
                    <Button size="small" type="text" onClick={() => close('skipped')}>
                        {translate('components.studio.studio.first.visit.guide.b2669337')}
                    </Button>
                    <Button
                        size="small"
                        type="primary"
                        onClick={() => (step === steps.length - 1 ? close('completed') : setStep(step + 1))}
                    >
                        {step === steps.length - 1
                            ? translate('components.studio.studio.first.visit.guide.cf3ab6ef')
                            : translate('components.studio.studio.first.visit.guide.47f4f00a')}
                    </Button>
                </div>
            </aside>
        </div>
    )
}
