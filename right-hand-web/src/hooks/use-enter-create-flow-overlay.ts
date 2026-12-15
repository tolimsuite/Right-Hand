'use client'

import {create} from 'zustand'

const useEnterCreateFlowOverlayStore = create<{ pending: boolean }>(() => ({
    pending: false
}))

export function beginEnterCreateFlowOverlay() {
    useEnterCreateFlowOverlayStore.setState({pending: true})
}

export function endEnterCreateFlowOverlay() {
    useEnterCreateFlowOverlayStore.setState({pending: false})
}

export function useEnterCreateFlowOverlay() {
    const pending = useEnterCreateFlowOverlayStore((s) => s.pending)

    return {
        enterCreateFlowOverlayPending: pending,
        beginEnterCreateFlowOverlay,
        endEnterCreateFlowOverlay
    }
}
