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

export interface ProviderModelVerificationItem {
  modelId: number;
  modelCode?: string;
  modelName?: string;
  modelType?: string;
  state: 'VERIFIED' | 'FAILED' | 'CONFIRMATION_REQUIRED' | string;
  message?: string;
  details?: string;
  mediaStatus?: string;
  elapsedMs?: number;
}

export interface ProviderModelVerification {
  providerId: number;
  providerName?: string;
  providerCode?: string;
  total: number;
  verified: number;
  failed: number;
  confirmationRequired: number;
  elapsedMs?: number;
  models: ProviderModelVerificationItem[];
}

/** Verifies enabled models: text runs a minimal real request; HEART media stays pending for explicit per-model testing. */
export function verifyProviderModels(providerId: number): Promise<ApiResponse<ProviderModelVerification>> {
  return request({
    url: `/aid/aidprovider/${providerId}/verify-models`,
    method: 'post',
    timeout: 300000,
    errorFeedback: 'caller',
  });
}
