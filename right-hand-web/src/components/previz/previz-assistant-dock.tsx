"use client";

import {useTranslation} from '@/locales'
import {type ReactNode, useRef} from "react";
import AgentConversationViewport, {
    type AgentConversationViewportHandle
} from '@/components/share/agent-conversation/agent-conversation-viewport';
import {StudioCanvasAssistantLatest} from "@/components/studio/shell/studio-canvas-assistant-latest";
import '@/components/studio/shell/studio-canvas-assistant-interaction-styles';
import {PrevizComposerSurface, PrevizModelingHint} from "./previz-composer-surface";
import './previz-assistant-styles';

export function PrevizAssistantDock({
                                        open,
                                        scopeKey,
                                        updateToken,
                                        initialLoading,
                                        thread,
                                        composer,
                                        onInsertModelingExample,
                                        status,
                                        busy = false,
                                    }: {
    open: boolean;
    scopeKey: string;
    updateToken: string;
    initialLoading: boolean;
    thread: ReactNode;
    composer: ReactNode;
    onInsertModelingExample?: () => void;
    status?: string;
    busy?: boolean;
}) {
    const translate = useTranslation()
    const history = useRef<AgentConversationViewportHandle>(null);
    return (
        <section
            className="pv-conversation-dock canvas-assistant-panel"
            aria-label={translate('components.previz.previz.assistant.dock.6bf2557e')}
            onPointerDown={(event) => event.stopPropagation()}
            onWheel={(event) => event.stopPropagation()}
            onKeyDown={(event) => {
                if (!event.currentTarget.contains(event.target as Node)) return;
                event.stopPropagation();
            }}
        >
            {status ? (
                <div className="pv-conversation-dock__status" role="status" aria-live="polite">
                    <span className={busy ? "pv-pulse-dot" : "pv-dot"}/>
                    {status}
                </div>
            ) : null}
            <AgentConversationViewport ref={history} open={open} scopeKey={scopeKey} updateToken={updateToken}
                                       initialLoading={initialLoading}
                                       className="pv-conversation-dock__history" followContentResize
                                       revealHistory={false}>
                {onInsertModelingExample ? <PrevizModelingHint onInsert={onInsertModelingExample}/> : null}
                {thread}
            </AgentConversationViewport>
            <StudioCanvasAssistantLatest sessionId={scopeKey} onJumpToLatest={() => {
                const reduceMotion = window.matchMedia("(prefers-reduced-motion: reduce)").matches;
                history.current?.scrollToLatest(reduceMotion ? "auto" : "smooth");
            }}/>
            <div className="pv-conversation-dock__composer">
                <PrevizComposerSurface>{composer}</PrevizComposerSurface>
            </div>
        </section>
    );
}
