import { AxiosHeaders } from 'axios'
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest'

const SERVER_REQUEST_ID = '44444444-4444-4444-8444-444444444444'
const LEGACY_REQUEST_ID_HEADER = ['X', 'AID', 'Request-ID'].join('-')
const captureBrowserFailure = vi.hoisted(() => vi.fn())

vi.mock('~/utils/apiCrypto', () => ({
  applyEncryptedPayloadToAxiosConfig: vi.fn(),
  ensureApiCryptoConfigReady: vi.fn(async () => undefined),
  isApiCryptoExemptPath: vi.fn(() => true),
  isApiCryptoIncludedPath: vi.fn(() => false),
  maybeDecryptApiPayload: vi.fn(async (data: unknown) => data),
  prepareEncryptedRequest: vi.fn(),
  refreshApiCryptoConfig: vi.fn(async () => false),
  shouldEncryptApiPath: vi.fn(() => false),
  takeAxiosRequestAesKey: vi.fn(() => undefined)
}))

vi.mock('~/utils/errorDiagnostics', async (importOriginal) => {
  const actual = await importOriginal<typeof import('~/utils/errorDiagnostics')>()
  return { ...actual, captureBrowserFailure }
})

function memoryStorage(seed: Record<string, string> = {}) {
  const values = new Map(Object.entries(seed))
  return {
    get length() { return values.size },
    key: (index: number) => [...values.keys()][index] ?? null,
    getItem: (key: string) => values.get(key) ?? null,
    setItem: (key: string, value: string) => { values.set(key, value) },
    removeItem: (key: string) => { values.delete(key) }
  }
}

beforeEach(() => {
  vi.resetModules()
  captureBrowserFailure.mockClear()
  vi.stubGlobal('localStorage', memoryStorage({ token: 'api-token' }))
  vi.stubGlobal('window', {
    location: {
      href: 'https://studio.right-hand.test/',
      origin: 'https://studio.right-hand.test',
      protocol: 'https:',
      host: 'studio.right-hand.test',
      pathname: '/',
      search: '',
      hash: ''
    },
    dispatchEvent: vi.fn(),
    addEventListener: vi.fn(),
    removeEventListener: vi.fn()
  })
})
afterEach(() => vi.unstubAllGlobals())

describe('axios request id headers', () => {
  it('sends the new request id header and never sends the legacy header', async () => {
    const { default: api } = await import('./api')
    let capturedConfig: any
    api.defaults.adapter = async (config) => {
      capturedConfig = config
      return {
        data: { code: 400, msg: 'failed' },
        status: 200,
        statusText: 'OK',
        headers: new AxiosHeaders({ 'X-RightHand-Request-ID': SERVER_REQUEST_ID }),
        config
      }
    }

    await expect(api.get('/user/demo')).rejects.toBeTruthy()

    expect(capturedConfig).toBeTruthy()
    const headers = capturedConfig.headers
    const sentRequestId = String(headers.get('X-RightHand-Request-ID') || '')
    expect(sentRequestId).toMatch(/^[0-9a-f-]{36}$/i)
    expect(headers.has(LEGACY_REQUEST_ID_HEADER)).toBe(false)
    expect(capturedConfig.__diagnosticRequest.requestId).toBe(sentRequestId)
    await vi.waitFor(() => expect(captureBrowserFailure).toHaveBeenCalled())
    const calls = captureBrowserFailure.mock.calls
    expect(calls[calls.length - 1]?.[3]).toBe(SERVER_REQUEST_ID)
  })
})
