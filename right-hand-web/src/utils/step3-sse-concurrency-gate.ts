export const MAX_STEP3_SSE = 6

export type Step3SseSlotOwner = 'outer' | 'modal'

export type Step3SseActiveSlot = {
    taskId: number
    owner: Step3SseSlotOwner
    acquiredAt: number
}

export type Step3SseQueueItem = {
    taskId: number
    owner: Step3SseSlotOwner
}

export type Step3SseAcquireDecision =
    | {kind: 'already-active'; active: Step3SseActiveSlot[]; queue: Step3SseQueueItem[]}
    | {kind: 'acquired'; active: Step3SseActiveSlot[]; queue: Step3SseQueueItem[]}
    | {kind: 'enqueued'; active: Step3SseActiveSlot[]; queue: Step3SseQueueItem[]}
    | {
          kind: 'preempt'
          releaseTaskId: number
          active: Step3SseActiveSlot[]
          queue: Step3SseQueueItem[]
      }
    | {kind: 'rejected'; active: Step3SseActiveSlot[]; queue: Step3SseQueueItem[]}

export type Step3SseReleaseDecision = {
    active: Step3SseActiveSlot[]
    queue: Step3SseQueueItem[]
}

function normTaskId(taskId: unknown): number | null {
    const n = Number(taskId)
    if (!Number.isFinite(n) || n <= 0) return null
    return Math.floor(n)
}

function cloneActive(list: Step3SseActiveSlot[]): Step3SseActiveSlot[] {
    return list.map((s) => ({...s}))
}

function cloneQueue(list: Step3SseQueueItem[]): Step3SseQueueItem[] {
    return list.map((q) => ({...q}))
}

export function decideStep3SseAcquire(input: {
    maxSlots: number
    active: Step3SseActiveSlot[]
    queue: Step3SseQueueItem[]
    request: {
        taskId: number
        owner: Step3SseSlotOwner
        allowPreemptOuter?: boolean
        now?: number
    }
}): Step3SseAcquireDecision {
    const taskId = normTaskId(input.request.taskId)
    const active = cloneActive(input.active)
    const queue = cloneQueue(input.queue)
    if (taskId == null) return {kind: 'rejected', active, queue}

    if (active.some((s) => s.taskId === taskId)) {
        return {kind: 'already-active', active, queue}
    }

    if (queue.some((q) => q.taskId === taskId)) {
        return {kind: 'enqueued', active, queue}
    }

    const max = Math.max(1, Math.floor(Number(input.maxSlots) || MAX_STEP3_SSE))
    const now = Number(input.request.now)
    const acquiredAt = Number.isFinite(now) && now > 0 ? now : Date.now()
    const slot: Step3SseActiveSlot = {
        taskId,
        owner: input.request.owner === 'modal' ? 'modal' : 'outer',
        acquiredAt
    }

    if (active.length < max) {
        active.push(slot)
        return {kind: 'acquired', active, queue}
    }

    if (input.request.allowPreemptOuter && slot.owner === 'modal') {
        let oldestOuter: Step3SseActiveSlot | null = null
        for (const s of active) {
            if (s.owner !== 'outer') continue
            if (!oldestOuter || s.acquiredAt < oldestOuter.acquiredAt) oldestOuter = s
        }
        if (oldestOuter) {
            const releaseTaskId = oldestOuter.taskId
            const nextActive = active.filter((s) => s.taskId !== releaseTaskId)
            nextActive.push(slot)
            const nextQueue = queue.filter((q) => q.taskId !== releaseTaskId)
            nextQueue.push({taskId: releaseTaskId, owner: 'outer'})
            return {
                kind: 'preempt',
                releaseTaskId,
                active: nextActive,
                queue: nextQueue
            }
        }
    }

    queue.push({taskId, owner: slot.owner})
    return {kind: 'enqueued', active, queue}
}

export function decideStep3SseRelease(input: {
    active: Step3SseActiveSlot[]
    queue: Step3SseQueueItem[]
    releaseTaskId: number
}): Step3SseReleaseDecision {
    const releaseId = normTaskId(input.releaseTaskId)
    let active = cloneActive(input.active)
    let queue = cloneQueue(input.queue)

    if (releaseId != null) {
        active = active.filter((s) => s.taskId !== releaseId)
        queue = queue.filter((q) => q.taskId !== releaseId)
    }

    return {active, queue}
}

