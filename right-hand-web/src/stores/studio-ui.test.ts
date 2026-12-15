import { beforeEach, describe, expect, it } from 'vitest';
import { useStudioUiStore } from './studio-ui';

describe('studioUi store', () => {
  beforeEach(() => {
    useStudioUiStore.setState({
      readOnly: false,
      studioMode: 'free',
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
    const nodeId = useStudioUiStore.getState().addNode(
      'text',
      { x: 80, y: 80 },
      { title: 'Draft' },
    );

    expect(useStudioUiStore.getState().nodes).toHaveLength(1);
    expect(useStudioUiStore.getState().selectedNodeIds).toEqual([nodeId]);

    useStudioUiStore.getState().undo();

    expect(useStudioUiStore.getState().nodes).toEqual([]);
    expect(useStudioUiStore.getState().historyFuture).toHaveLength(1);
  });

  it('seeds the default flow zones when switching to flow mode', () => {
    useStudioUiStore.getState().setStudioMode('flow');

    expect(useStudioUiStore.getState().studioMode).toBe('flow');
    expect(useStudioUiStore.getState().zones.length).toBeGreaterThan(0);
  });

  it('rejects a self connection without adding an edge', () => {
    const nodeId = useStudioUiStore.getState().addNode('text');
    const edge = useStudioUiStore.getState().addUserConnection({
      source: nodeId,
      target: nodeId,
      sourceHandle: null,
      targetHandle: null,
    });

    expect(edge).toBeUndefined();
    expect(useStudioUiStore.getState().edges).toEqual([]);
  });
});
