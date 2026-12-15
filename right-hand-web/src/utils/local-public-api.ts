import type { AuthPublicConfigData } from '@/types/business-api'

export const LOCAL_AUTH_PUBLIC_CONFIG: AuthPublicConfigData = {
  captcha: { enabled: false },
  smsPolicy: { channel: 'sms', codeLength: 6, codeExpireMinutes: 5, sendIntervalSeconds: 120, dailyLimit: 10 },
  emailPolicy: { channel: 'email', codeLength: 6, codeExpireMinutes: 5, sendIntervalSeconds: 120, dailyLimit: 10 },
  scriptLimits: { seriesMaxChars: 2_000_000, episodeMaxChars: 500_000, movieMaxChars: 2_000_000 },
}
