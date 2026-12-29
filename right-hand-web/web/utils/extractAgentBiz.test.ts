import { describe, expect, it, vi } from 'vitest'
import {
  filterStoryboardScriptAgentsByScriptType,
  IMAGE_MULTI_GRID_AGENT_CODE,
  IMAGE_MULTI_VIEW_AGENT_CODE,
  STORYBOARD_SCRIPT_AGENTS_MONOLOGUE,
  STORYBOARD_SCRIPT_AGENTS_PLOT,
  STORYBOARD_VIDEO_PROMPT_AGENT_CODE,
  STORYBOARD_VIDEO_PROMPT_GRID_AGENT_CODE,
  STORYBOARD_VIDEO_PROMPT_IMAGE_AGENT_CODE,
  resolveStoryboardVideoPromptSubmitAgentCode,
  storyboardScriptAgentCodesForScriptType
} from './extractAgentBiz'

const COMMENTARY_CODE = ['aid', 'storyboard', 'script', 'commentary'].join('_')
const COMMENTARY_SIMPLE_CODE = COMMENTARY_CODE + '_simple'

vi.mock('~/utils/businessApi', () => ({ rightHandAgentList: vi.fn() }))

describe('RightHand runtime agent code mappings', () => {
  it('uses the seven backend-verified RightHand agent codes', () => {
    expect(STORYBOARD_SCRIPT_AGENTS_PLOT).toEqual([
      'right_hand_storyboard_script_extractor',
      'right_hand_storyboard_script_extractor_simple'
    ])
    expect(IMAGE_MULTI_VIEW_AGENT_CODE).toBe('right_hand_multi_camera')
    expect(IMAGE_MULTI_GRID_AGENT_CODE).toBe('right_hand_multi_camera_grid')
    expect(STORYBOARD_VIDEO_PROMPT_AGENT_CODE).toBe('right_hand_visual_director')
    expect(STORYBOARD_VIDEO_PROMPT_IMAGE_AGENT_CODE).toBe('right_hand_visual_director_image')
    expect(STORYBOARD_VIDEO_PROMPT_GRID_AGENT_CODE).toBe('right_hand_visual_director_grid')
  })

  it('keeps the two unverified commentary codes unchanged and visible for follow-up', () => {
    expect(STORYBOARD_SCRIPT_AGENTS_MONOLOGUE).toEqual([
      COMMENTARY_CODE,
      COMMENTARY_SIMPLE_CODE
    ])
    expect(storyboardScriptAgentCodesForScriptType('monologue')).toEqual(STORYBOARD_SCRIPT_AGENTS_MONOLOGUE)
  })

  it('selects plot agents by the new codes and falls back only when no candidate matches', () => {
    const legacyPlotCode = ['aid', 'storyboard', 'script', 'extractor'].join('_')
    const options = [
      { id: 'right_hand_storyboard_script_extractor', name: 'new plot extractor' },
      { id: 'right_hand_storyboard_script_extractor_simple', name: 'new plot simple' },
      { id: legacyPlotCode, name: 'legacy plot extractor' },
      { id: 'other', name: 'other' }
    ]
    expect(filterStoryboardScriptAgentsByScriptType(options, 'plot').map((item) => item.id)).toEqual([
      'right_hand_storyboard_script_extractor',
      'right_hand_storyboard_script_extractor_simple'
    ])

    const commentaryOptions = [
      { id: COMMENTARY_CODE, name: 'legacy commentary' },
      { id: COMMENTARY_SIMPLE_CODE, name: 'legacy commentary simple' }
    ]
    expect(filterStoryboardScriptAgentsByScriptType(commentaryOptions, 'monologue').map((item) => item.id)).toEqual([
      COMMENTARY_CODE,
      COMMENTARY_SIMPLE_CODE
    ])
    expect(filterStoryboardScriptAgentsByScriptType([{ id: 'other', name: 'other' }], 'plot')).toEqual([
      { id: 'other', name: 'other' }
    ])
  })

  it('uses the new visual director defaults for each submit endpoint', () => {
    expect(resolveStoryboardVideoPromptSubmitAgentCode('video_prompt_image', STORYBOARD_VIDEO_PROMPT_IMAGE_AGENT_CODE))
      .toBe('right_hand_visual_director_image')
    expect(resolveStoryboardVideoPromptSubmitAgentCode('video_prompt_grid', STORYBOARD_VIDEO_PROMPT_GRID_AGENT_CODE))
      .toBe('right_hand_visual_director_grid')
    expect(resolveStoryboardVideoPromptSubmitAgentCode('video_prompt', STORYBOARD_VIDEO_PROMPT_AGENT_CODE))
      .toBe('right_hand_visual_director')
  })
})
