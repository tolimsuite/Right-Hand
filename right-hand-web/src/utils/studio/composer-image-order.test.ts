import {describe, expect, it} from 'vitest'
import {findStudioImageOrdinals} from './composer-image-order'

describe('composer image order localization', () => {
    it('recognizes Chinese and English image labels and ordinals', () => {
        expect(findStudioImageOrdinals('图片二和 Image 3').map((item) => item.index)).toEqual([2, 3])
    })
})
