export interface User {
    id: string
    username: string
    email: string
    avatar?: string
    role: 'admin' | 'user'
    nickName?: string
    phonenumber?: string
    balance?: number | null
    frozenBalance?: number | null
    memberLevel?: string | null
    memberLevelName?: string | null
    memberExpireTime?: string | null
    totalRecharge?: number | null
    totalConsumption?: number | null
    isReal?: boolean | null
    realName?: string | null
    idCard?: string | null
}

export interface AppState {
    theme: 'light' | 'dark'
    sidebarCollapsed: boolean
}

export type CreationStep =
    | 'global-setting'
    | 'story-script'
    | 'scene-character'
    | 'storyboard-script'
    | 'storyboard-video'
    | 'dubbing'
    | 'preview'

export interface Work {
    id: string
    title: string
    description: string
    coverImage: string
    author: User
    createdAt: string
    updatedAt: string
    status: 'draft' | 'in-progress' | 'completed'
    views: number
    likes: number
    tags: string[]
    currentStep: CreationStep
}

export type AssetType = 'character' | 'scene' | 'prop' | 'bgm' | 'voice'

export interface Asset {
    id: string
    name: string
    type: AssetType
    thumbnail: string
    createdAt: string
    isPublic: boolean
    author: User
}

export interface GlobalSettingData {
    title: string
    genre: string
    style: string
    description: string
    aspectRatio: '16:9' | '9:16' | '4:3' | '3:4' | '1:1' | '21:9'
    scriptType: 'plot' | 'monologue'
    modelStrategy: 'economy' | 'performance'
    creationMode: 'i2v' | 'multi' | 'pro' | 'auto_grid'
    selectedStyle: {
        id: string
        name: string
        thumbnail: string
        assetId?: number
        sourceFlag?: 'official' | 'custom'
        assetName?: string
        promptText?: string | null
    } | null
    styleSelectionTouched?: boolean
    styleLocked?: boolean
    myStyles: Array<{
        id: string
        name: string
        thumbnail: string
    }>
}

export interface StoryScriptData {
    content: string
}

export interface SceneCharacterData {
    characters: string[]
    scenes: string[]
    props: string[]
}

export interface StoryboardScriptData {
    panels: StoryboardPanel[]
}

export interface StoryboardPanel {
    id: string
    title: string
    description?: string
    duration?: number
    images?: any[]
    finalImageUrl?: string | null
    finalVideoUrl?: string | null
    finalVideoId?: number | null
    finalComposeVideoUrl?: string | null
    referenceImages?: import('@/types/business-api').StoryboardReferenceImageSnapshot[]
    scriptContent?: string
    dialogueText?: string | null
    subtitleText?: string | null
    voiceType?: string | null
    speakerRoles?: string[] | null
    speakerVoices?: import('@/types/business-api').UserStoryboardSpeakerVoice[] | null
    audioStatus?: string | null
}

export interface StoryboardVideoPanel {
    id: string
    title: string
    videoMode?: string
    detailDescription?: string
    finalVideoUrl?: string | null
    videos?: Array<{ id: string; url?: string; title?: string; [key: string]: any }>
    generating?: boolean
    generateError?: string
}

export interface StoryboardVideoData {
    panels: StoryboardVideoPanel[]
}

export interface DubbingPanel {
    id: string
    title: string
    dialogue?: string
    subtitleText?: string | null
    dubbingType?: string
    speakerRole?: string
    status?: 'pending' | 'done'
    dubbingVoiceName?: string
    dubbingVoiceAvatarUrl?: string
    dubbingEmotion?: string
    dubbingLipSync?: boolean
    storyboardDubbingConfirmed?: boolean
    dubbingUploadedAudioUrl?: string
    dubbingLipSyncVideoUrl?: string
    dubbingLipSyncKey?: string
    dubbingGenHistory?: Array<{
        id: string
        url: string
        title: string
        dialogue: string
        voiceName: string
        emotion: string
    }>
}

export interface DubbingData {
    voiceActors: string[]
    bgm: string
    panels: DubbingPanel[]
}

export interface WorkData {
    globalSetting: GlobalSettingData
    storyScript: StoryScriptData
    sceneCharacter: SceneCharacterData
    storyboardScript: StoryboardScriptData
    storyboardVideo: StoryboardVideoData
    dubbing: DubbingData
}

export interface CounterState {
    count: number
}
