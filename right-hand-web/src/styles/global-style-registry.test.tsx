import {act} from 'react'
import {createRoot} from 'react-dom/client'
import {describe, expect, it} from 'vitest'
import {GlobalStyleHost, registerGlobalStyle} from './global-style-registry'

describe('global style registry', () => {
    it('mounts each registered style once and replaces it in place', () => {
        const container = document.createElement('div')
        const root = createRoot(container)
        let firstRenderCount = 0
        let replacementRenderCount = 0
        const FirstStyle = () => {
            firstRenderCount += 1
            return null
        }
        const ReplacementStyle = () => {
            replacementRenderCount += 1
            return null
        }

        act(() => root.render(<GlobalStyleHost />))
        act(() => registerGlobalStyle('test/global-style', FirstStyle))
        act(() => registerGlobalStyle('test/global-style', FirstStyle))

        expect(firstRenderCount).toBe(1)

        act(() => registerGlobalStyle('test/global-style', ReplacementStyle))

        expect(replacementRenderCount).toBe(1)
        expect(firstRenderCount).toBe(1)

        act(() => root.unmount())
    })
})
