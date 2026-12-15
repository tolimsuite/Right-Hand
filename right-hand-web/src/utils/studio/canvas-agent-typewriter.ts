import {translate as translateGlobal} from '@/locales'

export function canvasAgentTypewriterPrompts(): string[] {
    return [
        translateGlobal('components.utils.studio.canvas.agent.typewriter.82ceaedd'),
        translateGlobal('components.utils.studio.canvas.agent.typewriter.fd03d57f'),
        translateGlobal('components.utils.studio.canvas.agent.typewriter.fa5bc631')
    ]
}

export function shouldPlayCanvasAgentTypewriter(input: {
    introDone: boolean
    value: string
    focused: boolean
    enabled: boolean
    reducedMotion: boolean
}) {
    return input.introDone
        && input.enabled
        && !input.focused
        && !input.reducedMotion
        && input.value.trim() === ''
}
