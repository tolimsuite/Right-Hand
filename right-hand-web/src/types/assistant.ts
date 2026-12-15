import type {NodeKind as StudioNodeKind} from './';

export type AssistantRole = 'user' | 'assistant';

export interface AssistantCommand {
    type: 'add-node';
    kind: StudioNodeKind;
    title: string;
    prompt: string;
}

export interface AssistantProposal {
    title: string;
    summary: string;
    command: AssistantCommand;
    status: 'pending' | 'accepted' | 'rejected';
}

export interface AssistantMessage {
    id: string;
    role: AssistantRole;
    content: string;
    createdAt: string;
    proposal?: AssistantProposal;
}

export interface AssistantBudget {
    mode: 'manual' | 'auto';
    creditLimit: number;
}
