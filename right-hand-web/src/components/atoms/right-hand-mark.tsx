'use client'

import {useTranslation} from '@/locales'
import {type CSSProperties, useState} from 'react'
import './right-hand-mark-styles'

const MARK_PARTS = [
    {
        id: 'capsule',
        d: 'M291.124 39.8564L472.144 220.876C497.284 246.017 497.284 271.159 472.144 296.3L381.634 386.81C356.492 411.952 331.351 411.952 306.209 386.81L125.19 205.791C100.048 180.649 100.048 155.508 125.19 130.366L215.699 39.8564C240.841 14.7148 265.983 14.7148 291.124 39.8564Z',
        delayMs: 0,
        offsetX: 22,
        offsetY: -18,
        rotate: 7,
        scale: 0.9
    },
    {
        id: 'block',
        d: 'M96.1068 213.333L245.227 213.333C272 224.001 288.003 224.109 298.667 266.773L298.667 415.893C298.667 451.449 280.782 469.333 245.227 469.333L96.1068 469.333C60.551 469.333 42.6667 451.449 42.6667 415.893L42.6667 266.773C42.6667 231.218 60.551 213.333 96.1068 213.333Z',
        delayMs: 70,
        offsetX: -20,
        offsetY: 20,
        rotate: -5,
        scale: 0.92
    },
    {
        id: 'fold',
        d: 'M245.333 213.333C246.206 213.333 247.078 213.355 247.95 213.397C248.822 213.44 249.692 213.504 250.561 213.59C251.429 213.675 252.295 213.782 253.159 213.91C254.022 214.038 254.882 214.187 255.738 214.358C256.594 214.528 257.445 214.719 258.292 214.931C259.139 215.144 259.98 215.376 260.815 215.63C261.65 215.883 262.479 216.157 263.301 216.451C264.122 216.745 264.936 217.059 265.743 217.393C266.549 217.727 267.347 218.08 268.136 218.454C268.925 218.827 269.705 219.219 270.474 219.631C271.244 220.042 272.003 220.472 272.752 220.921C273.5 221.369 274.238 221.836 274.963 222.321C275.689 222.806 276.403 223.309 277.104 223.829C277.805 224.349 278.493 224.886 279.167 225.439C279.842 225.993 280.503 226.563 281.15 227.149C281.796 227.735 282.428 228.337 283.045 228.954C283.663 229.571 284.264 230.203 284.85 230.85C285.437 231.497 286.007 232.158 286.56 232.832C287.114 233.507 287.651 234.195 288.171 234.896C288.691 235.597 289.193 236.31 289.678 237.036C290.163 237.762 290.63 238.499 291.079 239.248C291.527 239.997 291.957 240.756 292.369 241.525C292.78 242.295 293.173 243.074 293.546 243.863C293.919 244.652 294.273 245.45 294.607 246.257C294.941 247.063 295.255 247.877 295.549 248.699C295.843 249.521 296.116 250.349 296.37 251.185C296.623 252.02 296.856 252.861 297.068 253.707C297.28 254.554 297.471 255.405 297.642 256.262C297.812 257.118 297.961 257.977 298.089 258.841C298.217 259.704 298.324 260.57 298.41 261.439C298.495 262.308 298.559 263.178 298.602 264.049C298.645 264.921 298.666 265.794 298.666 266.666L298.666 379.264L132.725 213.333L245.333 213.333Z',
        delayMs: 130,
        offsetX: -10,
        offsetY: 8,
        rotate: 2,
        scale: 0.76
    }
] as const

interface RightHandMarkProps {
    alt?: string
    className?: string
}

export default function RightHandMark({alt, className}: RightHandMarkProps) {
    const translate = useTranslation()
    const [hoverCycle, setHoverCycle] = useState(0)
    const [hasHovered, setHasHovered] = useState(false)
    const groupClassName = hasHovered ? 'right-hand-mark__group is-hover' : 'right-hand-mark__group is-intro'

    const handleHover = () => {
        setHasHovered(true)
        setHoverCycle((cycle) => cycle + 1)
    }

    return (
        <span
            className={className ? `right-hand-mark ${className}` : 'right-hand-mark'}
            role="img"
            aria-label={alt ?? translate('app.title')}
            onMouseEnter={handleHover}
        >
            <svg
                className="right-hand-mark__svg"
                viewBox="0 0 512 512"
                width="512"
                height="512"
                fill="none"
                xmlns="http://www.w3.org/2000/svg"
                aria-hidden="true"
            >
                <g key={hoverCycle} className={groupClassName}>
                    {MARK_PARTS.map((part) => (
                        <path
                            key={part.id}
                            className={`right-hand-mark__piece right-hand-mark__piece--${part.id}`}
                            d={part.d}
                            style={
                                {
                                    '--mark-delay': `${part.delayMs}ms`,
                                    '--mark-x': `${part.offsetX}px`,
                                    '--mark-y': `${part.offsetY}px`,
                                    '--mark-rotate': `${part.rotate}deg`,
                                    '--mark-scale': part.scale
                                } as CSSProperties
                            }
                        />
                    ))}
                </g>
            </svg>
        </span>
    )
}
