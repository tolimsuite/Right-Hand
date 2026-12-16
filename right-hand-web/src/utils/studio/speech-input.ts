import {i18n, translate as translateGlobal} from '@/locales'

export type StudioSpeechResultEvent = {
    results: ArrayLike<{isFinal: boolean; 0: {transcript: string}}>
}

export type StudioSpeechRecognizer = {
    lang: string
    continuous: boolean
    interimResults: boolean
    maxAlternatives: number
    onstart: (() => void) | null
    onresult: ((event: StudioSpeechResultEvent) => void) | null
    onerror: ((event: {error: string}) => void) | null
    onend: (() => void) | null
    start: () => void
    abort: () => void
}

type SpeechWindow = Window & {
    SpeechRecognition?: new () => StudioSpeechRecognizer
    webkitSpeechRecognition?: new () => StudioSpeechRecognizer
}

function recognitionConstructor() {
    if (typeof window === 'undefined') return undefined
    const speechWindow = window as SpeechWindow
    return speechWindow.SpeechRecognition ?? speechWindow.webkitSpeechRecognition
}

export function studioSpeechInputUnavailableReason(): string {
    if (typeof window === 'undefined') return translateGlobal('components.utils.studio.speech-input.a4fdf949')
    if (!window.isSecureContext) return translateGlobal('components.utils.studio.speech-input.6c12e934')
    if (!navigator.mediaDevices?.getUserMedia) return translateGlobal('components.utils.studio.speech-input.c07e28c3')
    if (!recognitionConstructor()) return translateGlobal('components.utils.studio.speech-input.a1b1f126')
    if (!window.AudioContext) return translateGlobal('components.utils.studio.speech-input.11d36445')
    return ''
}

function speechErrorMessage(code: string): string {
    switch (code) {
        case 'not-allowed':
        case 'service-not-allowed':
            return translateGlobal('components.utils.studio.speech-input.e3bac9e4')
        case 'audio-capture':
            return translateGlobal('components.utils.studio.speech-input.0f593abe')
        case 'network':
            return translateGlobal('components.utils.studio.speech-input.a1e7c322')
        case 'language-not-supported':
            return translateGlobal('components.utils.studio.speech-input.0356da65')
        case 'no-speech':
            return translateGlobal('components.utils.studio.speech-input.7b412014')
        default:
            return translateGlobal('components.utils.studio.speech-input.1b49e30c')
    }
}

const speechOwner: {current: StudioSpeechInputSession | null} = {current: null}

export class StudioSpeechInputSession {
    private closed = false
    private started = false
    private stream: MediaStream | null = null
    private context: AudioContext | null = null
    private source: MediaStreamAudioSourceNode | null = null
    private analyser: AnalyserNode | null = null
    private recognition: StudioSpeechRecognizer | null = null
    private frame = 0
    private timer: ReturnType<typeof setTimeout> | undefined
    private restartTimer: ReturnType<typeof setTimeout> | undefined
    private completed = ''
    private lastText = ''
    private quickEnds = 0
    private cycleStartedAt = 0

    constructor(
        private readonly callbacks: {
            isCurrent: () => boolean
            onState: (state: 'requesting' | 'connecting' | 'listening' | 'idle') => void
            onText: (text: string, confirmed: string) => void
            onLevel: (level: number) => void
            onError: (message: string) => void
            onFinish: () => void
        }
    ) {}

    async start() {
        if (this.started || this.closed) return
        this.started = true
        const unavailable = studioSpeechInputUnavailableReason()
        if (unavailable) {
            this.fail(unavailable)
            return
        }
        speechOwner.current?.stop()
        speechOwner.current = this
        this.callbacks.onState('requesting')
        document.addEventListener('visibilitychange', this.onVisibilityChange)
        window.addEventListener('pagehide', this.onPageHide)
        this.timer = setTimeout(
            () => this.fail(translateGlobal('components.utils.studio.speech-input.ae761f6f')),
            30_000
        )
        try {
            this.context = new AudioContext()
            void this.context.resume().catch(() => {
                if (this.isCurrent()) this.fail(translateGlobal('components.utils.studio.speech-input.08f6c82c'))
            })
            const stream = await navigator.mediaDevices.getUserMedia({audio: true})
            if (!this.isCurrent()) {
                stream.getTracks().forEach((track) => track.stop())
                return
            }
            this.stream = stream
            stream.getAudioTracks().forEach((track) => {
                track.addEventListener('ended', this.onDeviceEnded)
            })
            this.source = this.context.createMediaStreamSource(stream)
            this.analyser = this.context.createAnalyser()
            this.analyser.fftSize = 256
            this.source.connect(this.analyser)
            const samples = new Float32Array(this.analyser.fftSize)
            let lastLevelAt = 0
            const measure = (now: number) => {
                if (!this.isCurrent() || !this.analyser) return
                if (now - lastLevelAt >= 50) {
                    this.analyser.getFloatTimeDomainData(samples)
                    const rms = Math.sqrt(samples.reduce((sum, sample) => sum + sample * sample, 0) / samples.length)
                    this.callbacks.onLevel(Math.min(1, rms * 8))
                    lastLevelAt = now
                }
                this.frame = requestAnimationFrame(measure)
            }
            this.frame = requestAnimationFrame(measure)
            this.startCycle()
        } catch (error) {
            if (!this.isCurrent()) return
            const name = error instanceof Error ? error.name : ''
            this.fail(
                name === 'NotAllowedError' || name === 'SecurityError'
                    ? speechErrorMessage('not-allowed')
                    : name === 'NotFoundError'
                      ? translateGlobal('components.utils.studio.speech-input.e2041dc5')
                      : name === 'NotReadableError'
                        ? translateGlobal('components.utils.studio.speech-input.80c59f10')
                        : translateGlobal('components.utils.studio.speech-input.0e1ae882')
            )
        }
    }

