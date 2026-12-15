'use client'

import { createContext } from 'react'

export const StudioCanvasPopoverCloseContext = createContext<(() => void) | null>(null)
