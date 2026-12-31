import assert from 'node:assert/strict';
import {
  excludedAdminViews,
  organizeNavigation,
  rightHandAdminView
} from '../src/utils/adminNavigation.ts';

assert.equal(rightHandAdminView('aidconfig/upgrade/index'), 'right-hand-config/upgrade/index');
assert.equal(rightHandAdminView('right-hand-config/upgrade/index'), 'right-hand-config/upgrade/index');
assert.ok(excludedAdminViews.has('right-hand-config/upgrade/index'));
assert.ok(excludedAdminViews.has('right-hand-config/upgrade'));

const routes = [
  {
    key: '/system',
    title: '系统管理',
    children: [
      { key: '/system/menu', title: '菜单管理', view: 'system/menu/index' },
      { key: '/system/config', title: '参数设置', view: 'system/config/index' },
      { key: '/system/upgrade', title: '项目升级配置', view: 'right-hand-config/upgrade/index' },
      { key: '/system/upgrade-legacy', title: '旧升级配置', view: 'aidconfig/upgrade/index' }
    ]
  },
  {
    key: '/monitor',
    title: '系统监控',
    children: [
      { key: '/monitor/job', title: '定时任务', view: 'monitor/job/index' }
    ]
  }
];

const navigation = organizeNavigation(routes as any);
const serialized = JSON.stringify(navigation);
assert.ok(!serialized.includes('upgrade'), 'removed upgrade menu must not be organized into navigation');
assert.ok(!serialized.includes('项目升级') && !serialized.includes('旧升级'));

const systemConfig = navigation
  .flatMap((section) => section.children ?? [])
  .find((group) => group.title === '系统配置');
assert.ok(systemConfig, '系统配置 group must remain visible');
assert.deepEqual(
  (systemConfig.children ?? []).map((item) => item.view),
  ['system/menu/index', 'system/config/index', 'monitor/job/index']
);

console.log('project upgrade hidden navigation tests passed');
