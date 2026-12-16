import {translate as translateGlobal} from '@/locales'

export function createCanvasSessionGate(timeoutMs = 12_000) {
    let sessionId = ''
    let terminalError: Error | null = null
    const pending = new Set<{
        resolve: (sessionId: string) => void
        reject: (error: Error) => void
        timer: ReturnType<typeof setTimeout>
    }>()

    return {
        wait(requestConnection: () => void): Promise<string> {
            if (terminalError) return Promise.reject(terminalError)
            if (sessionId) return Promise.resolve(sessionId)
            return new Promise((resolve, reject) => {
                const startConnection = pending.size === 0
                const waiter = {
                    resolve,
                    reject,
                    timer: setTimeout(() => {
                        pending.delete(waiter)
                        reject(
                            new Error(
                                translateGlobal('components.supporting.utils.canvas.canvas.session.gate.dfec1b17')
                            )
                        )
                    }, timeoutMs)
                }
                pending.add(waiter)
                if (startConnection) {
                    try {
                        requestConnection()
                    } catch (error) {
                        this.fail(
                            error instanceof Error
                                ? error
                                : new Error(
                                      translateGlobal('components.supporting.utils.canvas.canvas.session.gate.8ca188fe')
                                  )
                        )
                    }
                }
            })
        },
        ready(value: string) {
            sessionId = value
            terminalError = null
            for (const waiter of pending) {
                clearTimeout(waiter.timer)
                waiter.resolve(value)
            }
            pending.clear()
        },
        disconnect() {
            sessionId = ''
        },
        fail(error: Error) {
            sessionId = ''
            terminalError = error
            for (const waiter of pending) {
                clearTimeout(waiter.timer)
                waiter.reject(error)
            }
            pending.clear()
        }
    }
}
