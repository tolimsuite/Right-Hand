import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest'

const SERVER_REQUEST_ID = '11111111-1111-4111-8111-111111111111'
const STREAM_SERVER_REQUEST_ID = '22222222-2222-4222-8222-222222222222'
const LEGACY_SERVER_REQUEST_ID = '33333333-3333-4333-8333-333333333333'
const LEGACY_REQUEST_ID_HEADER = ['X', 'AID', 'Request-ID'].join('-')

function memoryStorage(seed: Record<string, string> = {}) {
  const values = new Map(Object.entries(seed))
  return {
    values,
    get length() { return values.size },
    key: (index: number) => [...values.keys()][index] ?? null,
    getItem: (key: string) => values.get(key) ?? null,
    setItem: (key: string, value: string) => { values.set(key, value) },
    removeItem: (key: string) => { values.delete(key) }
  }
}

function installBrowser(token = 'user-token') {
  vi.stubGlobal('localStorage', memoryStorage({ token }))
  vi.stubGlobal('window', {
    location: {
      href: 'https://studio.right-hand.test/canvas',
      origin: 'https://studio.right-hand.test',
      protocol: 'https:',
      host: 'studio.right-hand.test',
      pathname: '/canvas',
      search: '',
      hash: ''
    },
    dispatchEvent: vi.fn(),
    addEventListener: vi.fn(),
    removeEventListener: vi.fn()
  })
}

function installTransport() {
  const calls: Array<{ url: string; body: any }> = []
  return {
    calls,
    post: async (url: string, body: any) => {
      calls.push({ url, body })
      return url.endsWith('/status') ? { code: 200, data: { enabled: true } } : { code: 200 }
    }
  }
}

beforeEach(() => vi.resetModules())
afterEach(() => vi.unstubAllGlobals())

describe('request id diagnostics headers', () => {
  it('sends X-RightHand-Request-ID and reads the server id from the same response header', async () => {
    installBrowser()
    const diagnostics = await import('./errorDiagnostics')
    const transport = installTransport()
    diagnostics.configureErrorDiagnostics(transport.post)
    const fetchMock = vi.fn(async (_url: string, init?: RequestInit) => {
      const headers = new Headers(init?.headers)
      expect(headers.get(diagnostics.RIGHT_HAND_REQUEST_ID_HEADER)).toMatch(/^[0-9a-f-]{36}$/i)
      expect(headers.has(LEGACY_REQUEST_ID_HEADER)).toBe(false)
      return new Response(JSON.stringify({ code: 400, msg: 'failed' }), {
        status: 200,
        headers: { 'content-type': 'application/json', 'X-RightHand-Request-ID': SERVER_REQUEST_ID }
      })
    })
    vi.stubGlobal('fetch', fetchMock)

    await diagnostics.diagnosticFetch('/api/user/demo', { method: 'POST', body: '{}' })

    await vi.waitFor(() => {
      const capture = transport.calls.find((call) => call.url.endsWith('/capture'))
      expect(capture).toBeTruthy()
      expect(capture?.body.requestId).toBe(SERVER_REQUEST_ID)
    })
  })

  it('never sends or reads the legacy request-id header', async () => {
    installBrowser('second-token')
    const diagnostics = await import('./errorDiagnostics')
    const transport = installTransport()
    diagnostics.configureErrorDiagnostics(transport.post)
    let sentRequestId = ''
    const fetchMock = vi.fn(async (_url: string, init?: RequestInit) => {
      const headers = new Headers(init?.headers)
      sentRequestId = String(headers.get(diagnostics.RIGHT_HAND_REQUEST_ID_HEADER) || '')
      expect(headers.has(LEGACY_REQUEST_ID_HEADER)).toBe(false)
      return new Response(JSON.stringify({ code: 400, msg: 'failed' }), {
        status: 200,
        headers: { 'content-type': 'application/json', [LEGACY_REQUEST_ID_HEADER]: LEGACY_SERVER_REQUEST_ID }
      })
    })
    vi.stubGlobal('fetch', fetchMock)

    await diagnostics.diagnosticFetch('/api/user/demo', { method: 'POST', body: '{}' })

    await vi.waitFor(() => {
      const capture = transport.calls.find((call) => call.url.endsWith('/capture'))
      expect(capture).toBeTruthy()
      expect(capture?.body.requestId).toBe(sentRequestId)
      expect(capture?.body.requestId).not.toBe(LEGACY_SERVER_REQUEST_ID)
    })
  })

  it('reads the server id from stream failures using the new response header', async () => {
    installBrowser('stream-token')
    const diagnostics = await import('./errorDiagnostics')
    const transport = installTransport()
    diagnostics.configureErrorDiagnostics(transport.post)
    const response = new Response('data: error\n\n', {
      status: 200,
      headers: { 'content-type': 'text/event-stream', 'X-RightHand-Request-ID': STREAM_SERVER_REQUEST_ID }
    })
    vi.stubGlobal('fetch', vi.fn(async () => response))
    const fetched = await diagnostics.diagnosticFetch('/api/user/stream', { method: 'GET' })

    diagnostics.captureStreamFailure(fetched, { type: 'error' })

    await vi.waitFor(() => {
      const capture = transport.calls.find((call) => call.url.endsWith('/capture'))
      expect(capture).toBeTruthy()
      expect(capture?.body.requestId).toBe(STREAM_SERVER_REQUEST_ID)
    })
  })

  it('adds the request id header on current RightHand user API paths and legacy paths', async () => {
    installBrowser('path-token')
    const diagnostics = await import('./errorDiagnostics')
    diagnostics.configureErrorDiagnostics(installTransport().post)
    const seen: Array<string | null> = []
    vi.stubGlobal('fetch', vi.fn(async (_url: string, init?: RequestInit) => {
      seen.push(new Headers(init?.headers).get(diagnostics.RIGHT_HAND_REQUEST_ID_HEADER))
      return new Response(JSON.stringify({ code: 200 }), { headers: { 'content-type': 'application/json' } })
    }))

    await diagnostics.diagnosticFetch('/url/apis/right-hand.tolim.cn/v1/user/demo', { method: 'POST', body: '{}' })
    await diagnostics.diagnosticFetch('/apis/right-hand.tolim.cn/v1/user/demo', { method: 'POST', body: '{}' })
    await diagnostics.diagnosticFetch('/api/user/demo', { method: 'POST', body: '{}' })
    await diagnostics.diagnosticFetch('/url/api/user/demo', { method: 'POST', body: '{}' })
    await diagnostics.diagnosticFetch('/url/apis/other.example/v1/user/demo', { method: 'POST', body: '{}' })

    expect(seen).toHaveLength(5)
    for (const requestId of seen.slice(0, 4)) expect(requestId).toMatch(/^[0-9a-f-]{36}$/i)
    expect(seen[4]).toBeNull()
  })
})