    stop() {
        if (this.closed) return
        const current = this.callbacks.isCurrent()
        this.release()
        this.callbacks.onState('idle')
        if (current) this.callbacks.onFinish()
    }

    dispose() {
        if (!this.closed) {
            this.release()
            this.callbacks.onState('idle')
        }
    }

    private isCurrent() {
        if (this.closed) return false
        if (this.callbacks.isCurrent()) return true
        this.dispose()
        return false
    }

    private startCycle() {
        if (!this.isCurrent()) return
        clearTimeout(this.timer)
        this.callbacks.onState('connecting')
        this.cycleStartedAt = Date.now()
        this.timer = setTimeout(
            () => this.fail(translateGlobal('components.utils.studio.speech-input.7c398105')),
            12_000
        )
        try {
            const Recognition = recognitionConstructor()!
            const recognition = new Recognition()
            this.recognition = recognition
            recognition.lang = i18n.locale
            recognition.continuous = true
            recognition.interimResults = true
            recognition.maxAlternatives = 1
            recognition.onstart = () => {
                if (!this.isCurrent() || this.recognition !== recognition) return
                clearTimeout(this.timer)
                this.callbacks.onState('listening')
            }
            recognition.onresult = (event) => {
                if (!this.isCurrent() || this.recognition !== recognition) return
                let confirmed = ''
                let interim = ''
                for (let index = 0; index < event.results.length; index += 1) {
                    const result = event.results[index]
                    if (result.isFinal) confirmed += result[0].transcript
                    else interim += result[0].transcript
                }
                this.lastText = this.completed + confirmed + interim
                this.quickEnds = 0
                this.callbacks.onText(this.lastText, this.completed + confirmed)
            }
            recognition.onerror = ({error}) => {
                if (!this.isCurrent() || this.recognition !== recognition) return
                this.fail(speechErrorMessage(error))
            }
            recognition.onend = () => {
                if (!this.isCurrent() || this.recognition !== recognition) return
                clearTimeout(this.timer)
                this.detachRecognition()
                this.completed = this.lastText
                this.quickEnds = Date.now() - this.cycleStartedAt < 2000 ? this.quickEnds + 1 : 0
                if (this.quickEnds >= 3) {
                    this.fail(translateGlobal('components.utils.studio.speech-input.45255777'))
                    return
                }
                this.callbacks.onState('connecting')
                this.restartTimer = setTimeout(() => this.startCycle(), 250)
            }
            recognition.start()
        } catch {
            this.fail(translateGlobal('components.utils.studio.speech-input.16ccb8dc'))
        }
    }

    private onDeviceEnded = () => this.fail(translateGlobal('components.utils.studio.speech-input.cf3c9927'))

    private onVisibilityChange = () => {
        if (document.hidden) this.stop()
    }

    private onPageHide = () => this.stop()

    private fail(message: string) {
        if (this.closed) return
        const current = this.callbacks.isCurrent()
        this.release()
        this.callbacks.onState('idle')
        if (current) {
            this.callbacks.onFinish()
            this.callbacks.onError(message)
        }
    }

    private detachRecognition() {
        const recognition = this.recognition
        this.recognition = null
        if (!recognition) return
        recognition.onstart = recognition.onresult = recognition.onerror = recognition.onend = null
        try {
            recognition.abort()
        } catch {}
    }

    private release() {
        this.closed = true
        if (speechOwner.current === this) speechOwner.current = null
        clearTimeout(this.timer)
        clearTimeout(this.restartTimer)
        cancelAnimationFrame(this.frame)
        this.detachRecognition()
        document.removeEventListener('visibilitychange', this.onVisibilityChange)
        window.removeEventListener('pagehide', this.onPageHide)
        this.stream?.getAudioTracks().forEach((track) => track.removeEventListener('ended', this.onDeviceEnded))
        this.stream?.getTracks().forEach((track) => track.stop())
        this.source?.disconnect()
        this.analyser?.disconnect()
        if (this.context && this.context.state !== 'closed') void this.context.close().catch(() => {})
        this.stream = null
        this.context = null
        this.source = null
        this.analyser = null
        this.callbacks.onLevel(0)
    }
}
