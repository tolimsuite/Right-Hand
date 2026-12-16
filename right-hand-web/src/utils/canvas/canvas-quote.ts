import {translate as translateGlobal} from '@/locales'
import type {BillingQuoteVO, BillingQuoteWire} from '@/types/business-api'
import {canvasAssistantTransport} from './canvas-assistant-transport'
import {hasCanvasGatewaySession} from './canvas-api-client'
import {AUTH_TOKEN_STORAGE_KEY} from '@/stores/canvas/storage-keys'

export const CANVAS_QUOTE_TIMEOUT_MS = 30_000

export function canvasQuoteIdentity(): string {
    return canvasAssistantTransport.identityKey()
}

export function canvasQuoteConnected(): boolean {
    return typeof window !== 'undefined' && hasCanvasGatewaySession(localStorage.getItem(AUTH_TOKEN_STORAGE_KEY) || '')
}

function canonical(value: unknown): unknown {
    if (Array.isArray(value)) return value.map(canonical)
    if (!value || typeof value !== 'object') return value
    return Object.fromEntries(
        Object.entries(value)
            .sort(([left], [right]) => left.localeCompare(right))
            .map(([key, item]) => [key, canonical(item)])
    )
}

export function canvasQuoteRequestKey(value: unknown): string {
    return value == null ? '' : JSON.stringify(canonical(value))
}

function quoteAmount(value: string | number | null | undefined): number | null | undefined {
    if (value == null) return value
    let nonzeroDecimal = false
    if (typeof value === 'string') {
        const decimal = /^(0|[1-9]\d*)(?:\.(\d+))?(?:[eE]([+-]?\d+))?$/.exec(value)
        if (!decimal || decimal[0] !== value)
            throw new Error(translateGlobal('components.supporting.utils.canvas.canvas.quote.9a2ac2ac'))
        const fraction = decimal[2] ?? '',
            exponent = Number(decimal[3] ?? 0)
        if (!Number.isSafeInteger(exponent))
            throw new Error(translateGlobal('components.supporting.utils.canvas.canvas.quote.9a2ac2ac'))
        const digits = (decimal[1] + fraction).replace(/^0+/, '')
        nonzeroDecimal = digits.length > 0
        const integerLength = digits.length - fraction.length + exponent
        const max = String(Number.MAX_SAFE_INTEGER)
        if (nonzeroDecimal && integerLength > max.length)
            throw new Error(translateGlobal('components.supporting.utils.canvas.canvas.quote.f27f7137'))
        if (nonzeroDecimal && integerLength === max.length) {
            const integer = digits.padEnd(integerLength, '0').slice(0, integerLength)
            if (integer > max || (integer === max && /[1-9]/.test(digits.slice(integerLength)))) {
                throw new Error(translateGlobal('components.supporting.utils.canvas.canvas.quote.f27f7137'))
            }
        }
    } else if (typeof value !== 'number')
        throw new Error(translateGlobal('components.supporting.utils.canvas.canvas.quote.9a2ac2ac'))
    const amount = typeof value === 'number' ? value : Number(value)
    if (
        !Number.isFinite(amount) ||
        amount < 0 ||
        Object.is(amount, -0) ||
        amount > Number.MAX_SAFE_INTEGER ||
        (nonzeroDecimal && amount === 0)
    ) {
        throw new Error(translateGlobal('components.supporting.utils.canvas.canvas.quote.9a2ac2ac'))
    }
    return amount
}

export function assertCanvasQuote(value: BillingQuoteWire | null | undefined): BillingQuoteVO {
    const visited = new WeakSet<object>()

    function normalize(item: BillingQuoteWire | null | undefined): BillingQuoteVO {
        if (!item || item.matched !== true || typeof item.isFree !== 'boolean' || visited.has(item)) {
            throw new Error(
                item?.matched === false
                    ? translateGlobal('components.supporting.utils.canvas.canvas.quote.33e56812')
                    : translateGlobal('components.supporting.utils.canvas.canvas.quote.8467d8af')
            )
        }
        visited.add(item)
        const amountValue = quoteAmount(item.amount),
            preHoldValue = quoteAmount(item.preHoldAmount)
        const amount = preHoldValue ?? amountValue
        const amounts = [amountValue, preHoldValue].filter((value) => value != null)
        if (typeof amount !== 'number' || (item.isFree && amounts.some((value) => value !== 0))) {
            throw new Error(translateGlobal('components.supporting.utils.canvas.canvas.quote.9a2ac2ac'))
        }
        if (item.items != null && !Array.isArray(item.items))
            throw new Error(translateGlobal('components.supporting.utils.canvas.canvas.quote.5e3720e9'))
        const items = item.items == null ? item.items : item.items.map((child) => normalize(child))
        if (item.isFree && items?.some((child) => !child.isFree))
            throw new Error(translateGlobal('components.supporting.utils.canvas.canvas.quote.10394dac'))
        return {...item, amount: amountValue, preHoldAmount: preHoldValue, items}
    }

    return normalize(value)
}

