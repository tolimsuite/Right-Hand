'use client'

import {useEffect, useState} from 'react'
import {canvasAgentTypewriterPrompts} from '@/utils/studio/canvas-agent-typewriter'
import {useTranslation} from '@/locales'

const TYPE_MS = 72
const HOLD_MS = 1600
const ERASE_MS = 28
const GAP_MS = 420

export function useCanvasAgentTypewriter(active: boolean, prompts?: readonly string[]) {
    const translate = useTranslation()
    const [text, setText] = useState('')

    useEffect(() => {
        const promptList = prompts ?? canvasAgentTypewriterPrompts()
        if (!active || !promptList.length) return
        let alive = true
        let prompt = 0
        let index = 0
        let mode: 'type' | 'hold' | 'erase' | 'gap' = 'type'
        let timer = 0
        const tick = () => {
            if (!alive) return
            const current = promptList[prompt]
            if (mode === 'type') {
                index += 1
                setText(current.slice(0, index))
                if (index >= current.length) mode = 'hold'
                timer = window.setTimeout(tick, mode === 'hold' ? HOLD_MS : TYPE_MS)
                return
            }
            if (mode === 'hold') {
                mode = 'erase'
                timer = window.setTimeout(tick, ERASE_MS)
                return
            }
            if (mode === 'erase') {
                index -= 1
                setText(current.slice(0, Math.max(0, index)))
                if (index <= 0) {
                    prompt = (prompt + 1) % promptList.length
                    mode = 'gap'
                    timer = window.setTimeout(tick, GAP_MS)
                } else {
                    timer = window.setTimeout(tick, ERASE_MS)
                }
                return
            }
            mode = 'type'
            timer = window.setTimeout(tick, TYPE_MS)
        }
        timer = window.setTimeout(tick, TYPE_MS)
        return () => {
            alive = false
            window.clearTimeout(timer)
            setText('')
        }
    }, [active, prompts, translate])

    return text
}
