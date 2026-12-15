'use client'

import {create} from 'zustand'
import type {AudioEdit} from '@/types/audio'

export const useAudioEditor = create<{
    session: (AudioEdit & { scopeKey: string }) | null
    open: (session: AudioEdit & { scopeKey: string }) => void
    patch: (patch: Partial<AudioEdit>) => void
    close: () => void
}>((set) => ({
    session: null,
    open: (session) => set({session}),
    patch: (patch) => set((state) => ({session: state.session ? {...state.session, ...patch} : null})),
    close: () => set({session: null})
}))
