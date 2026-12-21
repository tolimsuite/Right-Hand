import { request } from '@/utils/request';
import type { ApiResponse } from '@/types/common';
import type { ConfigTestResult } from '@/api/system/configTest';

/** Read-only provider reachability check: gateway probe only, never generates content or charges credits. */
export function testProviderConnectivity(providerId: number): Promise<ApiResponse<ConfigTestResult>> {
  return request({
    url: `/aid/aidprovider/${providerId}/connectivity-test`,
    method: 'post',
    errorFeedback: 'caller',
  });
}