import {describe, expect, it} from 'vitest';
import {createAssistantReply} from './local-assistant';
import {useAssistantSession} from '@/stores/assistant-session';

describe('createAssistantReply', () => {
    it('keeps the welcome message on the free canvas', () => {
        const welcome = useAssistantSession.getState().messages[0]?.content ?? '';

        expect(welcome).toContain('自由画布');
        expect(welcome).not.toContain('七步');
    });

    it('declines flow orchestration requests in the free canvas', () => {
        const reply = createAssistantReply('把七步流程放到画布上');

        expect(reply.proposal).toBeUndefined();
        expect(reply.content).toContain('自由画布');
    });

    it('maps media requests to typed add-node commands', () => {
        expect(createAssistantReply('生成一个雨夜镜头的视频').proposal?.command).toMatchObject({
            type: 'add-node',
            kind: 'video',
        });
        expect(createAssistantReply('来一张角色图片').proposal?.command).toMatchObject({
            type: 'add-node',
            kind: 'image',
        });
        expect(createAssistantReply('添加一段旁白').proposal?.command).toMatchObject({
            type: 'add-node',
            kind: 'voice',
        });
    });

    it('falls back to a text proposal for general content', () => {
        const reply = createAssistantReply('雨夜、旧城区、寻找失踪的哥哥');

        expect(reply.proposal?.command).toMatchObject({
            type: 'add-node',
            kind: 'text',
            prompt: '雨夜、旧城区、寻找失踪的哥哥',
        });
    });
});
