import { describe, expect, it } from 'vitest'
import { canvasGenerationTaskMessage } from './canvasGeneration'

describe('canvas task error message', () => {
  it('turns a generic failed-generation message into an actionable quota message using errorCode', () => {
    const message = canvasGenerationTaskMessage({
      errorCode: 'MERCHANT_QUOTA_EXHAUSTED',
      userMessage: '本次生成未完成，稍后重试',
      errorMessage: 'HTTP 402: 403004: The account associated with the API Key is in arrears',
    })
    expect(message).toBe('上游模型账户额度不足或已欠费，请联系管理员处理后重试')
    expect(message).not.toContain('稍后重试')
  })

  it('shows the server message when it is already specific', () => {
    expect(canvasGenerationTaskMessage({ errorCode: 'UPSTREAM_BAD_REQUEST', userMessage: '参考图尺寸不符合模型要求' }))
      .toBe('参考图尺寸不符合模型要求')
  })

  it('maps a known errorCode when no message was delivered', () => {
    expect(canvasGenerationTaskMessage({ errorCode: 'UPSTREAM_RATE_LIMITED' })).toContain('请稍后重试')
    expect(canvasGenerationTaskMessage({ errorCode: 'MERCHANT_QUOTA_EXHAUSTED' })).toContain('管理员')
  })

  it('keeps the caller fallback and supports unknown codes', () => {
    expect(canvasGenerationTaskMessage({ errorCode: 'SOMETHING_NEW' }, '已取消本次生成')).toBe('已取消本次生成')
    expect(canvasGenerationTaskMessage({}, '生成任务已取消')).toBe('生成任务已取消')
    expect(canvasGenerationTaskMessage({ errorMessage: '某个未映射的具体错误' })).toBe('某个未映射的具体错误')
  })
})
