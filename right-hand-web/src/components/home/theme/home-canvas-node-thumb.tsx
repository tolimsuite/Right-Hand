'use client'

import {createStaticStyles, cx} from '@/styles/antd-style'

const styles = createStaticStyles(({css}) => ({
    root: css`
        position: absolute;
        inset: 0;
        width: 100%;
        height: 100%;

        .nd {
            fill: var(--home-s3, var(--v10-s3, var(--ant-color-fill-tertiary)));
            stroke: var(--home-node-stroke, var(--v10-ring, var(--ant-color-border-secondary)));
        }

        .frame {
            fill: none;
            stroke: var(--home-node-stroke, var(--v10-ring, var(--ant-color-border-secondary)));
        }

        .g1,
        .g2 {
            transition: transform 0.6s var(--home-spring, var(--v10-spring, cubic-bezier(0.3, 1.35, 0.5, 1)));
        }

        .wr {
            fill: none;
            stroke: var(--home-wire, var(--v10-muted, var(--ant-color-text-secondary)));
            stroke-width: 1;
            stroke-dasharray: 4 4;
            animation: home-node-wire 2.6s linear infinite;
        }

        .pulse {
            fill: var(--home-brand, var(--v10-brand, var(--ant-color-primary)));
            opacity: 0.9;
        }

        @keyframes home-node-wire {
            to {
                stroke-dashoffset: -14;
            }
        }

        @media (prefers-reduced-motion: reduce) {
            .wr {
                animation: none;
            }

            .g1,
            .g2 {
                transition: none;
            }

            .pulse {
                display: none;
            }
        }
    `
}))

type NodePoint = {x: number; y: number}

function hashSeed(value: string) {
    let seed = 17
    for (let index = 0; index < value.length; index += 1) {
        seed = (seed * 33 + value.charCodeAt(index)) % 233280
    }
    return seed || 17
}

function nodeLayout(seedKey: string) {
    let seed = hashSeed(seedKey)
    const random = (span: number) => {
        seed = (seed * 9301 + 49297) % 233280
        return (seed / 233280) * span
    }
    const first: NodePoint = {x: 22 + random(20), y: 18 + random(16)}
    const second: NodePoint = {x: 24 + random(24), y: 54 + random(10)}
    const preview: NodePoint = {x: 150 + random(40), y: 30 + random(20)}
    const wire = (from: NodePoint, offsetX: number, offsetY: number) =>
        `M${from.x + offsetX} ${from.y + offsetY} C ${from.x + 90} ${from.y + offsetY}, ${preview.x - 40} ${preview.y + 16}, ${preview.x} ${preview.y + 16}`
    const duration = (2.4 + random(1.2)).toFixed(2)
    const clipKey = seedKey.replace(/[^a-zA-Z0-9]/g, '').slice(-12) || 'canvas'
    return {
        first,
        second,
        preview,
        firstWire: wire(first, 44, 12),
        secondWire: wire(second, 44, 10),
        duration,
        clipId: `home-node-${clipKey}-${seed}`
    }
}

export function HomeCanvasNodeThumb({seedKey, image}: {seedKey: string; image?: string | null}) {
    const layout = nodeLayout(seedKey)
    return (
        <svg
            className={cx('home-canvas-node-thumb', styles.root)}
            viewBox="0 0 260 92"
            preserveAspectRatio="xMidYMid slice"
            aria-hidden="true"
        >
            <path className="wr" d={layout.firstWire} />
            <path className="wr" d={layout.secondWire} />
            <circle className="pulse" r="1.8">
                <animateMotion dur={`${layout.duration}s`} repeatCount="indefinite" path={layout.firstWire} />
            </circle>
            <circle className="pulse" r="1.8">
                <animateMotion
                    dur={`${layout.duration}s`}
                    begin={`-${(Number(layout.duration) / 2).toFixed(2)}s`}
                    repeatCount="indefinite"
                    path={layout.secondWire}
                />
            </circle>
            <g className="g1">
                <rect className="nd" x={layout.first.x} y={layout.first.y} width="44" height="24" rx="5" />
            </g>
            <g className="g1">
                <rect className="nd" x={layout.second.x} y={layout.second.y} width="44" height="20" rx="5" />
            </g>
            <g className="g2 im">
                <clipPath id={layout.clipId}>
                    <rect x={layout.preview.x} y={layout.preview.y} width="58" height="34" rx="5" />
                </clipPath>
                {image ? (
                    <image
                        href={image}
                        x={layout.preview.x}
                        y={layout.preview.y}
                        width="58"
                        height="34"
                        preserveAspectRatio="xMidYMid slice"
                        clipPath={`url(#${layout.clipId})`}
                        opacity="0.85"
                    />
                ) : (
                    <rect className="nd" x={layout.preview.x} y={layout.preview.y} width="58" height="34" rx="5" />
                )}
                <rect className="frame" x={layout.preview.x} y={layout.preview.y} width="58" height="34" rx="5" />
            </g>
        </svg>
    )
}
