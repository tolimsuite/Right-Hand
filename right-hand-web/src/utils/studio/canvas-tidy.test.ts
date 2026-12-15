import {afterEach, describe, expect, it} from 'vitest'
import {i18n} from '@/locales'
import type {CanvasNode} from '@/types'
import {tidyCanvasNodes} from './canvas-tidy'
import {createNode} from './graph'

afterEach(async () => {
    await i18n.setLocale('zh-CN')
})

function assetNode(title: string): CanvasNode {
    const node = createNode('image', {x: 0, y: 0}, {title})
    node.data.flowBinding = {
        role: 'item',
        step: 'scene-character',
        entityType: 'rps_asset',
        projectId: 1,
        episodeId: 0,
        assetType: 'character',
        bindingKey: title
    }
    return node
}

function xByTitle(nodes: CanvasNode[], title: string): number {
    return nodes.find((node) => node.data.title === title)!.position.x
}

describe('canvas tidy localization', () => {
    it('orders untitled asset-node ties using the active locale', async () => {
        const nodes = [assetNode('张'), assetNode('李')]

        await i18n.setLocale('zh-CN')
        const zhNodes = tidyCanvasNodes(nodes, [], 'flow')
        expect(xByTitle(zhNodes, '李')).toBeLessThan(xByTitle(zhNodes, '张'))

        await i18n.setLocale('en-US')
        const enNodes = tidyCanvasNodes(nodes, [], 'flow')
        expect(xByTitle(enNodes, '张')).toBeLessThan(xByTitle(enNodes, '李'))
    })
})
