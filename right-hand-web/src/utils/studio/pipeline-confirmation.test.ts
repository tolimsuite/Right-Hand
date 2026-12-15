import {describe, expect, it} from 'vitest'
import {isStudioPipelineConfirmationReply} from './pipeline-confirmation'

describe('localized pipeline confirmation replies', () => {
    it('accepts Chinese and English confirmation replies', () => {
        expect(isStudioPipelineConfirmationReply('继续执行')).toBe(true)
        expect(isStudioPipelineConfirmationReply('Continue')).toBe(true)
        expect(isStudioPipelineConfirmationReply('proceed')).toBe(true)
        expect(isStudioPipelineConfirmationReply('取消')).toBe(false)
        expect(isStudioPipelineConfirmationReply('cancel')).toBe(false)
    })
})
