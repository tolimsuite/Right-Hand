import {translate as translateGlobal} from '@/locales'
import type {AssistantProposal} from '@/types/assistant';

export interface AssistantReplyDraft {
    content: string;
    proposal?: AssistantProposal;
}

export function createAssistantReply(input: string): AssistantReplyDraft {
    const normalized = input.trim().toLowerCase();

    if (/流程|flow|pipeline|七步|步骤/.test(normalized)) {
        return {
            content:
                translateGlobal('components.supporting.utils.assistant.local.assistant.85dd0b8e'),
        };
    }

    if (/图片|画面|image/.test(normalized)) {
        return {
            content: translateGlobal('components.supporting.utils.assistant.local.assistant.1a5976c6'),
            proposal: {
                title: translateGlobal('components.supporting.utils.assistant.local.assistant.17471b1f'),
                summary: translateGlobal('components.supporting.utils.assistant.local.assistant.72bb9280'),
                command: {
                    type: 'add-node',
                    kind: 'image',
                    title: translateGlobal('components.supporting.utils.assistant.local.assistant.6db842fa'),
                    prompt: input.trim(),
                },
                status: 'pending',
            },
        };
    }

    if (/视频|镜头|video/.test(normalized)) {
        return {
            content: translateGlobal('components.supporting.utils.assistant.local.assistant.4960ace2'),
            proposal: {
                title: translateGlobal('components.supporting.utils.assistant.local.assistant.c5c02841'),
                summary: translateGlobal('components.supporting.utils.assistant.local.assistant.46a65767'),
                command: {
                    type: 'add-node',
                    kind: 'video',
                    title: translateGlobal('components.supporting.utils.assistant.local.assistant.57456d6c'),
                    prompt: input.trim(),
                },
                status: 'pending',
            },
        };
    }

    if (/音频|配音|旁白|voice|audio/.test(normalized)) {
        return {
            content: translateGlobal('components.supporting.utils.assistant.local.assistant.5ba16db3'),
            proposal: {
                title: translateGlobal('components.supporting.utils.assistant.local.assistant.9a4f4ded'),
                summary: translateGlobal('components.supporting.utils.assistant.local.assistant.e95eb682'),
                command: {
                    type: 'add-node',
                    kind: 'voice',
                    title: translateGlobal('components.supporting.utils.assistant.local.assistant.9f684061'),
                    prompt: input.trim(),
                },
                status: 'pending',
            },
        };
    }

    return {
        content:
            translateGlobal('components.supporting.utils.assistant.local.assistant.4fd2aae3'),
        proposal: {
            title: translateGlobal('components.supporting.utils.assistant.local.assistant.d060239f'),
            summary: translateGlobal('components.supporting.utils.assistant.local.assistant.ceb2c137'),
            command: {
                type: 'add-node',
                kind: 'text',
                title: translateGlobal('components.supporting.utils.assistant.local.assistant.7b0ade89'),
                prompt: input.trim(),
            },
            status: 'pending',
        },
    };
}
