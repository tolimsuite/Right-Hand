import {EdgeChangeset, NodeChangeset} from '@xyflow/react';
import {beforeEach, describe, expect, it} from 'vitest';
import {useUiStore} from './ui';

describe('ui store', () => {
    beforeEach(() => {
        useUiStore.setState({
            readOnly: false,
            canvasMode: 'free',
            nodes: [],
            edges: [],
            zones: [],
            groups: [],
            selectedNodeIds: [],
            activeNodeId: null,
            historyPast: [],
            historyFuture: [],
            transactionBaseline: null,
            saveStatus: 'idle',
        });
    });

    it('adds a node and undoes the change', () => {
        const nodeId = useUiStore.getState().addNode(
            'text',
            {x: 80, y: 80},
            {title: 'Draft'},
        );

        expect(useUiStore.getState().nodes).toHaveLength(1);
        expect(useUiStore.getState().selectedNodeIds).toEqual([nodeId]);

        useUiStore.getState().undo();

        expect(useUiStore.getState().nodes).toEqual([]);
        expect(useUiStore.getState().historyFuture).toHaveLength(1);
    });

    it('seeds the default flow zones when switching to flow mode', () => {
        useUiStore.getState().setCanvasMode('flow');

        expect(useUiStore.getState().canvasMode).toBe('flow');
        expect(useUiStore.getState().zones.length).toBeGreaterThan(0);
    });

    it('rejects a self connection without adding an edge', () => {
        const nodeId = useUiStore.getState().addNode('text');
        const reason = useUiStore.getState().addUserConnection({
            source: nodeId,
            target: nodeId,
            sourceHandle: null,
            targetHandle: null,
        });

        expect(reason).toBeUndefined();
        expect(useUiStore.getState().edges).toEqual([]);
    });

    it('applies node selection changesets', () => {
        const nodeId = useUiStore.getState().addNode('text');

        useUiStore.getState().applyNodeChanges(
            new NodeChangeset([{id: nodeId, type: 'select', selected: false}]),
        );

        expect(useUiStore.getState().selectedNodeIds).toEqual([]);
    });

    it('applies edge selection changesets', () => {
        const sourceId = useUiStore.getState().addNode('text');
        const targetId = useUiStore.getState().addNode('image');
        useUiStore.setState({
            edges: [{
                id: 'edge-1',
                source: sourceId,
                target: targetId,
                type: 'smoothstep',
            }],
        });

        useUiStore.getState().applyEdgeChanges(
            new EdgeChangeset([{id: 'edge-1', type: 'select', selected: true}]),
        );

        expect(useUiStore.getState().edges[0]?.selected).toBe(true);
    });
});