type RunningQuote = {
    identity: string
    controller: AbortController
    owners: Set<symbol>
    settled: boolean
    promise: Promise<BillingQuoteVO>
}
const running = new Map<string, RunningQuote>()

export function invalidateStaleCanvasQuotes(): void {
    const identity = canvasQuoteIdentity()
    const connected = canvasQuoteConnected()
    for (const [key, entry] of running) {
        if (!connected || entry.identity !== identity) {
            entry.controller.abort(
                new Error(translateGlobal('components.supporting.utils.canvas.canvas.quote.4aa2f8f6'))
            )
            running.delete(key)
        }
    }
}

export function requestCanvasQuote(
    scope: string,
    body: unknown,
    execute: (signal: AbortSignal) => Promise<BillingQuoteWire>,
    ownerSignal?: AbortSignal
): Promise<BillingQuoteVO> {
    if (ownerSignal?.aborted) return Promise.reject(ownerSignal.reason)
    if (!canvasQuoteConnected())
        return Promise.reject(new Error(translateGlobal('components.supporting.utils.canvas.canvas.quote.8b28998f')))
    const identity = canvasQuoteIdentity()
    invalidateStaleCanvasQuotes()
    const key = JSON.stringify([identity, scope, canvasQuoteRequestKey(body)])
    let entry = running.get(key)
    if (!entry) {
        const controller = new AbortController()
        let timer: ReturnType<typeof setTimeout>
        const interrupted = new Promise<never>((_, reject) => {
            controller.signal.addEventListener('abort', () => reject(controller.signal.reason), {once: true})
            timer = setTimeout(
                () =>
                    controller.abort(
                        Object.assign(
                            new Error(translateGlobal('components.supporting.utils.canvas.canvas.quote.42c77956')),
                            {code: 'CANVAS_QUOTE_TIMEOUT'}
                        )
                    ),
                CANVAS_QUOTE_TIMEOUT_MS
            )
        })
        const work = Promise.resolve().then(() => {
            controller.signal.throwIfAborted()
            return execute(controller.signal)
        })
        const promise = Promise.race([work, interrupted]).then((value) => {
            controller.signal.throwIfAborted()
            if (!canvasQuoteConnected() || canvasQuoteIdentity() !== identity)
                throw new Error(translateGlobal('components.supporting.utils.canvas.canvas.quote.4aa2f8f6'))
            return assertCanvasQuote(value)
        })
        const created: RunningQuote = {identity, controller, owners: new Set(), settled: false, promise}
        created.promise = promise.finally(() => {
            created.settled = true
            clearTimeout(timer)
            if (running.get(key) === created) running.delete(key)
        })
        running.set(key, created)
        entry = created
    }
    const shared = entry,
        owner = Symbol('quote-owner')
    shared.owners.add(owner)
    return new Promise<BillingQuoteVO>((resolve, reject) => {
        let finished = false
        const release = () => {
            ownerSignal?.removeEventListener('abort', aborted)
            shared.owners.delete(owner)
            if (!shared.owners.size && !shared.settled) {
                shared.controller.abort(
                    new Error(translateGlobal('components.supporting.utils.canvas.canvas.quote.5367475d'))
                )
                if (running.get(key) === shared) running.delete(key)
            }
        }
        const aborted = () => {
            if (finished) return
            finished = true
            release()
            reject(ownerSignal?.reason)
        }
        ownerSignal?.addEventListener('abort', aborted, {once: true})
        shared.promise.then(
            (value) => {
                if (finished) return
                finished = true
                release()
                try {
                    resolve(structuredClone(value))
                } catch (reason) {
                    reject(reason)
                }
            },
            (reason) => {
                if (finished) return
                finished = true
                release()
                reject(reason)
            }
        )
        if (ownerSignal?.aborted) aborted()
    })
}
