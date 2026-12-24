export interface TokenHubRouteLike {
  routeKey?: string;
  modelName?: string;
  displayName?: string | null;
  harnessProduct?: string | null;
  capabilityDefinitions?: unknown;
}

export interface TokenHubModelPayload {
  providerId: number;
  modelCode: string;
  realModelCode: string;
  modelName: string;
  modelType: string;
  generateMode?: string;
  heartRouteKey: string;
  invocationMode: 'HEART';
  priority: number;
  status: string;
  billingMode: 'FIXED';
  billingMultiplier: number;
  isFree: boolean;
  remark: string;
}

const TYPE_BY_PRODUCT: Record<string, string> = {
  'tokenhub.text': 'text',
  'tokenhub.image': 'image',
  'tokenhub.video': 'video',
  'tokenhub.audio': 'audio'
};

export const TOKENHUB_TYPE_LABELS: Record<string, string> = {
  text: '文本',
  image: '生图',
  video: '生视频',
  audio: '音频'
};

export function tokenHubModelType(route: TokenHubRouteLike): string | undefined {
  return TYPE_BY_PRODUCT[String(route.harnessProduct || '').trim()];
}

export function tokenHubRouteLabel(route: TokenHubRouteLike): string {
  return String(route.displayName || '').trim() || String(route.modelName || '').trim() || String(route.routeKey || '').trim();
}

export function tokenHubModelCode(routeKey: string): string {
  const slug = String(routeKey || '').trim().toLowerCase()
    .replace(/[^a-z0-9._-]+/g, '-')
    .replace(/^-+|-+$/g, '');
  return `tokenhub-${slug || 'route'}`.slice(0, 100);
}

const GENERATE_MODE_BY_PRODUCT: Record<string, string> = {
  'tokenhub.text': 'text',
  'tokenhub.image': 'text_to_image',
  'tokenhub.video': 'text_to_video',
  'tokenhub.audio': 'audio'
};

export function tokenHubGenerateMode(route: TokenHubRouteLike): string | undefined {
  const product = String(route.harnessProduct || '').trim();
  if (GENERATE_MODE_BY_PRODUCT[product]) return GENERATE_MODE_BY_PRODUCT[product];
  if (!Array.isArray(route.capabilityDefinitions)) return undefined;
  const definitions = route.capabilityDefinitions as Array<{
    generateMode?: string; defaultCapability?: boolean; enabled?: boolean;
  }>;
  const definition = definitions.find(item => item.enabled !== false && item.defaultCapability)
    || definitions.find(item => item.enabled !== false)
    || definitions[0];
  return definition?.generateMode?.trim() || undefined;
}

/** Heart 路由由 RightHand 的 HEART 调用模式转发，不需要填写模型厂商连接信息。 */
export function buildTokenHubModelPayload(route: TokenHubRouteLike, providerId: number): TokenHubModelPayload | null {
  const modelType = tokenHubModelType(route);
  const routeKey = String(route.routeKey || '').trim();
  if (!modelType || !routeKey || !Number.isSafeInteger(providerId) || providerId <= 0) return null;
  const generateMode = tokenHubGenerateMode(route);
  return {
    providerId,
    modelCode: tokenHubModelCode(routeKey),
    realModelCode: String(route.modelName || '').trim() || routeKey,
    modelName: tokenHubRouteLabel(route).slice(0, 100),
    modelType,
    ...(generateMode ? { generateMode } : {}),
    heartRouteKey: routeKey,
    invocationMode: 'HEART',
    priority: 10,
    status: '0',
    billingMode: 'FIXED',
    billingMultiplier: 1,
    isFree: true,
    // remark is surfaced as the user-facing model introduction; import provenance lives in heartRouteKey.
    remark: ''
  };
}
