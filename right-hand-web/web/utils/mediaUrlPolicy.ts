export type MediaUrlDecision =
  | { allowed: true; kind: 'local' | 'public-http' | 'loopback-dev' }
  | { allowed: false; reason: string }

export interface MediaUrlPageLocation {
  protocol: string
  hostname: string
  port?: string
}

export interface InspectMediaUrlOptions {
  /** 当前页面位置；缺省读取 window.location，null 表示无页面上下文（SSR/Node）。 */
  location?: MediaUrlPageLocation | null
  /** 强制严格模式，忽略本地开发回环例外。 */
  strict?: boolean
}

const LOOPBACK_HOSTNAMES = new Set(['127.0.0.1', 'localhost', '::1'])

function normalizeHostname(hostname: string): string {
  return String(hostname || '').trim().replace(/^\[|\]$/g, '').replace(/\.$/, '').toLowerCase()
}

function blockedIpv4(hostname: string): boolean {
  const parts = hostname.split('.').map(Number)
  if (parts.length !== 4 || parts.some((part) => !Number.isInteger(part) || part < 0 || part > 255)) return false
  const [a, b] = parts
  return a === 0 || a === 10 || a === 127 || a >= 224 ||
    (a === 100 && b >= 64 && b <= 127) ||
    (a === 169 && b === 254) ||
    (a === 172 && b >= 16 && b <= 31) ||
    (a === 192 && b === 168) ||
    (a === 198 && (b === 18 || b === 19))
}

function blockedIpv6(hostname: string): boolean {
  const host = normalizeHostname(hostname)
  if (!host.includes(':')) return false
  if (host === '::' || host === '::1') return true
  if (host.startsWith('fc') || host.startsWith('fd') || /^fe[89ab]/.test(host)) return true
  const mappedDotted = host.match(/(?:^|:)ffff:(\d+\.\d+\.\d+\.\d+)$/)?.[1]
  if (mappedDotted) return blockedIpv4(mappedDotted)
  // WHATWG URL 会把 ::ffff:127.0.0.1 规范化为 ::ffff:7f00:1，需要还原成 IPv4 再判断。
  const mappedHex = host.match(/(?:^|:)ffff:([0-9a-f]{1,4}):([0-9a-f]{1,4})$/)
  if (!mappedHex) return false
  const high = parseInt(mappedHex[1], 16), low = parseInt(mappedHex[2], 16)
  return blockedIpv4(`${high >> 8}.${high & 0xff}.${low >> 8}.${low & 0xff}`)
}

function blockedHostname(hostname: string): boolean {
  const host = normalizeHostname(hostname)
  return host === 'localhost' || host.endsWith('.localhost') || host.endsWith('.local') ||
    host.endsWith('.internal') || blockedIpv4(host) || blockedIpv6(host)
}

function isLoopbackHostname(hostname: string): boolean {
  return LOOPBACK_HOSTNAMES.has(normalizeHostname(hostname))
}

/**
 * 本地开发回环预览例外默认只在非生产运行（NODE_ENV !== production）可用；
 * NEXT_PUBLIC_MEDIA_URL_STRICT=1/true 可在测试/预发环境额外强制严格模式。
 * Next 会在构建时内联上述环境变量，因此生产构建始终关闭例外。
 */
function isLocalLoopbackPreviewEnvEnabled(): boolean {
  if (process.env.NODE_ENV === 'production') return false
  const strictFlag = String(process.env.NEXT_PUBLIC_MEDIA_URL_STRICT || '').trim().toLowerCase()
  return strictFlag !== '1' && strictFlag !== 'true'
}

function readWindowLocation(): MediaUrlPageLocation | null {
  if (typeof window === 'undefined' || !window.location) return null
  return {
    protocol: window.location.protocol,
    hostname: window.location.hostname,
    port: window.location.port
  }
}

/**
 * 仅当页面自身运行在本地回环 HTTP(S) 源、且媒体指向回环主机时放行：
 * - 页面协议必须为 http/https，媒体协议必须与页面一致；
 * - 目标主机仅限 127.0.0.1 / localhost / [::1]，其它回环地址（如 127.0.0.2）不放行；
 * - 目标必须带明确端口，或与页面同主机同端口；
 * - 私网 LAN/链路本地/元数据地址、带凭据地址、生产构建与非回环页面仍全部拒绝。
 */
function allowsLoopbackDevMedia(url: URL, options: InspectMediaUrlOptions): boolean {
  if (options.strict === true || !isLocalLoopbackPreviewEnvEnabled()) return false
  if (!isLoopbackHostname(url.hostname)) return false
  const page = options.location === undefined ? readWindowLocation() : options.location
  if (!page) return false
  const pageProtocol = String(page.protocol || '').trim().toLowerCase()
  if (pageProtocol !== 'http:' && pageProtocol !== 'https:') return false
  if (url.protocol !== pageProtocol) return false
  if (!isLoopbackHostname(page.hostname)) return false
  const pagePort = String(page.port || '').trim()
  const sameLoopbackEndpoint = normalizeHostname(page.hostname) === normalizeHostname(url.hostname) &&
    pagePort === url.port
  return sameLoopbackEndpoint || url.port !== ''
}

/**
 * Web 端的最小媒体边界：过滤不受支持的协议以及明显的本机和私网地址。
 * 本地开发（非生产构建 + 回环页面源）仅允许同协议回环主机的媒体预览；
 * 生产/非回环页面保持原有严格拦截。DNS/IP 二次解析与重定向逃逸仍必须由服务端 Media Resolver 负责。
 */
export function inspectMediaUrl(value: unknown, options: InspectMediaUrlOptions = {}): MediaUrlDecision {
  const raw = String(value || '').trim()
  if (!raw) return { allowed: false, reason: '媒体地址为空' }
  if (raw.startsWith('/') || raw.startsWith('./') || raw.startsWith('../') || raw.startsWith('blob:')) {
    return { allowed: true, kind: 'local' }
  }
  if (/^data:(?:image|video|audio)\//i.test(raw)) return { allowed: true, kind: 'local' }
  let url: URL
  try {
    url = new URL(raw)
  } catch {
    return { allowed: false, reason: '媒体地址格式无效' }
  }
  if (url.protocol !== 'http:' && url.protocol !== 'https:') {
    return { allowed: false, reason: '仅允许 HTTP(S) 媒体地址' }
  }
  if (url.username || url.password) return { allowed: false, reason: '媒体地址不能包含登录凭据' }
  if (blockedHostname(url.hostname)) {
    if (allowsLoopbackDevMedia(url, options)) return { allowed: true, kind: 'loopback-dev' }
    return { allowed: false, reason: '不允许访问本机或私网媒体地址' }
  }
  return { allowed: true, kind: 'public-http' }
}

export function studioRemoteMediaUrlProblem(value: unknown): string | null {
  const decision = inspectMediaUrl(value)
  return decision.allowed ? null : decision.reason
}

export function requireSafeStudioMediaUrl(value: unknown): string {
  const url = String(value || '').trim()
  const problem = studioRemoteMediaUrlProblem(url)
  if (problem) throw new Error(problem)
  return url
}
