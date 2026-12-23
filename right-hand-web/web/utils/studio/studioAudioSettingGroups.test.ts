import { describe, expect, it } from 'vitest'
import type { UserModelListItem } from '@/types/business-api'
import { audioConstraints, audioInitialParameters } from '@/utils/audioModelContract'
import { canvasAudioCapabilities, canvasAudioClientContract } from './canvasAudioSchema'
import { projectAudioSettingGroups } from './studioAudioSettingGroups'

describe('audio setting group controls', () => {
  it('uses one slider control for every bounded speech rate/loudness/pitch/emotion field', () => {
    const model: UserModelListItem = {
      id: 1, modelCode: 'tts-audit', modelName: 'TTS audit', modelType: 'audio', capabilityCode: 'text_to_speech',
      availableCapabilities: [{ code: 'text_to_speech', generateMode: 'text_to_speech', label: 'TTS', parameterSchema: [
        { name: 'ttsText', type: 'string', required: true },
        { name: 'speechRate', type: 'integer', defaultValue: 0, minimum: -50, maximum: 100 },
        { name: 'loudnessRate', type: 'integer', defaultValue: 0, minimum: -50, maximum: 100 },
        { name: 'pitch', type: 'integer', defaultValue: 0, minimum: -12, maximum: 12 },
        { name: 'emotionScale', type: 'integer', minimum: 1, maximum: 5 },
        { name: 'audioFormat', type: 'string', choices: ['mp3', 'wav'] },
      ] }],
    }
    const capability = canvasAudioCapabilities(model)[0]
    const contract = canvasAudioClientContract(model, capability)!
    const values = audioInitialParameters(contract)
    const groups = projectAudioSettingGroups(contract, values, audioConstraints(contract, values))
    const kind = (name: string) => groups.find(group => group.path === name)?.kind
    expect(kind('speechRate')).toBe('slider')
    expect(kind('loudnessRate')).toBe('slider')
    expect(kind('pitch')).toBe('slider')
    expect(kind('emotionScale')).toBe('slider')
    expect(kind('audioFormat')).toBe('segments')
  })
})
