import type { FlowStepDefinition } from '@/types/flow';

export const LEGACY_STUDIO_FLOW_STEPS: readonly FlowStepDefinition[] = [
  {
    id: 'global-setting',
    label: '全局设置',
    description: '确定项目类型、画幅、模型与统一风格。',
    entityType: 'project',
    nodeKind: 'text',
  },
  {
    id: 'story-script',
    label: '故事剧本',
    description: '形成故事结构、人物关系与分集内容。',
    entityType: 'story_script',
    nodeKind: 'text',
  },
  {
    id: 'scene-character',
    label: '场景角色',
    description: '沉淀角色、场景与道具视觉资产。',
    entityType: 'rps_asset',
    nodeKind: 'image',
  },
  {
    id: 'storyboard-script',
    label: '分镜脚本',
    description: '拆解镜头、调度、对白与画面描述。',
    entityType: 'storyboard',
    nodeKind: 'text',
  },
  {
    id: 'storyboard-video',
    label: '分镜视频',
    description: '将分镜图转换为可预览的视频镜头。',
    entityType: 'storyboard_video',
    nodeKind: 'video',
  },
  {
    id: 'dubbing',
    label: '配音',
    description: '生成对白、旁白与完整声音轨。',
    entityType: 'dubbing',
    nodeKind: 'voice',
  },
  {
    id: 'preview',
    label: '成片预览',
    description: '汇总镜头与声音，检查交付质量。',
    entityType: 'preview',
    nodeKind: 'video',
  },
] as const;
