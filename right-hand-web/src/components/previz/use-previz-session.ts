"use client";

import {useTranslation} from '@/locales'
import {useCallback, useEffect, useRef, useState} from "react";
import type {PrevizCommand, PrevizProject, PrevizScene, PrevizWorkingCopyStore,} from '@/types/previz';
import {applyCommands, copy, uid} from '@/utils/previz/core';
import {PrevizConflictError} from "@/utils/previz/gateway";

let fallbackSessionId: string | undefined;

function editorSessionId(): string {
    try {
        const key = "right_hand:previz_editor_session";
        const existing = sessionStorage.getItem(key);
        if (existing) return existing;
        const id = uid();
        sessionStorage.setItem(key, id);
        return id;
    } catch {
        return (fallbackSessionId ??= uid());
    }
}

export function usePrevizSession(
    initial: PrevizProject,
    gateway: PrevizWorkingCopyStore,
    owner: string,
) {
    const translate = useTranslation()
    const [project, setProject] = useState(initial),
        ref = useRef(initial);
    const [saveState, setSaveState] = useState(translate('components.previz.use.previz.session.8f3961f6')),
        [error, setError] = useState(""),
        [conflict, setConflict] = useState(false);
    const [history, setHistory] = useState<{
            past: PrevizScene[];
            future: PrevizScene[];
        }>({past: [], future: []}),
        historyRef = useRef(history);
    const generation = useRef(0),
        savedGeneration = useRef(0),
        revision = useRef(initial.revision),
        inFlight = useRef<Promise<void> | null>(null),
        conflicted = useRef(false),
        mounted = useRef(true),
        recoveryLoaded = useRef(false),
        recoveryDiscarded = useRef(false);
    const [sessionId] = useState(editorSessionId);
    const key = `right_hand:previz_recovery:${owner}:${initial.id}:${sessionId}`;
    const recoveryTimer = useRef<ReturnType<typeof setTimeout> | null>(null);
    const writeRecovery = useCallback(() => {
        if (recoveryDiscarded.current) return;
        if (recoveryTimer.current) clearTimeout(recoveryTimer.current);
        recoveryTimer.current = null;
        if (generation.current === savedGeneration.current) return;
        try {
            localStorage.setItem(
                key,
                JSON.stringify({
                    project: ref.current,
                    baseRevision: revision.current,
                }),
            );
        } catch {
            if (mounted.current)
                setError(translate('components.previz.use.previz.session.1e014008'));
        }
    }, [key, translate]);
    const mutate = useCallback(
        (update: (p: PrevizProject) => PrevizProject) => {
            const next = update(ref.current);
            ref.current = next;
            generation.current++;
            setProject(next);
            setSaveState(translate('components.previz.use.previz.session.82a6855d'));
            if (recoveryTimer.current) clearTimeout(recoveryTimer.current);
            recoveryTimer.current = setTimeout(writeRecovery, 100);
        },
        [writeRecovery, translate],
    );
    const execute = useCallback(
        (commands: PrevizCommand[], patch: Partial<Omit<PrevizProject,'scene' >>= {}
) =>
    {
        const next = applyCommands(ref.current.scene, commands);
        const h = {
            past: [...historyRef.current.past, copy(ref.current.scene)].slice(-50),
            future: [],
        };
        historyRef.current = h;
        setHistory(h);
        mutate((p) => ({...p, ...patch, scene: next}));
    }
,
    [mutate],
)

    const travel = useCallback(
        (direction: "undo" | "redo") => {
            const h = historyRef.current,
                source = direction === "undo" ? h.past : h.future;
            if (!source.length) return;
            const next = source[source.length - 1];
            const updated =
                direction === "undo"
                    ? {
                        past: h.past.slice(0, -1),
                        future: [...h.future, copy(ref.current.scene)],
                    }
                    : {
                        past: [...h.past, copy(ref.current.scene)],
                        future: h.future.slice(0, -1),
                    };
            historyRef.current = updated;
            setHistory(updated);
            mutate((p) => ({...p, scene: copy(next)}));
        },
        [mutate],
    );
    const flush = useCallback(async () => {
        if (recoveryDiscarded.current) return;
        while (inFlight.current) await inFlight.current;
        if (recoveryDiscarded.current) return;
        if (conflicted.current) throw new PrevizConflictError();
        if (generation.current === savedGeneration.current) return;
        const save = async () => {
            const atStart = generation.current,
                snapshot = copy(ref.current);
            if (mounted.current) setSaveState(translate('components.previz.use.previz.session.3cef4381'));
            try {
                const saved = await gateway.save({
                    project: snapshot,
                    expectedRevision: revision.current,
                    operationId: uid(),
                    summary: translate('components.previz.use.previz.session.5172863a'),
                });
                revision.current = saved.revision;
                savedGeneration.current = atStart;
                ref.current = {
                    ...ref.current,
                    revision: saved.revision,
                    versionId: saved.versionId,
                    versions: saved.versions,
                    updatedAt: saved.updatedAt,
                };
                if (generation.current === atStart) localStorage.removeItem(key);
                else {
                    try {
                        localStorage.setItem(
                            key,
                            JSON.stringify({
                                project: ref.current,
                                baseRevision: revision.current,
                            }),
                        );
                    } catch {
                    }
                }
                if (mounted.current) {
                    setProject(ref.current);
                    setSaveState(
                        generation.current === atStart ? translate('components.previz.use.previz.session.8f3961f6') : translate('components.previz.use.previz.session.82a6855d'),
                    );
                }
            } catch (e) {
                if (e instanceof PrevizConflictError) {
                    conflicted.current = true;
                    if (mounted.current) setConflict(true);
                }
                if (mounted.current) {
                    setSaveState(translate('components.previz.use.previz.session.bf2ff699'));
                    setError(e instanceof Error ? e.message : translate('components.previz.use.previz.session.bf2ff699'));
                }
                throw e;
            }
        };
        const pending = save();
        inFlight.current = pending;
        try {
            await pending;
        } finally {
            inFlight.current = null;
        }
    }, [gateway, key, translate]);
    const discardRecovery = useCallback(async () => {
        while (inFlight.current) await inFlight.current.catch(() => undefined);
        recoveryDiscarded.current = true;
        if (recoveryTimer.current) clearTimeout(recoveryTimer.current);
        recoveryTimer.current = null;
        localStorage.removeItem(key);
    }, [key]);
    useEffect(() => {
        mounted.current = true;
        if (!recoveryLoaded.current) {
            recoveryLoaded.current = true;
            let recovery: { project: PrevizProject; baseRevision: number } | undefined;
            try {
                const stored = localStorage.getItem(key);
                if (stored) recovery = JSON.parse(stored);
            } catch {
                setError(translate('components.previz.use.previz.session.ce09c9e3'));
            }
            if (recovery && recovery.project.id === initial.id) {
                try {
                    applyCommands(recovery.project.scene, []);
                    mutate(() => recovery!.project);
                    if (recovery.baseRevision !== initial.revision) {
                        conflicted.current = true;
                        setConflict(true);
                        setError(
                            translate('components.previz.use.previz.session.10d1bd3f'),
                        );
                    } else setError(translate('components.previz.use.previz.session.493ecc8a'));
                } catch {
                    setError(translate('components.previz.use.previz.session.c073a287'));
                }
            }
        }
        const beforeUnload = (e: BeforeUnloadEvent) => {
            if (generation.current !== savedGeneration.current) {
                writeRecovery();
                e.preventDefault();
                e.returnValue = "";
            }
        };
        window.addEventListener("beforeunload", beforeUnload);
        return () => {
            writeRecovery();
            mounted.current = false;
            window.removeEventListener("beforeunload", beforeUnload);
            void flush().catch(() => undefined);
        };
    }, []);
    useEffect(() => {
        if (generation.current === savedGeneration.current || conflict) return;
        const timer = setTimeout(() => {
            void flush().catch(() => undefined);
        }, 350);
        return () => clearTimeout(timer);
    }, [project, flush, conflict]);
    return {
        project,
        ref,
        generation,
        mutate,
        replaceWorkspace: (patch: Partial<PrevizProject>) => {
            const empty = {past: [] as PrevizScene[], future: [] as PrevizScene[]};
            historyRef.current = empty;
            setHistory(empty);
            mutate(p => ({...p, ...patch}));
        },
        execute,
        undo: () => travel("undo"),
        redo: () => travel("redo"),
        canUndo: !!history.past.length,
        canRedo: !!history.future.length,
        flush,
        saveState,
        error,
        setError,
        conflict,
        recoveryKey: key,
        discardRecovery,
        sessionId,
    };
}
