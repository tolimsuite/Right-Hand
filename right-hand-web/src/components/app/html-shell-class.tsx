'use client'

import {useEffect} from 'react'

export function HtmlShellClass({classes}: { classes: string }) {
    useEffect(() => {
        const list = classes.split(/\s+/).filter(Boolean)
        const element = document.documentElement
        for (const className of list) element.classList.add(className)
        return () => {
            for (const className of list) element.classList.remove(className)
        }
    }, [classes])

    return null
}
