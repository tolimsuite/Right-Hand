'use client'

import {useTranslation} from '@/locales'
import {useEffect, useState} from 'react'
import {Button, InputNumber, Space} from 'antd'
import type {DirectorPathClip, DirectorTransformTuple as Vec} from '@/types'
import {retimeSelectedClip, transformDirectorPathClip} from '@/utils/studio/director-path-clip-ops'

const ZERO: Vec = [0, 0, 0]
const ONE: Vec = [1, 1, 1]

export function DirectorPathTransformFields({
    clip,
    disabled,
    onChange
}: {
    clip?: DirectorPathClip
    disabled?: boolean
    onChange: (clip: DirectorPathClip) => void
}) {
    const translate = useTranslation()
    const [position, setPosition] = useState<Vec>(ZERO)
    const [rotationDeg, setRotationDeg] = useState<Vec>(ZERO)
    const [scale, setScale] = useState<Vec>(ONE)

    useEffect(() => {
        setPosition([0, 0, 0])
        setRotationDeg([0, 0, 0])
        setScale([1, 1, 1])
    }, [clip?.id])

    const vectorFields = (label: string, value: Vec, setValue: (next: Vec) => void, step: number) => (
        <div className="director-motion-vector" aria-label={label}>
            <span>{label}</span>
            <div>
                {(['X', 'Y', 'Z'] as const).map((axis, index) => (
                    <label key={axis}>
                        <span>{axis}</span>
                        <InputNumber
                            size="small"
                            value={value[index]}
                            step={step}
                            disabled={disabled || !clip}
                            aria-label={`${label}${axis}`}
                            onChange={(next) => {
                                if (next === null) return
                                const copy = [...value] as Vec
                                copy[index] = next
                                setValue(copy)
                            }}
                        />
                    </label>
                ))}
            </div>
        </div>
    )

    return (
        <section
            className="director-control-section director-control-section--flat director-motion-transform"
            aria-label={translate('components.studio.director.director.path.transform.fields.5e27e488')}
        >
            <div className="director-section-title">
                <strong>{translate('components.studio.director.director.path.transform.fields.5c99b784')}</strong>
            </div>
            <label className="director-field">
                <span>{translate('components.studio.director.director.path.transform.fields.89508d9b')}</span>
                <Space.Compact>
                    <InputNumber
                        size="small"
                        min={0.2}
                        step={0.1}
                        value={clip ? Number((clip.end - clip.start).toFixed(3)) : undefined}
                        disabled={disabled || !clip}
                        onChange={(value) => value !== null && clip && onChange(retimeSelectedClip(clip, value))}
                    />
                    <span className="director-field-unit">
                        {translate('components.studio.director.director.path.transform.fields.5de8eb9e')}
                    </span>
                </Space.Compact>
            </label>
            {vectorFields(
                translate('components.studio.director.director.path.transform.fields.5df35eaf'),
                position,
                setPosition,
                0.1
            )}
            {vectorFields(
                translate('components.studio.director.director.path.transform.fields.574513bc'),
                rotationDeg,
                setRotationDeg,
                1
            )}
            {vectorFields(
                translate('components.studio.director.director.path.transform.fields.36701c52'),
                scale,
                setScale,
                0.1
            )}
            <Button
                block
                disabled={disabled || !clip}
                onClick={() => {
                    if (!clip) return
                    onChange(transformDirectorPathClip(clip, {position, rotationDeg, scale}))
                    setPosition([0, 0, 0])
                    setRotationDeg([0, 0, 0])
                    setScale([1, 1, 1])
                }}
            >
                {translate('components.studio.director.director.path.transform.fields.2199c9e7')}
            </Button>
            {!clip ? (
                <p className="director-field__hint">
                    {translate('components.studio.director.director.path.transform.fields.ca072da5')}
                </p>
            ) : null}
        </section>
    )
}
