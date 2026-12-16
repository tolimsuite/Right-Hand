import {translate as translateGlobal} from '@/locales'

type WriteGrant = {lost?: AbortSignal}
type WriteLockCallback<T> = (grant: WriteGrant | null) => T | Promise<T>

function requestWorkerLock<T>(name: string, options: LockOptions, callback: WriteLockCallback<T>): Promise<T> {
    return new Promise((resolve, reject) => {
        const signal = options.signal
        if (signal?.aborted) {
            reject(signal.reason)
            return
        }
        const worker = new SharedWorker('/assistant-write-lock.js', {name: 'right_hand_assistant_write_lock'})
        const port = worker.port
        const ownership = new AbortController()
        let finished = false
        let granted = false
        const startup = window.setTimeout(
            () =>
                fail(new Error(translateGlobal('components.supporting.utils.assistant.assistant.write.lock.e6ac0736'))),
            5000
        )

        function finish() {
            if (finished) return
            finished = true
            window.clearTimeout(startup)
            window.removeEventListener('pagehide', releaseOnExit)
            signal?.removeEventListener('abort', abort)
            try {
                port.postMessage('release')
            } finally {
                port.close()
            }
        }

        function fail(error: unknown) {
            if (finished) return
            if (granted) ownership.abort(error)
            finish()
            reject(error)
        }

        function abort() {
            fail(signal?.reason)
        }

        function releaseOnExit() {
            fail(
                new DOMException(
                    translateGlobal('components.supporting.utils.assistant.assistant.write.lock.6d8e57ad'),
                    'AbortError'
                )
            )
        }

        window.addEventListener('pagehide', releaseOnExit, {once: true})
        signal?.addEventListener('abort', abort, {once: true})
        const unavailable = () =>
            fail(new Error(translateGlobal('components.supporting.utils.assistant.assistant.write.lock.fbea96c5')))
        worker.onerror = unavailable
        port.onmessageerror = unavailable
        port.addEventListener(
            'close',
            () =>
                fail(new Error(translateGlobal('components.supporting.utils.assistant.assistant.write.lock.8dd6fb89'))),
            {once: true}
        )
        port.onmessage = ({data}) => {
            window.clearTimeout(startup)
            if (data === 'waiting' || finished) return
            signal?.removeEventListener('abort', abort)
            granted = data === 'granted'
            Promise.resolve()
                .then(() => {
                    if (finished) return
                    return callback(granted ? {lost: ownership.signal} : null)
                })
                .then((result) => {
                    if (finished) return
                    finish()
                    resolve(result as T)
                }, fail)
        }
        port.postMessage({name, ifAvailable: options.ifAvailable === true})
    })
}

export function assistantLockManager() {
    if (typeof navigator !== 'undefined' && navigator.locks) {
        return {
            request<T>(name: string, options: LockOptions, callback: WriteLockCallback<T>) {
                return navigator.locks.request(name, options, (lock) => callback(lock ? {} : null))
            }
        }
    }
    if (typeof SharedWorker !== 'undefined') return {request: requestWorkerLock}
    throw new Error(translateGlobal('components.supporting.utils.assistant.assistant.write.lock.bbadb212'))
}
