import {create} from 'zustand';
import {i18n, translate} from '@/locales';
import type {AssistantBudget, AssistantMessage, AssistantProposal,} from '@/types/assistant';
import {createAssistantReply} from '@/utils/assistant/local-assistant';

const WELCOME_MESSAGE_ID = 'assistant-welcome';
const WELCOME_MESSAGE_KEY = 'components.supporting.stores.assistant.session.75787900';

function createWelcomeMessage(): AssistantMessage {
    return {
        id: WELCOME_MESSAGE_ID,
        role: 'assistant',
        content: translate(WELCOME_MESSAGE_KEY),
        createdAt: new Date().toISOString(),
    };
}

let replyTimer: ReturnType<typeof setTimeout> | undefined;
let requestSequence = 0;

interface AssistantSessionState {
    messages: AssistantMessage[];
    isResponding: boolean;
    budget: AssistantBudget;
    sendMessage: (content: string) => void;
    stop: () => void;
    clear: () => void;
    setBudget: (budget: AssistantBudget) => void;
    resolveProposal: (
        messageId: string,
        status: AssistantProposal['status'],
    ) => void;
}

export const useAssistantSession = create<AssistantSessionState>((set, get) => ({
    messages: [createWelcomeMessage()],
    isResponding: false,
    budget: {
        mode: 'manual',
        creditLimit: 120,
    },

    sendMessage: (content) => {
        const trimmed = content.trim();
        if (!trimmed || get().isResponding) return;

        const requestId = ++requestSequence;
        const userMessage: AssistantMessage = {
            id: `message-${crypto.randomUUID()}`,
            role: 'user',
            content: trimmed,
            createdAt: new Date().toISOString(),
        };

        set((state) => ({
            messages: [...state.messages, userMessage],
            isResponding: true,
        }));

        replyTimer = setTimeout(() => {
            if (requestId !== requestSequence) return;

            const reply = createAssistantReply(trimmed);
            const assistantMessage: AssistantMessage = {
                id: `message-${crypto.randomUUID()}`,
                role: 'assistant',
                content: reply.content,
                createdAt: new Date().toISOString(),
                proposal: reply.proposal,
            };

            set((state) => ({
                messages: [...state.messages, assistantMessage],
                isResponding: false,
            }));
        }, 450);
    },

    stop: () => {
        requestSequence += 1;
        if (replyTimer) clearTimeout(replyTimer);
        replyTimer = undefined;
        set({isResponding: false});
    },

    clear: () => {
        requestSequence += 1;
        if (replyTimer) clearTimeout(replyTimer);
        replyTimer = undefined;
        set({
            messages: [createWelcomeMessage()],
            isResponding: false,
        });
    },

    setBudget: (budget) => set({budget}),

    resolveProposal: (messageId, status) => {
        set((state) => ({
            messages: state.messages.map((message) =>
                message.id === messageId && message.proposal
                    ? {
                        ...message,
                        proposal: {
                            ...message.proposal,
                            status,
                        },
                    }
                    : message,
            ),
        }));
    },
}));

i18n.onLocaleChange(() => {
    const state = useAssistantSession.getState();
    if (!state.messages.some((message) => message.id === WELCOME_MESSAGE_ID)) return;
    useAssistantSession.setState({
        messages: state.messages.map((message) =>
            message.id === WELCOME_MESSAGE_ID
                ? {...message, content: translate(WELCOME_MESSAGE_KEY)}
                : message,
        ),
    });
});
