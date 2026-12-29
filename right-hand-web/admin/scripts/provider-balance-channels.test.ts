import assert from 'node:assert/strict';
import { readFileSync } from 'node:fs';

// Node --experimental-strip-types cannot resolve the admin '@/' path alias, so keep a minimal
// copy of the pure helper here and assert the real source keeps the same implementation.
type ChannelKey = 'EMAIL' | 'SMS' | 'WECHAT';
type ChannelCapability = { enabled: boolean; templateReady?: boolean; disabledReason?: string };
type Channels = Partial<Record<ChannelKey, ChannelCapability>> | undefined;

function channelEnabled(channels: Channels, key: ChannelKey): boolean {
  return channels?.[key]?.enabled === true;
}

const emailOnly: Channels = {
  EMAIL: { enabled: true, templateReady: true },
  SMS: { enabled: false, templateReady: false, disabledReason: '短信未启用' }
};
assert.equal(channelEnabled(emailOnly, 'WECHAT'), false);
assert.equal(channelEnabled(emailOnly, 'EMAIL'), true);
assert.equal(channelEnabled(emailOnly, 'SMS'), false);
assert.doesNotThrow(() => channelEnabled(emailOnly, 'WECHAT'));

assert.equal(channelEnabled(undefined, 'EMAIL'), false);
assert.equal(channelEnabled(undefined, 'SMS'), false);
assert.equal(channelEnabled(undefined, 'WECHAT'), false);

assert.equal(channelEnabled({ WECHAT: { enabled: true, templateReady: true } }, 'WECHAT'), true);
assert.equal(channelEnabled({ WECHAT: { enabled: false } }, 'WECHAT'), false);

const source = readFileSync(new URL('../src/api/right-hand/providerBalance.ts', import.meta.url), 'utf8');
assert.equal(
  source.includes("channels?: Partial<Record<'EMAIL' | 'SMS' | 'WECHAT', ChannelCapability>>"),
  true,
  'BalanceOverview.channels must be optional/partial'
);
assert.equal(
  source.includes("export function channelEnabled(channels: BalanceOverview['channels'], key: 'EMAIL' | 'SMS' | 'WECHAT'): boolean {"),
  true,
  'channelEnabled export signature changed'
);
assert.equal(
  source.includes('return channels?.[key]?.enabled === true'),
  true,
  'channelEnabled implementation changed'
);

console.log('provider balance channel tests passed');
