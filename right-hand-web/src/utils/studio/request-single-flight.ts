import {translate as translateGlobal} from '@/locales'

const requestInflight = new Map<string, Promise<unknown>>()

function orderedReadParameters(value: unknown): unknown {
    if (Array.isArray(value)) return value.map(orderedReadParameters)
    if (value && typeof value === 'object')
        return Object.fromEntries(
            Object.entries(value)
                .sort(([a], [b]) => (a < b ? -1 : a > b ? 1 : 0))
                .map(([key, item]) => [key, orderedReadParameters(item)])
        )
    return value
}

export function runReadSingleFlight<T>(
    getIdentity: () => string,
    operation: string,
    parameters: unknown,
    request: (snapshot: unknown) => Promise<T>
): Promise<T> {
    try {
        const identity = getIdentity()
        if (!identity.trim() || !operation.trim())
            throw new Error(translateGlobal('components.utils.studio.request.single.flight.cf5423ad'))
        const serialized = JSON.stringify(parameters)
        const snapshot: unknown = serialized === undefined ? undefined : JSON.parse(serialized)
        const parameterKey = serialized === undefined ? 'undefined' : JSON.stringify(orderedReadParameters(snapshot))
        const key = JSON.stringify(['read', identity, operation, parameterKey])
        const assertIdentity = () => {
            if (getIdentity() !== identity)
                throw Object.assign(
                    new Error(translateGlobal('components.utils.studio.request.single.flight.47049b13')),
                    {code: 'STUDIO_READ_IDENTITY_CHANGED'}
                )
        }
        assertIdentity()
        const existing = requestInflight.get(key)
        if (existing) return existing as Promise<T>
        let resolve!: (value: T) => void
        let reject!: (error: unknown) => void
        const pending = new Promise<T>((yes, no) => {
            resolve = yes
            reject = no
        })
        const promise = pending.finally(() => {
            if (requestInflight.get(key) === promise) requestInflight.delete(key)
        })
        requestInflight.set(key, promise)
        try {
            Promise.resolve(request(snapshot))
                .then((value) => {
                    assertIdentity()
                    return value
                })
                .then(resolve, reject)
        } catch (error) {
            reject(error)
        }
        return promise
    } catch (error) {
        return Promise.reject(error)
    }
}

export function runRequestSingleFlight<T>(key: string, request: () => Promise<T>): Promise<T> {
    const normalizedKey = String(key || '').trim()
    if (!normalizedKey) return request()

    const existing = requestInflight.get(normalizedKey)
    if (existing) return existing as Promise<T>

    const promise: Promise<T> = Promise.resolve()
        .then(request)
        .finally(() => {
            if (requestInflight.get(normalizedKey) === promise) {
                requestInflight.delete(normalizedKey)
            }
        })
    requestInflight.set(normalizedKey, promise)
    return promise
}
