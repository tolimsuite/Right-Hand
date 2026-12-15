'use client'

import { useEffect } from 'react'

export function HtmlShellClass({ classes }: { classes: string }) {
  useEffect(() => {
    const list = classes.split(/\s+/).filter(Boolean)
    const el = document.documentElement
    for (const c of list) el.classList.add(c)
    return () => {
      for (const c of list) el.classList.remove(c)
    }
  }, [classes])

  return null
}
