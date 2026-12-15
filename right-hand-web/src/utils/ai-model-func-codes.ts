export const AI_MODEL_FUNC_CODE = {
    STORYBOARD_SCRIPT: 'main_storyboard_script',
    STORYBOARD_STYLIST: 'main_storyboard_stylist',
    STORYBOARD_VIDEO_PROMPT: 'main_storyboard_video_prompt',
    STORYBOARD_VIDEO_PROMPT_IMAGE: 'main_storyboard_video_prompt_image',
    STORYBOARD_VIDEO_PROMPT_GRID: 'main_storyboard_video_prompt_grid',
    STORYBOARD_IMAGE: 'main_storyboard_image',
    STORYBOARD_VIDEO: 'main_storyboard_video',
    STORYBOARD_VIDEO_MULTI_PRO: 'main_storyboard_video_multi_pro',
    STORYBOARD_VIDEO_IMAGE: 'main_storyboard_video_image',
    STORYBOARD_VIDEO_EDGE: 'main_storyboard_video_edge',
    STORYBOARD_VIDEO_GRID: 'main_storyboard_video_grid',
    SCENE_IMAGE: 'main_scene_image',
    CHARACTER_IMAGE: 'main_character_image',
    PROP_IMAGE: 'main_prop_image',
    IMAGE_EDIT: 'image_edit',
    IMAGE_UPSCALE: 'image_upscale',
    IMAGE_MULTI_VIEW: 'image_multi_view',
    IMAGE_MULTI_GRID: 'image_multi_grid',
    IMAGE_FORM_EDIT_CHAT: 'image_form_edit_chat',
    CHARACTER_CARD_IMAGE: 'main_character_card_image'
} as const

export const IMAGE_MULTI_GRID_FUNC_CODE_FALLBACKS = [
    AI_MODEL_FUNC_CODE.IMAGE_MULTI_GRID,
    AI_MODEL_FUNC_CODE.IMAGE_MULTI_VIEW
] as const

export const STORYBOARD_IMAGE_FUNC_CODE_FALLBACKS = [
    AI_MODEL_FUNC_CODE.STORYBOARD_IMAGE,
    'storyboard_image',
    'storyboard_image_generate'
] as const