export function decideStep3SseDrainOnce(input: {
    maxSlots: number
    active: Step3SseActiveSlot[]
    queue: Step3SseQueueItem[]
}): {active: Step3SseActiveSlot[]; queue: Step3SseQueueItem[]; drained: Step3SseQueueItem | null} {
    const max = Math.max(1, Math.floor(Number(input.maxSlots) || MAX_STEP3_SSE))
    const active = cloneActive(input.active)
    const queue = cloneQueue(input.queue)
    if (active.length >= max || queue.length === 0) {
        return {active, queue, drained: null}
    }
    const drained = queue[0]!
    return {active, queue: queue.slice(1), drained}
}

let runtimeActive: Step3SseActiveSlot[] = []
let runtimeQueue: Step3SseQueueItem[] = []
let acquireClock = 0

export function resetStep3SseConcurrencyGateForTest() {
    runtimeActive = []
    runtimeQueue = []
    acquireClock = 0
}

export function listActiveStep3SseTaskIds(): number[] {
    return runtimeActive.map((s) => s.taskId)
}

export function listQueuedStep3SseTaskIds(): number[] {
    return runtimeQueue.map((q) => q.taskId)
}

export function hasStep3SseSlot(taskId: number): boolean {
    const tid = normTaskId(taskId)
    if (tid == null) return false
    return runtimeActive.some((s) => s.taskId === tid)
}

export type Step3SseAcquireResult =
    | {kind: 'acquired'}
    | {kind: 'already-active'}
    | {kind: 'enqueued'}
    | {kind: 'preempt'; releaseTaskId: number}
    | {kind: 'rejected'}
    | {kind: 'skipped'}

export function tryAcquireStep3SseSlot(input: {
    taskId: number
    owner: Step3SseSlotOwner
    allowPreemptOuter?: boolean
}): Step3SseAcquireResult {
    acquireClock += 1
    const decision = decideStep3SseAcquire({
        maxSlots: MAX_STEP3_SSE,
        active: runtimeActive,
        queue: runtimeQueue,
        request: {
            taskId: input.taskId,
            owner: input.owner,
            allowPreemptOuter: input.allowPreemptOuter,
            now: acquireClock
        }
    })
    runtimeActive = decision.active
    runtimeQueue = decision.queue
    if (decision.kind === 'preempt') {
        return {kind: 'preempt', releaseTaskId: decision.releaseTaskId}
    }
    if (
        decision.kind === 'acquired' ||
        decision.kind === 'already-active' ||
        decision.kind === 'enqueued' ||
        decision.kind === 'rejected'
    ) {
        return {kind: decision.kind}
    }
    return {kind: 'rejected'}
}

export function releaseStep3SseSlot(taskId: number): void {
    const decision = decideStep3SseRelease({
        active: runtimeActive,
        queue: runtimeQueue,
        releaseTaskId: taskId
    })
    runtimeActive = decision.active
    runtimeQueue = decision.queue
}

export function requeueStep3SseItemToEnd(item: Step3SseQueueItem): void {
    const tid = normTaskId(item.taskId)
    if (tid == null) return
    runtimeQueue = runtimeQueue.filter((q) => q.taskId !== tid)
    runtimeQueue.push({
        taskId: tid,
        owner: item.owner === 'modal' ? 'modal' : 'outer'
    })
}

export function drainStep3SseQueue(onDrain: (item: Step3SseQueueItem) => Step3SseAcquireResult): void {
    let guard = 0
    let consecutiveSkips = 0
    while (guard++ < MAX_STEP3_SSE * 4) {
        const step = decideStep3SseDrainOnce({
            maxSlots: MAX_STEP3_SSE,
            active: runtimeActive,
            queue: runtimeQueue
        })
        if (!step.drained) {
            runtimeActive = step.active
            runtimeQueue = step.queue
            break
        }
        runtimeActive = step.active
        runtimeQueue = step.queue
        const result = onDrain(step.drained)
        if (!result || result.kind === 'enqueued' || result.kind === 'rejected') {
            runtimeQueue = [step.drained, ...runtimeQueue]
            break
        }
        if (result.kind === 'skipped') {
            consecutiveSkips += 1
            if (consecutiveSkips > runtimeQueue.length) break
            continue
        }
        consecutiveSkips = 0
    }
}

export function clearStep3SseConcurrencyGate() {
    runtimeActive = []
    runtimeQueue = []
}
