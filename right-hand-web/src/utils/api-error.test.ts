import {afterEach, describe, expect, it} from 'vitest'
import {i18n} from '@/locales'
import {ApiBusinessError, apiErrorMessage} from './api-error'
import {canvasErrorMessage} from './canvas/canvas-error-message'

afterEach(async () => {
    await i18n.setLocale('zh-CN')
})

describe('用户可见的请求错误', () => {
    it('将旧版接口的时间戳错误显示为中文，并保留原始数据和错误码', () => {
        const payload = {code: 400, msg: 'timestamp instructions must use integer seconds'}
        const error = new ApiBusinessError(payload)

        expect(error.message).toBe('提示词时间戳须为整数秒')
        expect(error.msg).toBe(error.message)
        expect(error.code).toBe(400)
        expect(error.payload).toBe(payload)
    })

    it('未知英文错误使用中文兜底，并保留中文业务提示', () => {
        expect(apiErrorMessage(new Error('Network Error'), '画布加载失败')).toBe('画布加载失败')
        expect(apiErrorMessage('unknown transport error', 'unavailable')).toBe('unavailable')
        expect(apiErrorMessage({msg: 'Error', response: {data: {msg: 'SRT 字幕格式有误'}}})).toBe('SRT 字幕格式有误')
    })
    it('画布保留中文校验原因和字段，过滤英文原始原因', () => {
        const rejected = {msg: '参数校验失败', data: {reason: 'Unhandled upstream error', field: 'duration'}}
        expect(canvasErrorMessage(rejected)).toBe('参数校验失败；字段：duration')
        rejected.data.reason = '视频时长超出范围'
        expect(canvasErrorMessage(rejected)).toBe('参数校验失败；视频时长超出范围；字段：duration')
    })

    it('uses localized fallbacks and English API details in English mode', async () => {
        await i18n.setLocale('en-US')

        expect(apiErrorMessage(new Error('Network Error'))).toBe('Request failed')
        expect(apiErrorMessage({msg: 'Invalid duration'}, 'Could not update')).toBe('Invalid duration')
        expect(
            apiErrorMessage({msg: '中文错误', response: {data: {message: 'Unknown'}}})
        ).toBe('Unknown')
        expect(
            canvasErrorMessage({msg: 'Invalid duration', data: {field: 'duration', allowedValues: ['5', '10']}})
        ).toBe('Invalid duration; Field: duration; Allowed values: 5, 10')
    })
})
