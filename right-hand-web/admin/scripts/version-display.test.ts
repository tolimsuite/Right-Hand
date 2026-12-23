import assert from 'node:assert/strict';

import {
  resolveVersionDisplayState,
  versionChannelLabel,
  versionLatestText,
  versionStatusDescription,
  versionStatusLabel
} from '../src/layouts/components/versionDisplay.ts';

const base = { currentVersion: '0.1.0-beta.1' };

// 无更新源：不能提示可更新，也不能冒充已是最新。
const noSource = { ...base, hasUpdate: false };
assert.equal(resolveVersionDisplayState(noSource), 'unavailable');
assert.equal(versionStatusLabel(resolveVersionDisplayState(noSource)), '暂无可用版本信息');
assert.match(versionStatusDescription(resolveVersionDisplayState(noSource), noSource), /未配置 RightHand 更新源/);
assert.doesNotMatch(versionStatusDescription(resolveVersionDisplayState(noSource), noSource), /已是最新|可更新/);
assert.equal(versionLatestText(noSource), '未配置');

// 旧 AID Studio URL 被后端忽略后：保留迁移提示，仍为暂无可用版本信息。
const legacy = {
  ...base,
  hasUpdate: false,
  checkError: '已忽略旧 AID Studio 更新源，请配置 RightHand 更新源'
};
assert.equal(resolveVersionDisplayState(legacy), 'unavailable');
assert.match(versionStatusDescription('unavailable', legacy), /旧 AID Studio 更新源/);
assert.match(versionStatusDescription('unavailable', legacy), /暂无可用版本信息/);

// 配置了 RightHand 源但清单无效/网络失败：显示检查异常，不冒充已是最新。
const invalidSource = {
  ...base,
  hasUpdate: false,
  manifestUrl: 'https://releases.right-hand.example/latest.json',
  checkError: '更新清单不属于 RightHand，已忽略'
};
assert.equal(resolveVersionDisplayState(invalidSource), 'error');
assert.equal(versionStatusLabel(resolveVersionDisplayState(invalidSource)), '检查异常');
assert.match(versionStatusDescription('error', invalidSource), /更新清单不属于 RightHand/);
assert.match(versionStatusDescription('error', invalidSource), /暂无可用版本信息/);

// 防御性：hasUpdate 为 true 但缺少 latestVersion 时也不展示可更新。
const inconsistent = { ...base, hasUpdate: true };
assert.equal(resolveVersionDisplayState(inconsistent), 'unavailable');

// 真实 RightHand 更高版本才展示可更新。
const update = { ...base, latestVersion: '0.2.0', latestChannel: 'stable', hasUpdate: true };
assert.equal(resolveVersionDisplayState(update), 'update');
assert.equal(versionStatusLabel(resolveVersionDisplayState(update)), '发现新版本');
assert.match(versionStatusDescription('update', update), /新版本 v0\.2\.0 已发布/);
assert.equal(versionLatestText(update), 'v0.2.0');
assert.equal(versionChannelLabel(update), 'Beta 测试版');

// 可信 RightHand 清单且无更新：此时才显示已是最新版。
const current = { ...base, latestVersion: '0.1.0-beta.1', latestChannel: 'stable', hasUpdate: false };
assert.equal(resolveVersionDisplayState(current), 'current');
assert.equal(versionStatusLabel(resolveVersionDisplayState(current)), '已是最新版');
assert.equal(versionChannelLabel(current), 'Beta 测试版');

console.log('version display tests passed');
