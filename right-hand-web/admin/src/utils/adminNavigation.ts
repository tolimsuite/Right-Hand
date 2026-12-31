import { adminWorkspaces, workspaceTabPath, type AuthoringAccess, type WorkspaceTab } from './adminWorkspaces.ts';

/**
 * Backend menus issued before the RightHand namespace migration still carry retired component paths.
 * Normalize aliases at the rendering boundary only; API paths and stored permission data remain compatible.
 */
export function rightHandAdminView(view: string): string {
  const rules: Array<[RegExp, string]> = [
    [/^aid\/aidscript(?=\/|$)/, 'right-hand/script'],
    [/^aid\/aidcomicepisode(?=\/|$)/, 'right-hand/comic-episode'],
    [/^aid\/aidcomicasset(?=\/|$)/, 'right-hand/comic-asset'],
    [/^aid\/aidproject(?=\/|$)/, 'right-hand/project'],
    [/^aidconfig\/aidconfig(?=\/|$)/, 'right-hand-config/right-hand-config'],
    [/^aidconfig\//, 'right-hand-config/'],
    [/^aid\//, 'right-hand/'],
  ];
  for (const [pattern, replacement] of rules) {
    if (pattern.test(view)) return view.replace(pattern, replacement);
  }
  return view;
}

/** Menu presentation is applied after authorization and never rewrites a registered route. */
const sections = [
  { title: '内容运营与审核', icon: 'eye-open', groups: [
    { title: '案例广场', views: ['right-hand/audit/index', 'right-hand/canvasAudit/index', 'right-hand/publishmanage/index', 'commercial/discovery/index'] },
    { title: '站点内容', views: ['right-hand/homebanner/index', 'right-hand/notice/index', 'right-hand/notification/index', 'right-hand/faq/index'] },
  ] },
  { title: '任务与监控', icon: 'monitor', groups: [
    { title: '任务排查', views: ['system/mediaTaskAnomaly/index', 'right-hand/error-handling/index', 'right-hand/extracttask/index', 'right-hand/errorlog/index', 'right-hand/model-request-log/index'] },
    { title: '运行监控', views: ['right-hand/modelmonitor/index', 'right-hand/providerbalance/index', 'canvas/session/index', 'monitor/server/index'] },
  ] },
  { title: '用户与财务', icon: 'money', groups: [
    { title: '用户管理', views: ['right-hand/extenduserprofile/index'] },
    { title: '交易与流水', views: ['right-hand/balancelog/index'] },
  ] },
  { title: '项目与素材', icon: 'list', groups: [
    { title: '项目', views: ['canvas/project/index', 'comic/workspace/index', 'right-hand/script/index', 'right-hand/comic-episode/index', 'right-hand/storyboard/index', 'right-hand/pisodeeditor/index', 'right-hand/genrecord/index', 'right-hand/scenecp/index', 'right-hand/rolepropsceneform/index', 'right-hand/assetuser/index', 'right-hand/audioasset/index'] },
    { title: '素材', views: ['right-hand/comic-asset/index', 'right-hand/voicelibrary/index', 'right-hand/voicetag/index', 'right-hand/canvasModels/index'] },
  ] },
  { title: '智能体与 Skill', icon: 'robot', groups: [
    { title: '能力管理', views: ['right-hand/skill/index', 'right-hand/runtimeAgent/index', 'right-hand/businessGroup/index'] },
    { title: '运行排查', views: ['right-hand/assistant/index'] },
    { title: '内容编制', views: ['right-hand/promptlib/index'] },
  ] },
  { title: '配置中心', icon: 'setting', groups: [
    { title: '模型与计费', views: ['right-hand/aimanage/index'] },
    { title: '业务接入', views: ['right-hand/orchestration/index', 'right-hand/funcconfig/index', 'agent/index', 'right-hand/genagentpool/index'] },
    { title: '画布与预演台', views: ['right-hand/compute/index', 'canvas/config/index', 'canvas/entitlement/index'] },
    { title: '站点与运营', views: ['right-hand-config/right-hand-config/index', 'right-hand/seo/index'] },
    { title: '错误规则', views: ['right-hand/errorrule/index'] },
    { title: '系统配置', views: ['system/menu/index', 'system/config/index', 'monitor/job/index'] },
  ] },
  { title: '后台权限与审计', icon: 'system', groups: [
    { title: '管理员与会话', views: ['system/organization/index', 'system/user/index', 'system/role/index', 'monitor/online/index'] },
    { title: '审计日志', views: ['monitor/operlog/index', 'monitor/logininfor/index', 'canvas/audit/index'] },
  ] },
];

// Removed/unsupported admin businesses stay unreachable from both menu and route loading.
export const excludedAdminViews = new Set([
  'system/notice/index',
  'commercial/skill/index',
  'monitor/logininfor/index',
  'right-hand-config/upgrade/index',
  'right-hand-config/upgrade'
]);
const excluded = excludedAdminViews;

export interface NavigationItem<T> {
  key: string;
  title: string;
  icon?: string;
  view?: string;
  aliases?: string[];
  value?: T;
  children?: NavigationItem<T>[];
}

export function organizeNavigation<T>(
  roots: NavigationItem<T>[],
  authoring: AuthoringAccess = { skill: true, agent: true }
): NavigationItem<T>[] {
  const byView = new Map<string, NavigationItem<T>[]>();
  const mapped = new Set(sections.flatMap(section => section.groups.flatMap(group => group.views)));
  for (const workspace of adminWorkspaces) {
    for (const tab of workspace.tabs) mapped.add(tab.view);
  }
  function visit(item: NavigationItem<T>): NavigationItem<T>[] {
    if (item.view) item = { ...item, view: rightHandAdminView(item.view) };
    if (item.view && excluded.has(item.view)) return [];
    if (item.view && mapped.has(item.view)) {
      const entries = byView.get(item.view) ?? [];
      entries.push(item);
      byView.set(item.view, entries);
      return [];
    }
    if (!item.children) return [item];
    const children = item.children.flatMap(visit);
    return children.length ? [{ ...item, children }] : [];
  }
  const custom = roots.flatMap(visit);
  const findTab = (tab: WorkspaceTab) => tab.authoring && !authoring[tab.authoring]
    ? undefined : byView.get(tab.view)?.[0];

  for (const { title, tabs } of adminWorkspaces) {
    const available = tabs.flatMap(tab => {
      const menu = findTab(tab);
      return menu ? [{ tab, menu, key: workspaceTabPath(menu.key, tab) }] : [];
    });
    if (available.length === 0) continue;
    const entry = available.find(({ tab }) => !tab.fallbackOnly) ?? available[0];
    const aliases = available.map(item => item.key);
    const editor = available.find(item => item.tab.authoring);
    if (editor && (editor.tab.authoring === 'skill' || !authoring.skill)) aliases.push(editor.menu.key);
    byView.set(tabs[0].view, [{ ...entry.menu, title, key: entry.key, aliases }]);
    for (const tab of tabs.slice(1)) {
      if (!tab.authoring) byView.delete(tab.view);
    }
  }
  const result: NavigationItem<T>[] = [];
  sections.forEach((section, index) => {
    const key = 'admin-area:' + index;
    const children: NavigationItem<T>[] = [];
    section.groups.forEach((group, position) => {
      const pages = group.views.flatMap(view => byView.get(view) ?? []);
      if (pages.length) children.push({ key: key + '/' + position, title: group.title, children: pages });
    });
    if (children.length) result.push({ key, title: section.title, icon: section.icon, children });
  });
  return result.concat(custom);
}
