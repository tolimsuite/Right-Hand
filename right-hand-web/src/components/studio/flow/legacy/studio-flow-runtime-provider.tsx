import {createContext, type ReactNode, useCallback, useContext, useMemo, useState,} from 'react';
import {useTranslation} from '@/locales';
import {useUiStore as useStudioUiStore} from "@/stores/canvas/ui";
import type {FlowStepDefinition} from '@/types/flow';
import type {FlowStep as StudioFlowStep, NodeStatus as StudioNodeStatus,} from "@/types";
import {LEGACY_STUDIO_FLOW_STEPS} from './legacy-studio-flow-steps';

export interface StudioFlowStepRuntime {
    definition: FlowStepDefinition;
    nodeId: string | null;
    prompt: string;
    documentContent: string;
    status: StudioNodeStatus;
}

interface StudioFlowRuntimeValue {
    steps: StudioFlowStepRuntime[];
    activeStep: StudioFlowStepRuntime | null;
    completedCount: number;
    progressPercent: number;
    hasFlowGraph: boolean;
    isUiOpen: boolean;
    isEditorOpen: boolean;
    openUi: () => void;
    closeUi: () => void;
    resetUi: () => void;
    selectStep: (step: StudioFlowStep) => void;
    openStep: (step: StudioFlowStep) => void;
    closeStepEditor: () => void;
    completeStep: (step: StudioFlowStep) => void;
}

const StudioFlowRuntimeContext =
    createContext<StudioFlowRuntimeValue | null>(null);

export interface StudioFlowRuntimeProviderProps {
    children: ReactNode;
}

export function StudioFlowRuntimeProvider({
                                              children,
                                          }: StudioFlowRuntimeProviderProps) {
    const translate = useTranslation();
    const nodes = useStudioUiStore((state) => state.nodes);
    const setCanvasMode = useStudioUiStore((state) => state.setCanvasMode);
    const selectNodes = useStudioUiStore((state) => state.selectNodes);
    const updateNodeData = useStudioUiStore((state) => state.updateNodeData);
    const [activeStepId, setActiveStepId] = useState<StudioFlowStep | null>(null);
    const [isUiOpen, setIsUiOpen] = useState(true);
    const [isEditorOpen, setIsEditorOpen] = useState(false);

    const steps = useMemo(
        () =>
            LEGACY_STUDIO_FLOW_STEPS.map((step) => {
                const definition: FlowStepDefinition = {
                    id: step.id,
                    label: translate(step.labelKey),
                    description: translate(step.descriptionKey),
                    entityType: step.entityType,
                    nodeKind: step.nodeKind,
                };
                const node = nodes.find(
                    (item) => item.data.flowBinding?.step === definition.id,
                );

                return {
                    definition,
                    nodeId: node?.id ?? null,
                    prompt: node?.data.prompt ?? '',
                    documentContent: node?.data.documentContent ?? '',
                    status: node?.data.status ?? 'empty',
                };
            }),
        [nodes, translate],
    );

    const ensureStepNode = useCallback((step: StudioFlowStep) => {
        const findNode = () =>
            useStudioUiStore
                .getState()
                .nodes.find((node) => node.data.flowBinding?.step === step);

        let node = findNode();
        if (!node) {
            useStudioUiStore.getState().setCanvasMode('flow');
            node = findNode();
        }

        return node ?? null;
    }, []);

    const openUi = useCallback(() => {
        setCanvasMode('flow');
        setIsUiOpen(true);
    }, [setCanvasMode]);

    const closeUi = useCallback(() => {
        setIsUiOpen(false);
        setIsEditorOpen(false);
    }, []);

    const resetUi = useCallback(() => {
        setActiveStepId(null);
        setIsEditorOpen(false);
        setIsUiOpen(true);
        selectNodes([]);
    }, [selectNodes]);

    const selectStep = useCallback(
        (step: StudioFlowStep) => {
            const node = ensureStepNode(step);
            if (!node) return;
            setActiveStepId(step);
            selectNodes([node.id]);
        },
        [ensureStepNode, selectNodes],
    );

    const openStep = useCallback(
        (step: StudioFlowStep) => {
            const node = ensureStepNode(step);
            if (!node) return;
            setActiveStepId(step);
            setIsUiOpen(true);
            setIsEditorOpen(true);
            selectNodes([node.id]);
        },
        [ensureStepNode, selectNodes],
    );

    const closeStepEditor = useCallback(() => {
        setIsEditorOpen(false);
    }, []);

    const completeStep = useCallback(
        (step: StudioFlowStep) => {
            const node = ensureStepNode(step);
            if (!node) return;
            updateNodeData(node.id, {status: 'success'});
            setActiveStepId(step);
            selectNodes([node.id]);
        },
        [ensureStepNode, selectNodes, updateNodeData],
    );

    const activeStep = useMemo(
        () =>
            steps.find((step) => step.definition.id === activeStepId) ?? null,
        [activeStepId, steps],
    );
    const completedCount = steps.filter(
        (step) => step.status === 'success',
    ).length;
    const progressPercent = Math.round(
        (completedCount / LEGACY_STUDIO_FLOW_STEPS.length) * 100,
    );
    const hasFlowGraph = steps.some((step) => step.nodeId !== null);
    const value = useMemo<StudioFlowRuntimeValue>(
        () => ({
            steps,
            activeStep,
            completedCount,
            progressPercent,
            hasFlowGraph,
            isUiOpen,
            isEditorOpen,
            openUi,
            closeUi,
            resetUi,
            selectStep,
            openStep,
            closeStepEditor,
            completeStep,
        }),
        [
            activeStep,
            closeStepEditor,
            closeUi,
            completeStep,
            completedCount,
            hasFlowGraph,
            isEditorOpen,
            isUiOpen,
            openStep,
            openUi,
            progressPercent,
            resetUi,
            selectStep,
            steps,
        ],
    );

    return (
        <StudioFlowRuntimeContext.Provider value={value}>
            {children}
        </StudioFlowRuntimeContext.Provider>
    );
}

export function useStudioFlowRuntime(): StudioFlowRuntimeValue {
    const runtime = useContext(StudioFlowRuntimeContext);
    if (!runtime) {
        throw new Error(
            'useStudioFlowRuntime must be used within StudioFlowRuntimeProvider.',
        );
    }
    return runtime;
}
