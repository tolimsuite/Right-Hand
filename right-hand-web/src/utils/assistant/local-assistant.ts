import type { AssistantProposal } from '@/types/assistant';

export interface AssistantReplyDraft {
  content: string;
  proposal?: AssistantProposal;
}

export function createAssistantReply(input: string): AssistantReplyDraft {
  const normalized = input.trim().toLowerCase();

  if (/流程|flow|pipeline|七步|步骤/.test(normalized)) {
    return {
      content:
        '当前工作区只提供自由画布。告诉我画面、镜头或文本内容，我会把它整理成画布节点。',
    };
  }

  if (/图片|画面|image/.test(normalized)) {
    return {
      content: '我会新增一个图片节点，并把当前描述写进它的生成提示词。',
      proposal: {
        title: '添加图片节点',
        summary: '创建角色、场景或分镜画面节点。',
        command: {
          type: 'add-node',
          kind: 'image',
          title: '新图片镜头',
          prompt: input.trim(),
        },
        status: 'pending',
      },
    };
  }

  if (/视频|镜头|video/.test(normalized)) {
    return {
      content: '我会新增一个视频节点，用于承接镜头运动与动态画面。',
      proposal: {
        title: '添加视频节点',
        summary: '创建视频镜头节点并带入当前描述。',
        command: {
          type: 'add-node',
          kind: 'video',
          title: '新视频镜头',
          prompt: input.trim(),
        },
        status: 'pending',
      },
    };
  }

  if (/音频|配音|旁白|voice|audio/.test(normalized)) {
    return {
      content: '我会新增一个音频节点，用于对白、旁白或声音素材。',
      proposal: {
        title: '添加音频节点',
        summary: '创建声音素材节点并带入当前描述。',
        command: {
          type: 'add-node',
          kind: 'voice',
          title: '新声音片段',
          prompt: input.trim(),
        },
        status: 'pending',
      },
    };
  }

  return {
    content:
      '我会把这段内容整理成文本节点。后续可以把文本节点连到图片或视频节点。',
    proposal: {
      title: '添加文本节点',
      summary: '保存创意、脚本或提示词，并作为画布上下文。',
      command: {
        type: 'add-node',
        kind: 'text',
        title: '新创意文本',
        prompt: input.trim(),
      },
      status: 'pending',
    },
  };
}
