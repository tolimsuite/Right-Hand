export const authoringView = 'right-hand/authoring/index';

type AuthoringKind = 'skill' | 'agent';
export type AuthoringAccess = Record<AuthoringKind, boolean>;

export interface WorkspaceTab {
  view: string;
  title: string;
  authoring?: AuthoringKind;
  fallbackOnly?: true;
}

export interface AdminWorkspace {
  title: string;
  tabs: WorkspaceTab[];
}

export const adminWorkspaces: AdminWorkspace[] = [
  { title: 'Skill 管理', tabs: [
    { view: 'right-hand/skill/index', title: 'Skill 列表' },
    { view: authoringView, title: 'Skill 编制', authoring: 'skill' }
  ] },
  { title: 'Agent 管理', tabs: [
    { view: 'right-hand/runtimeAgent/index', title: '旧版 Agent', fallbackOnly: true },
    { view: authoringView, title: '助手 Agent', authoring: 'agent' }
  ] },
  { title: '音色管理', tabs: [
    { view: 'right-hand/voicelibrary/index', title: '音色库' },
    { view: 'right-hand/voicetag/index', title: '标签管理' }
  ] },
  { title: '错误规则管理', tabs: [
    { view: 'right-hand/errorrule/index', title: '识别规则' },
    { view: 'right-hand/errorlog/index', title: '未识别样本' }
  ] }
];

export function getAuthoringAccess(hasPermission: (permission: string) => boolean): AuthoringAccess {
  return {
    skill: hasPermission('right-hand:skill:list') || hasPermission('right-hand:skill:query') || hasPermission('right-hand:skill:edit'),
    agent: hasPermission('right-hand:assistant:agent:list') || hasPermission('right-hand:assistant:agent:query') ||
      hasPermission('right-hand:assistant:agent:edit')
  };
}

export function authoringKind(search: string): AuthoringKind | undefined {
  const kind = new URLSearchParams(search).get('kind');
  return kind === 'skill' || kind === 'agent' ? kind : undefined;
}

export function authoringTitle(kind?: AuthoringKind) {
  return kind === 'agent' ? '助手 Agent' : kind === 'skill' ? 'Skill 编制' : 'Agent / Skill 编制';
}

export function scopedAuthoringTab(view: string | undefined, path: string, search: string) {
  const kind = view === authoringView ? authoringKind(search) : undefined;
  return kind ? { key: path + '?kind=' + kind, title: authoringTitle(kind) } : undefined;
}

export function entityId(value: string | null): string | undefined {
  return value && /^[1-9]\d{0,19}$/.test(value) ? value : undefined;
}

export function workspaceTabPath(path: string, tab: WorkspaceTab) {
  return tab.authoring ? path + '?kind=' + tab.authoring : path;
}
