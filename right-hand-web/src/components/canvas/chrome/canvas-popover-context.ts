'use client'

import { createContext } from 'react'

export const CanvasPopoverCloseContext = createContext<(() => void) | null>(null)
