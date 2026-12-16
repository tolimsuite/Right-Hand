import {describe, expect, it} from 'vitest'
import {applyTemplateToSnapshot, createEdge as createStudioEdge, createNode as createStudioNode} from './graph'

describe('studioGraph', () => {
    it('creates a node from the shared node metadata', () => {
        const node = createStudioNode(
            'text',
            {x: 12, y: 24},
            {
                title: '剧本',
                prompt: '写一个雨夜故事'
            }
        )

        expect(node.data).toMatchObject({
            kind: 'text',
            title: '剧本',
            prompt: '写一个雨夜故事',
            status: 'empty'
        })
        expect(node.position).toEqual({x: 12, y: 24})
    })

    it('creates typed edges between nodes', () => {
        const source = createStudioNode('text', {x: 0, y: 0})
        const edge = createStudioEdge(source.id, 'target', 'reference')

        expect(edge.source).toBe(source.id)
        expect(edge.target).toBe('target')
        expect(edge.data).toMatchObject({kind: 'reference'})
    })

    it('applies a template without mutating the original snapshot', () => {
        const snapshot = {
            nodes: [],
            edges: [],
            zones: [],
            groups: []
        }
        const next = applyTemplateToSnapshot(snapshot, {
            id: 'template',
            name: '双节点',
            description: '',
            nodes: [
                {
                    kind: 'text',
                    title: '文本',
                    zoneId: 'story-script',
                    position: {x: 0, y: 0}
                },
                {
                    kind: 'image',
                    title: '图片',
                    zoneId: 'scene-character',
                    position: {x: 300, y: 0}
                }
            ],
            edges: [{sourceIndex: 0, targetIndex: 1, kind: 'reference'}]
        })

        expect(snapshot.nodes).toEqual([])
        expect(next.nodes).toHaveLength(2)
        expect(next.edges).toHaveLength(1)
        expect(next.edges[0]).toMatchObject({
            source: next.nodes[0].id,
            target: next.nodes[1].id
        })
    })
})
