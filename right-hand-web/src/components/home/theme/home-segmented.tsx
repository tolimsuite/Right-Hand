'use client'

import {type ReactNode, useCallback, useLayoutEffect, useRef, useState} from 'react'
import {createStaticStyles, cx} from '@/styles/antd-style'

const styles = createStaticStyles(({css}) => ({
    root: css`
    position: relative;
    display: inline-flex;
    flex-shrink: 0;
    isolation: isolate;
    padding: 3px;
    border: 1px solid var(--home-line, var(--v10-hair, var(--ant-color-border-secondary)));
    border-radius: 11px;
    background: var(--home-s2, var(--v10-s2, var(--ant-color-fill-tertiary)));

    .home-seg__thumb {
      position: absolute;
      top: 3px;
      bottom: 3px;
      left: 0;
      z-index: 0;
      border-radius: 8px;
      background: var(--home-inverse, var(--v10-text, var(--ant-color-text)));
      pointer-events: none;
      transition:
        transform 0.5s var(--home-spring, var(--v10-spring, cubic-bezier(0.3, 1.35, 0.5, 1))),
        width 0.5s var(--home-spring, var(--v10-spring, cubic-bezier(0.3, 1.35, 0.5, 1)));
    }

    > button {
      position: relative;
      z-index: 1;
      display: inline-flex;
      align-items: center;
      justify-content: center;
      gap: 6px;
      height: 30px;
      padding: 0 var(--ant-padding-sm);
      border: 0;
      border-radius: 8px;
      background: transparent;
      color: var(--home-text-2, var(--v10-muted, var(--ant-color-text-secondary)));
      font: inherit;
      font-size: var(--ant-font-size);
      font-weight: 500;
      white-space: nowrap;
      cursor: pointer;
      transition: color 0.2s ease;
    }

    > button:hover {
      color: var(--home-text, var(--v10-text, var(--ant-color-text)));
    }

    > button:focus-visible {
      outline: 2px solid var(--home-brand, var(--v10-brand, var(--ant-color-primary)));
      outline-offset: 2px;
    }

    > button.is-on {
      color: var(--home-on-inverse, var(--v10-bg, var(--ant-color-bg-container)));
    }

    > button:disabled {
      cursor: progress;
      opacity: 0.6;
    }

    @media (prefers-reduced-motion: reduce) {
      .home-seg__thumb,
      > button {
        transition: none;
      }
    }
  `
}))

export interface HomeSegmentOption<T extends string> {
    value: T
    label: ReactNode
    adornment?: ReactNode
    busy?: boolean
}

export function HomeSegmented<T extends string>({
                                                    value,
                                                    options,
                                                    onChange,
                                                    ariaLabel,
                                                    className = '',
                                                    disabled = false
                                                }: {
    value: T
    options: readonly HomeSegmentOption<T>[]
    onChange: (value: T) => void
    ariaLabel: string
    className?: string
    disabled?: boolean
}) {
    const rootRef = useRef<HTMLDivElement | null>(null)
    const [box, setBox] = useState({x: 0, width: 0})

    const measure = useCallback(() => {
        const root = rootRef.current
        if (!root) return
        const current = root.querySelector<HTMLButtonElement>(`[data-seg="${CSS.escape(value)}"]`)
        if (!current) return
        const next = {x: current.offsetLeft, width: current.offsetWidth}
        setBox((previous) => (
            previous.x === next.x && previous.width === next.width ? previous : next
        ))
    }, [value])

    useLayoutEffect(() => {
        measure()
        const root = rootRef.current
        if (!root || typeof ResizeObserver === 'undefined') return undefined
        const observer = new ResizeObserver(measure)
        observer.observe(root)
        return () => observer.disconnect()
    }, [measure])

    return (
        <div
            ref={rootRef}
            className={cx('home-seg', className, styles.root)}
            role="group"
            aria-label={ariaLabel}
        >
      <span
          className="home-seg__thumb"
          style={{transform: `translateX(${box.x}px)`, width: box.width}}
      />
            {options.map((option) => (
                <button
                    key={option.value}
                    type="button"
                    data-seg={option.value}
                    aria-pressed={value === option.value}
                    aria-busy={option.busy || undefined}
                    disabled={disabled}
                    className={value === option.value ? 'is-on' : undefined}
                    onClick={() => onChange(option.value)}
                >
                    {option.label}
                    {option.adornment}
                </button>
            ))}
        </div>
    )
}
