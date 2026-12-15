export interface ApiEnvelope<T = unknown> {
    code: number
    msg: string
    data?: T
}

export interface ApiListEnvelope<T> {
    code: number
    msg: string
    total: number
    rows: T[]
}

export interface ApiListEnvelopeData<T> {
    code: number
    msg: string
    total: number
    data: T[]
}

export interface LoginRequest {
    loginType: 'password' | 'sms' | 'email'
    account?: string
    password?: string
    code?: string
    inviteCode?: string
}

export interface SocialBindItem {
    platformSource: string
    openid: string
    unionid?: string
}

export interface UserInfoFromApi {
    userId: number
    userName: string
    nickName?: string
    avatar?: string
    phonenumber?: string
    email?: string
    balance?: number
    frozenBalance?: number
    memberLevel?: string
    memberLevelName?: string
    memberExpireTime?: string
    totalRecharge?: number
    totalConsumption?: number
    isReal?: boolean
    realName?: string
    idCard?: string
    wechatNotifyEnabled?: boolean
}

export interface UserBalanceFromApi {
    balance: number
    frozenBalance: number
    totalRecharge: number
    totalConsumption: number
}

export interface LoginData {
    token: string
    userInfo: UserInfoFromApi
    social?: SocialBindItem[]
}

export interface SendCodeRequest {
    target?: string
    codeType: 'sms' | 'email'
    scene:
        | 'login'
        | 'bind'
        | 'unbind'
        | 'reset'
        | 'set_password'
        | 'rebind_old'
        | 'rebind_new'
        | 'cancel'
    inviteCode?: string
}

export interface AuthCaptchaPublicConfig {
    enabled: boolean
    type?: 'SLIDER' | 'ROTATE' | 'WORD_IMAGE_CLICK' | 'CONCAT' | null
    reason?: string
    urlCount?: number
    localCount?: number
    applicationOk?: boolean
    imagesReady?: boolean
}

export interface AuthCodePolicyConfig {
    channel: 'sms' | 'email'
    codeLength: number
    codeExpireMinutes: number
    sendIntervalSeconds: number
    dailyLimit: number
}

export interface AuthLoginPublicConfig {
    smsEnabled: boolean
    emailEnabled: boolean
    wechatEnabled: boolean
}

export interface AuthCryptoPublicConfig {
    enabled: boolean
    publicKey: string | null
    algorithm?: string
}

export interface AuthBasicPublicConfig {
    site_name?: string
    site_description?: string
    site_keywords?: string
    record_filing_number?: string
    version_number?: string
    privacy_policy?: string
    terms_of_service?: string
    app_permissions_description?: string
    personal_information_collection_list?: string
    third_party_sdk_and_information_sharing_list?: string
    exchange_image_url?: string
    service_email?: string
    business_email?: string
    contact_phone?: string
    company_name?: string
    company_address?: string
    tutorial_url?: string
    open_source_git_url?: string
    open_source_gitee_url?: string
    work_publish_enabled?: string
}

export interface AuthBrandPublicConfig {
    platformLogoUrl?: string | null
    faviconUrl?: string | null
}

export interface AuthRegisterBonusPublicConfig {
    enabled?: boolean
    amount?: number
    smsEnabled?: boolean
    emailEnabled?: boolean
    wechatEnabled?: boolean
}

export interface AuthInvitePromotionPublicConfig {
    enabled?: boolean
    rebateRatio?: number
    rebateMaxPerOrder?: number
}

export interface AuthPromotionPublicConfig {
    registerBonus?: AuthRegisterBonusPublicConfig
    invite?: AuthInvitePromotionPublicConfig
}

export interface AuthWechatNotifyPublicConfig {
    enabled: boolean
    rules?: string[]
}

export interface AuthVoicePreviewPublicConfig {
    maxSeconds?: number | null
    estimatedMaxChars?: number | null
}

export interface AuthUploadTypeLimit {
    name: string
    maxSizeMb: number
    extensions: string[]
}

export interface AuthUploadPublicConfig {
    typeLimits?: AuthUploadTypeLimit[]
    globalMaxSizeMb?: number
    globalAllowedExtensions?: string
}

export interface AuthPaymentPublicConfig {
    alipayEnabled?: boolean
    wxpayEnabled?: boolean
}

export interface AuthPublicConfigData {
    scriptLimits?: { seriesMaxChars: number; episodeMaxChars: number; movieMaxChars: number }
    captcha: AuthCaptchaPublicConfig
    smsPolicy: AuthCodePolicyConfig
    emailPolicy: AuthCodePolicyConfig
    login?: AuthLoginPublicConfig
    basic?: AuthBasicPublicConfig
    brand?: AuthBrandPublicConfig
    crypto?: AuthCryptoPublicConfig
    payment?: AuthPaymentPublicConfig
    upload?: AuthUploadPublicConfig
    wechatNotify?: AuthWechatNotifyPublicConfig
    voicePreview?: AuthVoicePreviewPublicConfig
    promotion?: AuthPromotionPublicConfig
    serverTime?: number
}

export interface WechatNotifyPreferenceData {
    systemEnabled: boolean
    userEnabled: boolean
    wechatBound: boolean
    rules: string[]
}

export interface CaptchaGenData {
    id: string
    type: string
    backgroundImage: string
    templateImage: string
    backgroundImageWidth: number
    backgroundImageHeight: number
    templateImageWidth: number
    templateImageHeight: number
}

export interface CaptchaGenDisabledData {
    enabled: false
}

export interface CaptchaCheckData {
    token: string
}

export interface ResetPasswordRequest {
    target: string
    resetType: 'phone' | 'email'
    code: string
    newPassword: string
    confirmPassword: string
}

export interface WechatQrcodeData {
    sceneStr: string
    qrCodeUrl: string
    expireSeconds: number
}

export type WechatLoginStatus = 'WAITING' | 'SCANNED' | 'SUCCESS' | 'EXPIRED' | 'FAIL'

export interface WechatLoginCheckData extends Partial<LoginData> {
    status: WechatLoginStatus
    expireSeconds?: number
}

export type WechatLoginSuccessData = LoginData & { status: 'SUCCESS' }

export interface AccountSecurityData {
    passwordSet: boolean
    phoneBound: boolean
    maskedPhone?: string
    emailBound: boolean
    maskedEmail?: string
    wechatBound: boolean
    loginMethods: Array<'sms' | 'email' | 'password' | 'wechat' | string>
    canUnbindPhone: boolean
    canUnbindEmail: boolean
    canUnbindWechat: boolean
    smsAvailable: boolean
    emailAvailable: boolean
    wechatAvailable: boolean
    reRegistrationRestrictionEnabled: boolean
    reRegistrationRestrictionDays: number
    passwordPolicy: { minLength: number; maxLength: number }
}

export type AccountCodeChannel = 'sms' | 'email'

export interface AccountPasswordSetRequest {
    verifyType: AccountCodeChannel
    code: string
    newPassword: string
    confirmPassword: string
}

export interface AccountPasswordChangeRequest {
    oldPassword: string
    newPassword: string
    confirmPassword: string
}

export interface AccountBindRequest {
    bindType: AccountCodeChannel
    target: string
    code: string
}

export interface AccountUnbindRequest {
    unbindType: AccountCodeChannel | 'wechat'
    code: string
}

export interface AccountRebindRequest {
    bindType: AccountCodeChannel
    newTarget: string
    oldCode: string
    newCode: string
}

export interface AccountCancelRequest {
    verifyType: AccountCodeChannel
    code: string
}

export interface AccountLoginHistoryRequest {
    pageNum: number
    pageSize: number
}

export interface AccountLoginHistoryItem {
    id: number
    status: string
    ipaddr?: string
    loginLocation?: string
    browser?: string
    os?: string
    message?: string
    loginTime?: string
}

export interface AccountLoginHistoryData {
    total: number
    pageNum: number
    pageSize: number
    list: AccountLoginHistoryItem[]
}

export interface WechatBindCheckData {
    status: WechatLoginStatus
    expireSeconds?: number
}

export interface RealAuthVerifyRequest {
    realName: string
    idCard: string
}

export interface RealAuthStatusData {
    hasPhone: boolean
    enabled: boolean
    authType: string
    needPhone: boolean
    isReal: boolean
    realName?: string
    idCard?: string
}

export interface RechargePackageItem {
    id: number
    packageName: string
    credits: number
    originalPrice: number
    discount: number
    payPrice: number
    icon?: string
    description?: string
}

export interface RechargeOrderCreateRequest {
    packageId: number
    payType: 'alipay' | 'wxpay'
}

export interface RechargeOrderCreateData {
    orderNo: string | null
    qrCode: string | null
    pendingOrderNo: string | null
    pendingPayPrice: number | null
    pendingProductName: string | null
    pendingRemainSeconds: number | null
}

export interface RechargeOrderQueryData {
    orderNo: string
    productName: string
    credits: number
    payPrice: number
    payStatus: 'pending' | 'paid' | 'failed' | 'closed' | 'refunded'
    payTime?: string
    createTime?: string
    canRepay: boolean
}

export interface RechargeOrderRow {
    orderNo: string
    productName: string
    credits: number
    payPrice: number
    payStatus: string
    payTime?: string
    createTime?: string
    canRepay: boolean
}

export type RechargeOrderListResponse = ApiListEnvelopeData<RechargeOrderRow>

export interface CreditConsumeRecordRow {
    bizTraceId: string
    bizType: string
    bizTypeName: string
    bizName: string
    modelName?: string | null
    changeAmount: number
    consumedAmount: number
    frozenAmount: number
    hasRefund: boolean
    refundAmount: number
    extraAmount: number
    createTime: string | null
}

export type CreditConsumeListResponse = ApiListEnvelopeData<CreditConsumeRecordRow>

export type UserProjectType = 'movie' | 'series'

export interface UserProjectListRequest {
    projectName?: string
    projectType?: UserProjectType
    status?: 0 | 1 | 2 | 3 | 4 | 5
    pageNum?: number
    pageSize?: number
}

export interface PublicProjectVideoListRequest {
    projectName?: string
    projectType?: UserProjectType
    pageNum?: number
    pageSize?: number
}

export interface PublicProjectVideoRow {
    id: number
    projectName: string
    authorNickname?: string | null
    projectType?: UserProjectType | string | null
    projectDesc?: string | null
    publishTime?: string | null
    episodeCount?: number | null
    coverUrl?: string | null
    finalVideoUrl?: string | null
    previewVideoUrl?: string | null
    mediaWidth?: number | null
    mediaHeight?: number | null
    aspectRatio?: string | null
    ratioSource?: 'measured' | 'declared' | 'fallback' | null
    allowPreview?: boolean | null
    allowCopy?: boolean | null
    canViewProjectContent?: boolean | null
    viewProjectContentReasonCode?: PublicProjectAccessReasonCode | null
    canCopyProject?: boolean | null
    copyProjectReasonCode?: PublicProjectAccessReasonCode | null
    copyRequiresLogin?: boolean | null
    copyLabel?: string | null
}

export type PublicProjectAccessReasonCode =
    | 'PROJECT_UNAVAILABLE'
    | 'NO_APPROVED_SNAPSHOT'
    | 'PROJECT_CONTENT_SHARING_DISABLED'
    | 'PROJECT_TYPE_UNSUPPORTED'
    | 'PROJECT_CONTENT_NOT_VIEWABLE'
    | 'PROJECT_COPY_DISABLED'
    | 'RIGHTS_RESTRICTED'
    | 'PUBLISHED_SNAPSHOT_UNAVAILABLE'
    | (string & {})

export interface PublicProjectEpisodeItem {
    episodeId: number
    episodeNo?: number | null
    title?: string | null
    coverUrl?: string | null
    videoUrl?: string | null
}

export interface PublicProjectDetailRow {
    id: number
    projectName: string
    authorNickname?: string | null
    projectType?: UserProjectType | string | null
    coverUrl?: string | null
    finalVideoUrl?: string | null
    previewVideoUrl?: string | null
    mediaWidth?: number | null
    mediaHeight?: number | null
    aspectRatio?: string | null
    ratioSource?: 'measured' | 'declared' | 'fallback' | null
    publishTime?: string | null
    updateTime?: string | null
    projectDesc?: string | null
    videoStyleType?: string | null
    episodeCount?: number | null
    episodes?: PublicProjectEpisodeItem[] | null
    allowPreview?: boolean | null
    allowCopy?: boolean | null
    canViewProjectContent?: boolean | null
    viewProjectContentReasonCode?: PublicProjectAccessReasonCode | null
    canCopyProject?: boolean | null
    copyProjectReasonCode?: PublicProjectAccessReasonCode | null
    copyRequiresLogin?: boolean | null
    copyLabel?: string | null
}

export interface ProjectSnapshotFlowNode {
    id: string
    type: string
    stage: string
    title: string
    order: number
    contract?: string | null
    sourceEndpoint?: string | null
    data: Record<string, unknown>
    snapshotMeta?: Record<string, unknown> | null
}

export interface ProjectSnapshotFlowEdge {
    id: string
    source: string
    target: string
    relation: string
}

export interface ProjectSnapshotPreviewData {
    projectId: number
    projectName: string
    projectType: UserProjectType | string
    snapshotId: number
    revisionNo: number
    schemaVersion: number
    snapshotHash: string
    publishedAt: string
    allowPreview: boolean
    allowCopy: boolean
    copyLabel?: string | null
    nodes: ProjectSnapshotFlowNode[]
    edges: ProjectSnapshotFlowEdge[]
}

export interface ProjectSnapshotCopyRequest {
    id: number
    requestId: string
    projectName?: string
}

export interface ProjectSnapshotCopyResult {
    projectId: number
    sourceProjectId: number
    sourceSnapshotId: number
    copyLabel: string
    reused: boolean
}

export type DiscoveryMediaType = 'image' | 'video'

export type DiscoveryReviewStatus = 'PENDING' | 'APPROVED' | 'REJECTED' | 'REVOKED'

export type DiscoverySourceType = 'USER' | 'ADMIN'

export type DiscoveryRatioSource = 'declared'

export interface PublicDiscoveryPageRequest {
    pageNum?: number
    pageSize?: number
    name?: string
    mediaType?: DiscoveryMediaType
}

export interface DiscoveryMediaBase {
    id: number
    name: string
    description: string
    mediaType: DiscoveryMediaType
    coverUrl: string
    mediaUrl: string | null
    previewVideoUrl?: string | null
    mediaWidth: number
    mediaHeight: number
    aspectRatio: string
    ratioSource: DiscoveryRatioSource
    sourceType: DiscoverySourceType
}

export interface PublicDiscoveryItem extends DiscoveryMediaBase {
    publisherName: string
    publisherAvatar: string | null
    publishTime: string | null
}

export interface PublicDiscoveryDetailRequest {
    id: number
}

export interface UserDiscoverySubmitRequest {
    mediaType: DiscoveryMediaType
    name: string
    description: string
    coverUrl: string
    mediaUrl: string
    mediaWidth: number
    mediaHeight: number
    aspectRatio: string
    previewVideoUrl?: string | null
}

export interface UserDiscoverySubmitResult {
    id: number
}

export interface UserDiscoveryMyPageRequest {
    pageNum?: number
    pageSize?: number
}

export interface UserDiscoveryDetailRequest {
    id: number
}

export interface UserDiscoveryItem extends DiscoveryMediaBase {
    userId: number
    sourceType: 'USER'
    submitterName: string
    reviewStatus: DiscoveryReviewStatus
    reviewReason?: string | null
    reviewTime?: string | null
    publishTime?: string | null
    sortOrder: number
    createTime: string | null
    updateTime: string | null
    status: '0' | '1'
}

export interface UserDiscoveryResubmitRequest extends UserDiscoverySubmitRequest {
    id: number
}

export interface UserDiscoveryDeleteRequest {
    id: number
}

export interface UserProjectRow {
    id: number
    projectName: string
    projectDesc?: string | null
    projectType: UserProjectType
    coverUrl?: string | null
    aspectRatio?: string | null
    scriptType?: string | null
    videoStyleType?: string | null
    videoStyleValue?: string | null
    styleSource?: 'official' | 'custom' | null
    styleAssetId?: number | null
    styleLocked?: boolean | null
    defaultGenMode?: string | null
    defaultStoryboardMode?: string | null
    defaultCreationMode?: string | null
    currentStep?: number | null
    status: 0 | 1 | 2 | 3 | 4 | 5
    statusReason?: string | null
    isPublic?: string | null
    allowPreview?: boolean | null
    allowCopy?: boolean | null
    publishedSnapshotId?: number | null
    sourceProjectId?: number | null
    sourceSnapshotId?: number | null
    copyLabel?: string | null
    copyCount?: number | null
    createTime?: string | null
    updateTime?: string | null
    episodeCount?: number | null
    episodeEditorId?: number | null
    finalVideoUrl?: string | null
    pendingVideoUrl?: string | null
    exportStatus?: number | null
}

export interface UserProjectCreateRequest {
    projectName: string
    projectDesc?: string
    projectType: UserProjectType
    coverUrl?: string
    aspectRatio?: string
    scriptType?: 'plot' | 'monologue'
    videoStyleType?: string
    videoStyleValue?: string
    styleSource: 'official' | 'custom'
    styleAssetId: number
    defaultGenMode?: 'economy' | 'performance'
    defaultStoryboardMode?: 'single' | 'grid'
    defaultCreationMode?: 'i2v' | 'multi' | 'pro' | 'auto_grid'
}

export interface UserEpisodeRow {
    id: number
    projectId: number
    episodeNo?: number
    comicTitle?: string | null
    comicDesc?: string | null
    status?: number
    statusReason?: string | null
    createTime?: string | null
    updateTime?: string | null
    episodeEditorId?: number | null
    finalVideoUrl?: string | null
    pendingVideoUrl?: string | null
    exportStatus?: number | null
}

export interface UserEpisodeDetailRequest {
    id: number
}

export interface UserEpisodeUpdateRequest {
    id: number
    comicTitle?: string
    comicDesc?: string
    comicCoverUrl?: string
    genMode?: 'economy' | 'performance'
    creationMode?: 'i2v' | 'multi' | 'pro' | 'auto_grid'
}

export interface UserEpisodeDeleteRequest {
    id: number
}

export interface UserEpisodeCreateRequest {
    projectId: number
    comicTitle: string
    comicDesc?: string
    comicCoverUrl?: string
    genMode?: 'economy' | 'performance'
    storyboardMode?: 'single' | 'grid'
    creationMode?: 'i2v' | 'multi' | 'pro' | 'auto_grid'
}

export interface UserProjectUpdateRequest {
    id: number
    projectName?: string
    projectDesc?: string
    coverUrl?: string
    aspectRatio?: string
    scriptType?: 'plot' | 'monologue'
    videoStyleType?: string
    videoStyleValue?: string
    styleSource?: 'official' | 'custom'
    styleAssetId?: number
    defaultGenMode?: 'economy' | 'performance'
    defaultStoryboardMode?: 'single' | 'grid'
    defaultCreationMode?: 'i2v' | 'multi' | 'pro' | 'auto_grid'
    allowPreview?: boolean
    allowCopy?: boolean
}

export type UserAssetApiType =
    | 'style'
    | 'reference_scene'
    | 'reference_character'
    | 'reference_prop'
    | 'scene'
    | 'character'
    | 'prop'
    | 'file'
    | 'pose'
    | 'effect'
    | 'expression'
    | 'mood'
    | 'camera'
    | 'other'

export type UserAssetQuerySource = 'personal' | 'official' | 'all'

export interface UserAssetQueryRequest {
    source?: UserAssetQuerySource
    projectId?: number
    episodeId?: number
    assetType?: UserAssetApiType | string
    assetName?: string
    pageNum?: number
    pageSize?: number
}

export interface UserAssetOfficialQueryRequest {
    assetType?: UserAssetApiType | string
    assetName?: string
}

export interface UserAssetOfficialRow {
    id: number
    assetType: string
    assetName: string
    promptText?: string | null
    imageUrl?: string | null
}

export interface UserAssetCustomTypeItem {
    code: string
    name: string
    description?: string
}

export interface UserAssetCustomListRequest {
    assetType?: string
    keyword?: string
    pageNum?: number
    pageSize?: number
}

export interface UserAssetCustomRow {
    id: number
    assetType: string
    assetName: string
    personalityDesc?: string | null
    promptText?: string | null
    imageUrl?: string | null
    sourceType?: string | null
    sortOrder?: number | null
    remark?: string | null
    createTime?: string | null
}

export interface UserAssetCustomCreateRequest {
    assetType: string
    assetName: string
    personalityDesc?: string
    promptText?: string
    imageUrl?: string
    remark?: string
}

export interface UserAssetCustomCreateData {
    id: number
}

export interface UserAssetCustomDetailRequest {
    id: number
}

export interface UserAssetCustomUpdateRequest {
    id: number
    assetName?: string
    personalityDesc?: string
    promptText?: string
    imageUrl?: string
    remark?: string
}

export interface UserAssetCustomDeleteRequest {
    id: number
}

export interface MergedAssetPageRequest {
    assetType?: string
    categoryCode?: string
    keyword?: string
    sourceFlag?: 'custom' | 'official' | 'USER' | 'OFFICIAL' | 'ALL' | string
    pageNum?: number
    pageSize?: number
}

export interface UserAssetStyleCategoryItem {
    code: string
    label: string
}

export interface MergedAssetVO {
    id: number
    assetType: string
    assetName: string
    personalityDesc?: string | null
    promptText?: string | null
    imageUrl?: string | null
    sourceFlag: 'custom' | 'official' | 'USER' | 'OFFICIAL' | string
    sourceType?: string | null
    sortOrder?: number | null
    remark?: string | null
    createTime?: string | null
}

export interface AssetCenterCategoryTreeVO {
    projectId: number
    projectName: string
    projectType?: 'series' | 'movie' | string | null
    episodeId?: number | null
    episodeNo?: number | null
    episodeTitle?: string | null
    categoryCode?: string | null
    categoryName?: string | null
    assetCount?: number | null
    children?: AssetCenterCategoryTreeVO[]
}

export interface AssetCenterListRequest {
    projectId: number
    episodeId?: number
    categoryCode?: string
    assetType?: UserAssetApiType | string
    keyword?: string
    pageNum?: number
    pageSize?: number
}

export interface AssetCenterItemVO {
    id: number
    projectId: number
    episodeId: number
    categoryCode?: string | null
    categoryName?: string | null
    name?: string | null
    mediaUrl?: string | null
    assetType?: string | null
    assetName?: string | null
    coverUrl?: string | null
    createTime?: string | null
    updateTime?: string | null
}

export interface AssetCenterDetailRequest {
    categoryCode: string
    id: number | string
}

export interface AssetCenterDetailVO {
    id: number
    categoryCode: string
    categoryName?: string | null
    name: string
    projectId: number
    episodeId: number
    imageUrl?: string | null
    videoUrl?: string | null
    audioUrl?: string | null
    coverUrl?: string | null
    content?: Record<string, unknown> | null
    createTime?: string | null
    assetType?: string | null
    assetName?: string | null
    updateTime?: string | null
}

export interface UserAssetRpsListRequest {
    projectId?: number
    episodeId?: number
    assetType?: UserAssetApiType | string
    isUse?: number
}

export interface RoleVoiceBindingVO {
    bindingId?: number
    assetId?: number
    voiceLibraryId?: number
    personalAudioAssetId?: string | number
    voiceCode?: string | null
    voiceName?: string | null
    avatarUrl?: string | null
    sampleUrl?: string | null
    sampleText?: string | null
    language?: string | null
    gender?: string | null
    ageRange?: string | null
    supportsEmotion?: boolean | null
    supportsSpeed?: boolean | null
    supportsPitch?: boolean | null
    defaultSpeed?: number | null
    defaultPitch?: number | null
    overrideSpeed?: number | null
    overridePitch?: number | null
    overrideEmotion?: string | null
    offlineTime?: string | null
    offline?: boolean | null
}

export interface UserAssetRpsFormRow {
    id: number
    assetId?: number | null
    assetType?: UserAssetApiType | string | null
    name: string
    imageUrl?: string | null
    promptText?: string | null
    descriptions?: string | null
    prompt?: string | null
    summary?: string | null
    introduction?: string | null
    changeReason?: string | null
    visualDescStatus?: string | null
    createSource?: string | null
    canAutoGenerateImage?: boolean | null
    promptVariantCount?: number | null
    imageCount?: number | null
    currentImageId?: number | null
    isUse?: number | null
    images?: UserAssetRpsFormImageRow[]
}

export interface UserAssetRpsRow {
    id: number
    assetType: string
    assetName: string
    forms?: UserAssetRpsFormRow[]
    createTime?: string | null
    updateTime?: string | null
    createSource?: string | null
    sourceType?: number | null
    introduction?: string | null
    summary?: string | null
    aliasesName?: string | null
    gender?: string | null
    ageRange?: string | null
    roleLevel?: string | null
    archetype?: string | null
    eraPeriod?: string | null
    occupation?: string | null
    costumeTier?: number | string | null
    socialClass?: string | null
    visualKeywords?: string[] | null
    personalityTags?: string[] | null
    suggestedColors?: string[] | null
    primaryIdentifier?: string | null
    expectedAppearances?: Array<{ id?: number; label?: string; name?: string }> | string | null
    availableSlots?: string[] | string | null
    hasCrowd?: number | null
    crowdDescription?: string | null
    profileData?: string | null
    voiceBinding?: RoleVoiceBindingVO | null
}

export interface UserAssetRpsCreateRequest {
    projectId: number
    episodeId: number
    name: string
    assetType: 'scene' | 'character' | 'prop' | string
}

export interface UserAssetRpsFormCreateRequest {
    projectId: number
    episodeId: number
    assetId: number
    imageUrl: string
    name?: string
    sourceType: 'upload' | 'official' | 'ai'
}

export interface UserAssetRpsFormListRequest {
    projectId?: number
    episodeId?: number
    assetType?: UserAssetApiType | string
    assetId?: number
}

export interface UserAssetRpsFormUseRequest {
    projectId?: number
    imageId: number
}

export interface UserAssetRpsFormUseBatchData {
    total?: number
    successCount?: number
    failCount?: number
    successIds?: number[]
    failures?: Array<{ id?: number | null; reason?: string }>
}

export interface UserAssetRpsFormUnuseRequest {
    projectId?: number
    imageId?: number
    imageIds?: number[]
    id?: number
}

export interface UserAssetRpsFormImageRow {
    id: number
    imgId?: number
    formId: number
    name?: string | null
    imageUrl?: string | null
    sourceType?: string | null
    promptText?: string | null
    isUse?: number | null
    descriptionIndex?: number | null
    referenceImages?: string[] | null
    canSplit?: boolean | null
}

export interface UserAssetRpsFormImageCreateRequest {
    formId: number
    imageUrl: string
    name?: string
    sourceType: 'upload' | 'official' | 'ai_auto' | 'ai_manual' | 'migrate' | string
    asInUse?: boolean
}

export interface UserAssetRpsFormImageUpdateRequest {
    imageId: number
    name?: string
    imageUrl?: string
    descriptionIndex?: number
    referenceImages?: string[]
}

export interface UserAssetRpsFormImageListRequest {
    formId?: number
    projectId?: number
    episodeId?: number
    assetId?: number
    assetType?: UserAssetApiType | string
    isUse?: number | null
}

export interface UserAssetRpsFormImageDeleteRequest {
    imageId: number
}

export interface UserAssetRpsSceneImageSplitRequest {
    projectId: number
    sourceImageId?: number
    sourceImageIds?: number[]
}

export interface UserAssetRpsSceneImageSplitChildRow {
    id: number
    formId: number
    formName?: string
    assetId?: number
    assetName?: string
    assetType?: string
    projectId?: number
    episodeId?: number
    name?: string
    imageUrl?: string
    sourceType?: string
    isUse?: number
    imageStatus?: string
    sortOrder?: number
}

export interface UserAssetRpsSceneImageSplitResult {
    sourceImageId: number
    assetId: number
    formId: number
    children: UserAssetRpsSceneImageSplitChildRow[]
}

export interface UserAssetRpsSceneImageSplitData {
    summary: {
        total: number
        successCount: number
        failCount: number
        successIds: number[]
        failures: Array<{ id: number | null; reason: string }>
    }
    results: UserAssetRpsSceneImageSplitResult[]
}

export interface UserAssetRpsFormImageUpscaleRequest {
    imageId: number
    modelCode?: string
    resolution?: string
}

export interface UserAssetRpsFormImageUpscaleSubmitData {
    taskId: number
    status: string
}

export interface UserAssetRpsExpectedAppearanceUpdateItem {
    id: number
    name: string
    change_reason?: string
    changeReason?: string
    label?: string
}

export interface UserAssetRpsUpdateMainRequest {
    id: number
    name?: string
    profileData?: string

    gender?: string
    aliases?: string
    aliasesName?: string
    ageRange?: string
    archetype?: string
    eraPeriod?: string
    occupation?: string
    roleLevel?: string
    costumeTier?: number
    introduction?: string
    socialClass?: string
    visualKeywords?: string[]
    personalityTags?: string[]
    suggestedColors?: string[]
    primaryIdentifier?: string
    expectedAppearances?: UserAssetRpsExpectedAppearanceUpdateItem[]

    summary?: string
    hasCrowd?: number
    crowdDescription?: string
    availableSlots?: string

}

export interface UserAssetRpsUpdateFormRequest {
    id: number
    name?: string
    changeReason?: string
    promptVersion?: string
    promptText?: string

    summary?: string
    introduction?: string
    hasCrowd?: number
    crowdDescription?: string
    availableSlots?: string[]

    appearanceId?: number
    descriptions?: string

    prompt?: string


    imageUrl?: string
}

export interface UserAssetRpsDeleteRequest {
    id?: number
    formId?: number
    ids?: number[]
}

export interface UserAssetRpsDeleteBatchData {
    total?: number
    successCount?: number
    failCount?: number
    successIds?: number[]
    failures?: Array<{ id?: number | null; reason?: string }>
}

export interface UserAssetRpsCreateOtherRequest {
    imageUrl: string
    name?: string
}

export interface UserAssetRpsAiExtractRequest {
    projectId: number
    episodeId: number
    model: string
    imageSize?: string
    resolution?: string
    refImages?: string[]
    promptText?: string
    genType: 'multicam' | 'triview'
    multicamParams?: string
    assetType?: 'scene' | 'character' | 'prop'
}

export interface UserAssetListRequest {
    projectId?: number
    episodeId?: number
    assetType?: UserAssetApiType
    assetName?: string
}

export interface UserAssetRow {
    id: number
    projectId?: number | null
    episodeId?: number | null
    assetType: UserAssetApiType | string
    assetName: string
    personalityDesc?: string | null
    refImageUrl?: string | null
    extraImages?: string | null
    sourceType?: number | null
    createTime?: string | null
    updateTime?: string | null
}

export interface OssRemoteUploadResult {
    url: string
    fileName: string
    originalFileName: string
    fileSize: number
}

export interface TouchEditPointDetectRequest {
    image: string
    prompt: string
}

export interface TouchEditPointDetectData {
    name?: string
    label?: string
    objectName?: string
    data?: {
        name?: string
        label?: string
        objectName?: string
    }
}

export interface TouchEditGenerateRequest {
    image: string
    projectId?: number
    edits: Array<{
        id: string
        source: 'point' | 'marquee' | 'brush'
        kind: 'modify' | 'move'
        rect: { x: number; y: number; w: number; h: number }
        fromRect?: { x: number; y: number; w: number; h: number }
        brushPath?: { x: number; y: number }[]
        brushSize?: number
        detectLabel?: string
        instruction: string
    }>
}

export interface TouchEditGenerateData {
    taskId?: number
    imageUrl?: string
    recordId?: number
    name?: string
    data?: {
        taskId?: number
        imageUrl?: string
        recordId?: number
    }
}

export interface LayerSplitRequest {
    image: string
    projectId?: number
    regions: Array<{
        id: string
        rect: { x: number; y: number; w: number; h: number }
        prompt?: string
    }>
    autoDetect?: boolean
}

export interface LayerSplitData {
    taskId?: number
    backgroundResourceId?: string
    backgroundUrl: string
    canvasWidth?: number
    canvasHeight?: number
    layers: Array<{
        id: string
        resourceId?: string
        mediaUrl: string
        label?: string
        rect?: { x: number; y: number; w: number; h: number }
    }>
}

export interface LayerMergeRequest {
    backgroundUrl: string
    layers: Array<{
        id: string
        mediaUrl: string
        transform: {
            rect: { x: number; y: number; w: number; h: number }
            rotationDeg: number
            flipX: boolean
            flipY: boolean
        }
    }>
}

export interface LayerMergeData {
    mediaUrl: string
}

export interface UserAssetCreateRequest {
    projectId: number
    episodeId: number
    assetType: UserAssetApiType | string
    assetName: string
    personalityDesc?: string
    refImageUrl?: string
    extraImages?: string
    sourceType?: number
}

export interface CreationStepRequest {
    projectId: number
    episodeId?: number
}

export type CreationStepStatus = 'completed' | 'current' | 'waiting'

export interface CreationStepItem {
    step: number
    name: string
    status: CreationStepStatus
}

export interface CreationStepState {
    currentStep: number
    steps: CreationStepItem[]
}

export interface CreationStepAdvanceRequest extends CreationStepRequest {
    completedStep: number
}

export interface ScriptDetailByProjectRequest {
    projectId: number
    episodeId: number
}

export interface ScriptDetailRow {
    id: number
    projectId: number
    episodeId: number
    originalText?: string | null
    contentHash?: string | null
    isExtracted?: number
    comicVersion?: number
    status?: number
    createTime?: string | null
    updateTime?: string | null
}

export interface ScriptSaveRequest {
    projectId: number
    episodeId: number
    originalText: string
    baseScriptId?: number
    baseContentHash?: string
}

export interface ScriptListRequest extends ScriptDetailByProjectRequest {
    status?: 0 | 1 | 2
    pageNum?: number
    pageSize?: number
}

export interface ScriptListResult {
    rows: ScriptDetailRow[]
    total: number
    pageNum: number
    pageSize: number
    hasMore: boolean
}

export interface ScriptUploadRequest {
    file: File
    projectId: number
    episodeId?: number
}

export interface ProjectOrEpisodeIdRequest {
    id: number
}

export interface UserProjectPublishRequest {
    id: number
    projectDesc: string
    coverUrl: string
}

export interface StoryboardReferenceImageSnapshot {
    n?: number
    name?: string
    assetKind?: 'character' | 'scene' | 'prop' | string | null
    assetName?: string | null
    url?: string | null
    type?: 'REFERENCE' | 'DESCRIPTION' | string | null
}

export interface UserStoryboardListRequest {
    projectId: number
    episodeId?: number
}

export interface UserStoryboardSpeakerVoice {
    roleName?: string | null
    assetId?: number | null
    voiceBound?: boolean | null
    voiceLibraryId?: number | null
    voiceCode?: string | null
    voiceName?: string | null
}

export interface StoryboardImageReference {
    index: number
    name: string
    imageId?: string
    sourceUrl?: string
}

export interface UserStoryboardListRow {
    scriptImageReferences?: StoryboardImageReference[] | null
    imagePromptReferences?: StoryboardImageReference[] | null
    id: number
    projectId: number
    episodeId?: number
    sortOrder?: number
    title?: string
    storyScript?: string | null
    dialogueText?: string | null
    subtitleText?: string | null
    voiceType?: 'narration' | 'dialogue' | 'mixed' | string | null
    speakerRoles?: string[] | null
    speakerVoices?: UserStoryboardSpeakerVoice[] | null
    audioStatus?: 'SUCCEEDED' | 'PROCESSING' | 'FAILED' | 'NONE' | string | null
    imagePrompt?: string | null
    videoPrompt?: string | null
    videoPromptImage?: string | null
    gridType?: string | null
    recommendedDurationSeconds?: number | null
    recommendedDurationSource?: string | null
    recommendedDurationDescription?: string | null
    finalImageId?: number | null
    finalVideoId?: number | null
    finalAudioId?: number | null
    finalImageUrl?: string | null
    finalVideoUrl?: string | null
    finalComposeVideoUrl?: string | null
    referenceImages?: StoryboardReferenceImageSnapshot[] | null
    createTime?: string | null
}

export interface UserStoryboardDetailRequest {
    id: number
}

export interface UserStoryboardCreateRequest {
    projectId: number
    episodeId?: number
    title?: string
    sourceStoryboardId?: number
}

export type UserStoryboardCreateData = UserStoryboardListRow

export interface UserStoryboardDeleteRequest {
    ids: number[]
}

export interface UserStoryboardUpdateRequest {
    scriptImageReferences?: StoryboardImageReference[]
    id: number
    title?: string
    storyScript?: string
    dialogueText?: string
    sortOrder?: number
}

export type UserStoryboardSaveRequest = UserStoryboardUpdateRequest

export interface UserStoryboardSortRequest {
    sortedIds: number[]
}

export interface StoryboardGenerateScriptRequest {
    projectId: number
    episodeId: number
    sceneIds?: number[]
    agentCode?: string
    modelCode?: string
    mode?: string
    overwrite?: boolean
}

export interface StoryboardGenerateScriptData {
    taskId: number
    status: string
    totalBatches?: number
    totalShots?: number
    warning?: string | null
}

export interface UserTaskResumeRequest {
    taskId: number
}

export interface UserTaskResumeData {
    taskId: number
    status: string
    totalBatches?: number
    totalShots?: number
}

export interface StoryboardGenerateScriptResumeRequest {
    taskId: number
}

export interface StoryboardGenerateScriptResumeData {
    taskId: number
    status: string
    totalBatches?: number
}

export interface StoryboardGenerateImagePromptRequest {
    projectId: number
    episodeId: number
    storyboardIds: number[]
    agentCode?: string
    modelCode?: string
    overwrite?: boolean
}

export interface StoryboardGenerateImagePromptData {
    taskId: number
    status: string
    totalShots?: number
}

export interface StoryboardGenerateImageWithPromptRequest {
    projectId: number
    episodeId: number
    storyboardIds: number[]
    agentCode?: string
    modelCode?: string
    overwrite?: boolean
    genAgentCode?: string
    genModelName?: string
    genAspectRatio?: string
    genSize?: string
    genScenario?: string
    genNegativePrompt?: string
}

export type StoryboardGenerateImageWithPromptData = StoryboardGenerateImagePromptData

export interface StoryboardGenerateImagePromptResumeRequest {
    taskId: number
}

export interface StoryboardGenerateImagePromptResumeData {
    taskId: number
    status: string
    totalShots?: number
}

export interface StoryboardGenerateVideoPromptRequest {
    projectId: number
    episodeId: number
    storyboardIds?: number[]
    agentCode?: string
    modelCode?: string
    overwrite?: boolean
}

export interface StoryboardGenerateVideoPromptData {
    taskId: number
    status: string
    totalShots?: number
}

export interface StoryboardGenerateVideoWithPromptRequest {
    projectId: number
    episodeId: number
    storyboardIds?: number[]
    agentCode?: string
    modelCode?: string
    overwrite?: boolean
    genModelName?: string
    genAspectRatio?: string
    genDurationSeconds?: number
    genResolution?: string
    genGenerateAudio?: boolean
}

export type StoryboardGenerateVideoWithPromptData = StoryboardGenerateVideoPromptData

export interface StoryboardGenerateGridVideoWithPromptRequest {
    projectId: number
    episodeId: number
    storyboardIds: number[]
    modelCode?: string
    overwrite?: boolean
    genModelName?: string
    genAspectRatio?: string
    genDurationSeconds?: number
    genResolution?: string
    genGenerateAudio?: boolean
}

export type StoryboardGenerateGridVideoWithPromptData = StoryboardGenerateVideoPromptData

export interface StoryboardGenerateVideoPromptResumeRequest {
    taskId: number
}

export interface StoryboardGenerateVideoPromptResumeData {
    taskId: number
    status: string
    totalShots?: number
}

export interface StoryboardSaveVideoPromptRequest {
    storyboardId: number
    videoPrompt: string
}

export interface StoryboardGenerateVideoPromptImageRequest {
    projectId: number
    episodeId: number
    storyboardIds?: number[]
    agentCode?: string
    modelCode?: string
    overwrite?: boolean
}

export type StoryboardGenerateVideoPromptImageData = StoryboardGenerateVideoPromptData

export interface StoryboardGenerateVideoPromptGridRequest {
    projectId: number
    episodeId: number
    storyboardIds?: number[]
    agentCode?: string
    modelCode?: string
    overwrite?: boolean
}

export type StoryboardGenerateVideoPromptGridData = StoryboardGenerateVideoPromptData

export interface StoryboardSetFinalRequest {
    storyboardId: number
    recordId: number
    recordType: 'image' | 'video' | 'audio'
}

export interface StoryboardImagePromptResolveRequest {
    projectId: number
    episodeId: number
    imagePrompt?: string | null
    referenceAudioRecordIds?: number[] | null
    referenceAudioIds?: number[] | null
}

export interface StoryboardImagePromptReferenceItem {
    n?: number | null
    name?: string | null
    imageId?: number | null
    url?: string | null
}

export type StoryboardAudioReferenceSourceType = 'VOICE_SAMPLE' | 'AUDIO_RECORD' | 'UPLOAD' | 'PERSONAL_VOICE'

export interface StoryboardAudioReferenceItem {
    index?: number | null
    name?: string | null
    sourceType?: StoryboardAudioReferenceSourceType | string | null
    assetId?: number | null
    bindingId?: number | null
    voiceLibraryId?: number | null
    audioRecordId?: number | null
    referenceAudioId?: number | null
    voiceName?: string | null
    sampleUrl?: string | null
    format?: string | null
    durationMs?: number | null
}

export interface StoryboardImagePromptResolveData {
    referenceImageIds: number[]
    referenceImageUrls: string[]
    unresolvedNames: string[]
    references?: StoryboardImagePromptReferenceItem[] | null
    referenceAudioUrls?: string[] | null
    audioReferences?: StoryboardAudioReferenceItem[] | null
    unresolvedAudioNames?: string[] | null
    unresolvedAudioRecordIds?: number[] | null
    unresolvedReferenceAudioIds?: number[] | null
}

export interface ReferenceAudioUploadRequest {
    projectId: number
    episodeId?: number
    audioName: string
    audioUrl: string
}

export interface ReferenceAudioVO {
    id: number
    userId?: number
    projectId?: number
    episodeId?: number
    audioName: string
    audioUrl: string
    durationMs?: number | null
    audioFormat?: string | null
    fileSize?: number | null
    status?: string | null
    createTime?: string | null
}

export interface ReferenceAudioDeleteRequest {
    id: number
}

export type StoryboardGenerateMediaType = 'image' | 'grid' | 'i2v' | 'multi' | 'edge'

export type StoryboardRecordGenType =
    | StoryboardGenerateMediaType
    | 'upload_video'
    | 'compose'

export interface StoryboardGenerateMediaParams {
    sceneIds?: string
    characterIds?: string
    propIds?: string
    poseIds?: string
    expressionIds?: string
    effectIds?: string
    sketchIds?: string
    shotSize?: string
    cameraAngle?: string
    focalLength?: string
    colorTone?: string
    lighting?: string
    exposureBlur?: string
    imagePrompt?: string
    cameraMovement?: string
    shootingTechnique?: string
    videoPrompt?: string
}

export interface StoryboardGenerateMediaRequest {
    storyboardId: number
    genType: StoryboardGenerateMediaType
    modelId: number
    userInputText?: string
    promptId?: number
    baseImageId?: number
    firstImageId?: number
    lastImageId?: number
    videoDuration?: number
    soundDesc?: string
    genParams?: StoryboardGenerateMediaParams
}

export interface StoryboardGenerateMediaData {
    id: number
    storyboardId: number
    genType: StoryboardGenerateMediaType
    fileUrl?: string | null
    modelId: number
    userInputText?: string | null
    baseImageId?: number | null
    firstImageId?: number | null
    lastImageId?: number | null
    videoDuration?: number | null
    soundDesc?: string | null
    costCredits?: number | null
    isSelected?: number | null
    taskId?: number | null
    status?: 'PENDING' | 'PROCESSING' | 'SUCCEEDED' | 'FAILED' | string
    createTime?: string | null
}

export interface StoryboardVideoGenerateItemResult {
    storyboardId: number
    accepted: boolean
    reason?: string | null
}

export interface StoryboardVideoGenerateRequest {
    storyboardIds: number[]
    modelName?: string
    videoPrompt?: string | null
    baseImageRecordId?: number | null
    referenceOverrides?: Record<string, string> | null
    aspectRatio?: string
    durationSeconds?: number
    resolution?: string
    count?: number
    generateAudio?: boolean
    referenceAudioRecordIds?: number[] | null
    referenceAudioIds?: number[] | null
    referenceVideoRecordIds?: number[] | null
    userInputText?: string | null
}

export interface StoryboardVideoGenerateData {
    taskId: number
    status: 'PENDING' | 'PROCESSING' | 'SUCCEEDED' | 'PARTIAL_FAILED' | 'FAILED' | 'CANCELLED' | string
    modelName?: string
    totalShots?: number
    countPerShot?: number
    totalSubtasks?: number
    items?: StoryboardVideoGenerateItemResult[]
    storyboardId?: number
    count?: number
}

export interface StoryboardVideoImageGenerateRequest {
    storyboardIds: number[]
    images?: string[]
    videoPrompt?: string | null
    modelName?: string
    baseImageRecordId?: number | null
    aspectRatio?: string
    durationSeconds?: number
    resolution?: string
    count?: number
    generateAudio?: boolean
    referenceAudioRecordIds?: number[] | null
    referenceAudioIds?: number[] | null
    userInputText?: string | null
}

export type StoryboardVideoImageGenerateData = StoryboardVideoGenerateData

export interface StoryboardVideoEdgeFrameItem {
    storyboardId: number
    firstImageUrl?: string
    firstImageRecordId?: number
    lastImageUrl?: string
    lastImageRecordId?: number
    audios?: Array<{ audioUrl: string; durationSeconds: number }>
    referenceAudioIds?: number[] | null
}

export interface StoryboardVideoEdgeGenerateRequest {
    storyboardIds: number[]
    items: StoryboardVideoEdgeFrameItem[]
    modelName?: string
    videoPrompt?: string | null
    aspectRatio?: string
    durationSeconds?: number
    resolution?: string
    count?: number
    generateAudio?: boolean
    userInputText?: string | null
}

export type StoryboardVideoEdgeGenerateData = StoryboardVideoGenerateData

export interface StoryboardVideoGridGenerateRequest {
    storyboardIds: number[]
    videoPrompt?: string | null
    modelName?: string
    aspectRatio?: string
    durationSeconds?: number
    resolution?: string
    count?: number
    generateAudio?: boolean
    referenceAudioRecordIds?: number[] | null
    referenceAudioIds?: number[] | null
    userInputText?: string | null
}

export type StoryboardVideoGridGenerateData = StoryboardVideoGenerateData

export interface StoryboardVideoResumeRequest {
    taskId: number
}

export interface StoryboardGenerateImageResumeRequest {
    taskId: number
}

export interface StoryboardImageGenerateItemResult {
    storyboardId: number
    accepted: boolean
    reason?: string | null
}

export interface StoryboardGenerateImageRequest {
    imageReferences?: StoryboardImageReference[]
    storyboardIds: number[]
    agentCode?: string
    imagePrompt?: string
    modelName?: string
    aspectRatio?: string
    size?: string
    count?: number
    scenario?: string
    negativePrompt?: string
    userInputText?: string
}

export interface StoryboardGenerateImageData {
    taskId: number
    status: 'PENDING' | 'PROCESSING' | 'SUCCEEDED' | 'PARTIAL_FAILED' | 'FAILED' | 'CANCELLED' | string
    modelName?: string
    totalShots?: number
    countPerShot?: number
    totalSubtasks?: number
    items?: StoryboardImageGenerateItemResult[]
    storyboardId?: number
    imageUrl?: string | null
    providerTaskId?: string | null
    recordId?: number | null
}

export interface MediaTaskDetail {
    id: number
    status: 'PENDING' | 'QUEUED' | 'PROCESSING' | 'SUCCEEDED' | 'FAILED' | 'CANCELLED' | string
    ossUrl?: string | null
    imageUrl?: string | null
    originUrl?: string | null
    errorMessage?: string | null
    mediaType?: string | null
    bizTaskType?: string | null
    eta?: TaskEtaData
}

export type StoryboardRecordListType = 'image' | 'video' | 'compose'

export type StoryboardRecordListGenType = StoryboardRecordListType

export interface StoryboardRecordListByStoryboardRequest {
    projectId: number
    episodeId: number
    type: StoryboardRecordListType
}

export interface StoryboardRecordListByStoryboardRow {
    id: number
    displayName?: string | null
    storyboardId: number
    genType: StoryboardRecordGenType | string
    fileUrl?: string | null
    isSelected?: number | null
    createTime?: string | null
    status?: 'PENDING' | 'PROCESSING' | 'SUCCEEDED' | 'FAILED' | string
    taskId?: number | null
}

export type StoryboardRecordRow = StoryboardRecordListByStoryboardRow

export interface StoryboardSetFinalImageItem {
    storyboardId: number
    recordId: number
}

export interface StoryboardSetFinalImageRequest {
    projectId?: number
    episodeId?: number
    storyboardId?: number
    recordId?: number
    items?: StoryboardSetFinalImageItem[]
}

export interface StoryboardSetFinalImageBatchData {
    total?: number
    successCount?: number
    failCount?: number
    successIds?: number[]
    failures?: Array<{ id?: number | null; reason?: string }>
}

export type StoryboardUnSetFinalImageRequest = StoryboardSetFinalImageRequest

export type StoryboardSetFinalVideoRequest = StoryboardSetFinalImageRequest

export type StoryboardUnSetFinalVideoRequest = StoryboardSetFinalVideoRequest

export type StoryboardUnSetFinalAudioRequest = StoryboardSetFinalImageRequest

export type StoryboardRecordDeleteRequest = StoryboardSetFinalImageRequest

export type StoryboardUploadMediaType = 'image' | 'video'

export interface StoryboardUploadRequest {
    projectId: number
    episodeId: number
    storyboardId: number
    imageUrl: string
    mediaType?: StoryboardUploadMediaType
    videoDuration?: number
}

export interface StoryboardUploadData {
    id: number
    storyboardId: number
    genType: string
    fileUrl?: string | null
    modelId?: number | null
    userInputText?: string | null
    costCredits?: number | null
    isSelected?: number | null
    status?: string | null
    videoDuration?: number | null
    createTime?: string | null
}

export type StoryboardUploadImageRequest = Omit<StoryboardUploadRequest, 'mediaType'> & {
    mediaType?: 'image'
}

export type StoryboardUploadImageData = StoryboardUploadData

export type StoryboardUploadVideoRequest = Omit<StoryboardUploadRequest, 'imageUrl' | 'mediaType'> & {
    imageUrl?: string
    videoUrl?: string
    mediaType?: 'video'
}

export type StoryboardUploadVideoData = StoryboardUploadData

export type StoryboardUploadGenType = StoryboardUploadMediaType

export interface StoryboardGenerateAudioRequest {
    storyboardId: number
    ttsText: string
    voiceLibraryId?: number
    voiceModelId?: number
    timbreCode?: string
    emotion?: string
    emotionScale?: number
    speechRate?: number
    loudnessRate?: number
    pitch?: number
    audioFormat?: string
    sampleRate?: number
}

export type StoryboardLipSyncStatus =
    | 'PROCESSING'
    | 'SUCCEEDED'
    | 'FAILED'
    | string
    | null

export interface StoryboardAudioTaskVO {
    id: number
    storyboardId?: number
    audioSource?: number
    audioUrl?: string | null
    durationMs?: number | null
    ttsText?: string
    voiceModelId?: number
    timbreCode?: string
    voiceLibraryId?: number | null
    enableLipSync?: number
    status?: string
    errorMessage?: string | null
    syncVideoUrl?: string | null
    lipSyncStatus?: StoryboardLipSyncStatus
    createTime?: string | null
}

export interface StoryboardLipSyncRequest {
    referenceAudioId?: number
    storyboardId: number
    voiceLibraryId?: number
    voiceModelId?: number
    timbreCode?: string
    emotion?: string
    emotionScale?: number
    speechRate?: number
    loudnessRate?: number
    pitch?: number
}

export interface StoryboardLipSyncBatchRequest {
    projectId: number
    episodeId: number
    storyboardIds?: number[]
    voiceLibraryId?: number
    voiceModelId?: number
    timbreCode?: string
    overwrite?: boolean
    emotion?: string
    emotionScale?: number
    speechRate?: number
    loudnessRate?: number
    pitch?: number
}

export interface StoryboardLipSyncBatchAcceptVO {
    taskId: number
    status?: string
    totalCount?: number
}

export type StoryboardLipSyncAcceptVO = StoryboardLipSyncBatchAcceptVO

export interface StoryboardLipSyncBatchResultItem {
    storyboardId: number
    speakerRoles?: string[] | null
    voiceLibraryId?: number | null
    audioRecordId?: number | null
    audioUrl?: string | null
    durationMs?: number | null
    sourceVideoRecordId?: number | null
    lipSyncVideoRecordId?: number | null
    lipSyncVideoUrl?: string | null
    status?: string
    errorMessage?: string | null
}

export interface StoryboardLipSyncBatchResultData {
    totalCount?: number
    successCount?: number
    failCount?: number
    items?: StoryboardLipSyncBatchResultItem[]
}

export interface StoryboardAudioBatchRequest {
    projectId: number
    episodeId: number
    storyboardIds?: number[]
    voiceLibraryId?: number
    voiceModelId?: number
    timbreCode?: string
    overwrite?: boolean
    emotion?: string
    emotionScale?: number
    speechRate?: number
    loudnessRate?: number
    pitch?: number
    resolution?: 'SD' | 'HD' | 'FHD' | '2K' | '4K' | string
}

export interface StoryboardAudioBatchAcceptVO {
    taskId: number
    status?: string
    totalCount?: number
}

export interface StoryboardAudioBatchResultItem {
    storyboardId: number
    speakerRoles?: string[] | null
    voiceLibraryId?: number | null
    audioRecordId?: number | null
    originalVideoRecordId?: number | null
    dubbedVideoRecordId?: number | null
    dubbedVideoUrl?: string | null
    status?: string
    errorMessage?: string | null
}

export interface StoryboardAudioBatchResultData {
    totalCount?: number
    successCount?: number
    failCount?: number
    items?: StoryboardAudioBatchResultItem[]
}

export interface StoryboardGenerateDubbingRequest {
    storyboardId: number
    ttsText: string
    voiceLibraryId?: number
    voiceModelId?: number
    timbreCode?: string
    emotion?: string
    emotionScale?: number
    enableLipSync?: number
    sourceVideoUrl?: string
}

export interface StoryboardDubbingTaskVO {
    id: number
    taskId?: number
    storyboardId?: number
    status?: string
    errorMessage?: string | null
    syncVideoUrl?: string | null
    videoUrl?: string | null
    audioUrl?: string | null
}

export interface VoiceoverParam {
    voiceModelId?: number
    voiceLibraryId?: number
    timbreCode?: string
    ttsTexts?: string[]
    voiceLibraryIds?: Array<number | null>
}

export interface StoryboardComposeRequest {
    storyboardIds: number[]
    voiceover: VoiceoverParam
    resolution?: 'SD' | 'HD' | 'FHD' | '2K' | '4K' | string
    projectId?: number
    episodeId?: number
}

export interface ComposeAcceptResult {
    composeBatchId: string
    audioRecordIds: number[]
    status: string
}

export interface ComposeStatusRequest {
    composeBatchId: string
}

export interface ComposeStatusResult {
    composeBatchId: string
    status: 'VOICING' | 'COMPOSING' | 'SUCCEEDED' | 'FAILED' | string
    audioTotal: number
    audioSucceeded: number
    audioFailed: number
    videoUrl: string | null
    videoDuration: number | null
    errorMessage: string | null
}

export interface EpisodeExportComposeGroup {
    storyboardId: number
    videoUrls: string[]
    videoDurations?: number[]
    audioUrls?: string[]
    audioDurations?: number[]
    subtitle?: string | null
    subtitleCues?: TimedSubtitleCue[] | null
    subtitleSourceMediaFingerprint?: string | null
    bgmUrl?: string | null
}

export interface EpisodeExportRequest {
    episodeEditorId?: number | null
    projectId?: number
    episodeId?: number
    globalBgmUrl?: string
    groups: EpisodeExportComposeGroup[]
    resolution?: 'SD' | 'HD' | 'FHD' | '2K' | '4K' | string
    timelineJson?: string
    forceRecompose?: boolean
}

export interface EpisodeExportResult {
    episodeEditorId: number
    exportTaskId?: string | null
    exportStatus: number
    reused?: boolean
    finalVideoUrl?: string | null
}

export interface EpisodeExportStatusRequest {
    episodeEditorId?: number | null
    projectId?: number
    episodeId?: number
}

export interface EpisodeExportStatusResult {
    episodeEditorId: number
    projectId?: number
    episodeId?: number
    exportStatus: number
    exportProgress?: number | null
    finalVideoUrl?: string | null
    coverUrl?: string | null
    errorMsg?: string | null
    exportTaskId?: string | null
    pendingVideoUrl?: string | null
    needReaudit?: boolean
}

export interface EpisodeTimelineGetRequest {
    episodeEditorId?: number | null
    projectId?: number
    episodeId?: number
    rebuild?: boolean
}

export interface TimelineVideoItem {
    genRecordId?: number | null
    url?: string | null
    durationSeconds?: number
    volume?: number
    muted?: boolean
}

export interface TimelineVoiceItem {
    audioRecordId?: number | null
    url?: string | null
    durationSeconds?: number
    volume?: number
    muted?: boolean
    ttsText?: string | null
    voiceLibraryId?: number | null
    voiceModelId?: number | null
    timbreCode?: string | null
    voiceName?: string | null
    emotion?: string | null
    speed?: number | null
    pitch?: number | null
}

export interface TimedSubtitleCue {
    startSeconds?: number | null
    endSeconds?: number | null
    speaker?: string | null
    text?: string | null
    source?: string | null
}

export interface TimelineSubtitleItem {
    text?: string | null
    fontSize?: number
    fontColor?: string
    fontFamily?: string | null
    position?: string
    show?: boolean
    cues?: TimedSubtitleCue[] | null
    sourceMediaFingerprint?: string | null
    sourceDialogueFingerprint?: string | null
    recognitionStatus?: 'PROCESSING' | 'COMPLETED' | 'TEXT_FALLBACK' | 'FAILED' | string | null
    recognitionProvider?: string | null
    recognitionUpdatedAt?: string | null
    recognitionError?: string | null
}

export interface TimelineBgm {
    url?: string | null
    name?: string | null
    volume?: number
    loop?: boolean
    fade?: boolean
}

export interface TimelineSegment {
    storyboardId?: number | null
    sortOrder?: number
    video: TimelineVideoItem
    voice: TimelineVoiceItem
    subtitle: TimelineSubtitleItem
}

export interface TimelineData {
    version?: number
    resolution?: string
    totalDurationSeconds?: number
    segments: TimelineSegment[]
    bgm: TimelineBgm
    extraJson?: string | null
}

export interface EpisodeTimelineResult {
    episodeEditorId: number
    projectId?: number
    episodeId?: number
    exportStatus?: number
    exportProgress?: number
    finalVideoUrl?: string | null
    errorMsg?: string | null
    timeline: TimelineData
}

export interface EpisodeTimelineSaveRequest {
    episodeEditorId?: number | null
    projectId?: number
    episodeId?: number
    timeline: TimelineData
}

export interface EpisodeSegmentVideosRequest {
    projectId: number
    episodeId: number
}

export interface EpisodeSegmentZipDownloadRequest {
    projectId: number
    episodeId: number
    includeImages?: boolean
    includeVideos?: boolean
    includeAudios?: boolean
    includeSubtitles?: boolean
}

export interface EpisodeFinalVideoDownloadRequest {
    episodeEditorId?: number | null
    projectId?: number
    episodeId?: number
}

export interface ScriptSplitPreviewRequest {
    projectId: number
    scriptText: string
    episodeKeyword?: string | null
    firstEpisodeNo?: number
}

export interface ScriptSplitPreviewItem {
    episodeNo: number
    title: string
    description?: string | null
    charCount?: number | null
}

export interface ScriptSplitPreviewVO {
    firstEpisodeNo?: number
    totalEpisodes: number
    totalCharCount?: number | null
    episodeKeyword?: string | null
    items: ScriptSplitPreviewItem[]
}

export interface ScriptSplitConfirmEpisodeItem {
    episodeId: number
    episodeNo: number
    title: string
    description?: string | null
    scriptId?: number | null
}

export interface ScriptSplitConfirmVO {
    totalEpisodes: number
    episodes: ScriptSplitConfirmEpisodeItem[]
}

export interface EpisodeSegmentVideoItem {
    storyboardId: number
    sortOrder?: number | null
    title?: string | null
    genRecordId?: number | null
    videoUrl?: string | null
    videoDurationSeconds?: number | null
    audioRecordId?: number | null
    audioUrl?: string | null
    audioDurationMs?: number | null
    lipSyncVideoUrl?: string | null
    subtitle?: string | null
    hasDubbing?: boolean
}

export interface EpisodeSegmentVideosResult {
    projectId: number
    episodeId: number
    totalSegments?: number
    videoReadyCount?: number
    dubbedCount?: number
    items: EpisodeSegmentVideoItem[]
}

export interface InviteCodeCheckRequest {
    inviteCode: string
}

export interface InviteCodeCheckVO {
    valid: boolean
    reason?: string | null
    inviterNickName?: string | null
    inviterAvatar?: string | null
}

export interface InviteInfoVO {
    enabled: boolean
    inviteCode?: string
    rebateRatio?: number
    rebateMaxPerOrder?: number
    invitedCount?: number
    totalRebate?: number
}

export interface InviteUsersRequest {
    pageNum?: number
    pageSize?: number
}

export interface InvitedUserVO {
    nickName?: string
    avatar?: string
    totalRebate?: number
    registerTime?: string
}

export interface InviteRebatesRequest {
    pageNum?: number
    pageSize?: number
}

export interface InviteRebateItemVO {
    nickName?: string
    orderCredits?: number
    rebateRatio?: number
    rebateAmount?: number
    status?: 'granted' | 'revoked' | string
    statusName?: string
    createTime?: string
}

export interface PreviewVideoEditorContent {
    timelineJson?: string | null
    exportStatus?: number | null
    exportProgress?: number | null
    errorMsg?: string | null
}

export interface VoicePreviewRequest {
    text: string
    voiceModelId: number
    timbreCode?: string
}

export interface VoicePreviewResult {
    audioUrl?: string | null
    audioBase64?: string | null
    durationMs?: number | null
}

export type AiModelType = 'text' | 'image' | 'video' | 'audio'

export interface UserModelListRequest {
    modelType?: AiModelType
    generateMode?: string
}

export interface UserModelCapability {
    maxReferenceImages?: number
    minReferenceImages?: number
    aspectRatioOptions?: string[]
    defaultAspectRatio?: string
    sizeOptions?: string[]
    defaultSize?: string
    defaultOutputCount?: number
    durationOptions?: number[]
    defaultDurationSeconds?: number
    maxPromptCharacters?: number
    maxPromptCharactersCjk?: number
    supportsAudio?: boolean
    supportsReferenceAudio?: boolean
    maxReferenceAudios?: number
    referenceAudioMinDurationSeconds?: number
    referenceAudioMaxDurationSeconds?: number
    referenceAudioMaxTotalDurationSeconds?: number
    referenceAudioFormats?: string[]
    supportsVideoInput?: boolean
    maxReferenceVideos?: number
    referenceVideoMinDurationSeconds?: number
    referenceVideoMaxDurationSeconds?: number
    referenceVideoMaxTotalDurationSeconds?: number
    referenceVideoFormats?: string[]
    allowedInputs?: string[]
    allowCustomWH?: boolean
    maxOutputPixels?: number | null
    promptOptional?: boolean | null
    providerParameters?: Record<string, Record<string, unknown>> | null
    sceneRules?: Record<string, unknown>
}

export interface UserModelListItem {
    supportsTextInput?: boolean | null
    audio?: import('./audio-model').AudioClientContract | null
    id: number
    modelCode: string
    capabilityCode?: string | null
    modelLogo?: string | null
    availableCapabilities?: Array<{
        audio?: import('./audio-model').AudioClientContract | null
        code: string
        label?: string | null
        generateMode?: string | null
        parameterSchema?: import('./model-parameters').ModelParameter[] | null
        parameterRules?: import('./model-parameters').ModelParameterRule[] | null
        presentation?: Record<string, unknown> | null
        billing?: ModelBillingDetailVO | null
    }>
    parameterSchema?: import('./model-parameters').ModelParameter[] | null
    parameterRules?: import('./model-parameters').ModelParameterRule[] | null
    legacyModelCodes?: string[]
    legacyModelIds?: number[]
    modelName: string
    modelType: AiModelType
    costCredits?: number | null
    isFree?: boolean
    priority?: number | null
    providerName?: string | null
    providerLogo?: string | null
    generateMode?: string | null
    maxOutputCount?: number | null
    defaultOutputCount?: number | null
    supportsAspectRatio?: boolean | null
    supportsSizePreset?: boolean | null
    supportsDuration?: boolean | null
    supportsMultiImageInput?: boolean | null
    defaultAspectRatio?: string | null
    defaultSizeCode?: string | null
    defaultDurationSeconds?: number | null
    sizeOptions?: string[] | null
    capability?: UserModelCapability | null
    billing?: ModelBillingDetailVO | null
}

export interface UserModelListByFuncRequest {
    funcCode?: string
    funcCodes?: string[]
    projectId?: number
    episodeId?: number
}

export interface UserModelListByFuncGroupVO {
    funcCode?: string | null
    defaultModelCode?: string | null
    funcName?: string | null
    modelType?: AiModelType | string | null
    generateMode?: string | null
    models?: UserModelListItem[]
}

export type AssetExtractType = 'character' | 'scene' | 'prop'

export interface UserAssetExtractEstimateRequest {
    projectId: number
    episodeId?: number
    extractTypes?: AssetExtractType[]
}

export interface UserAssetExtractEstimateData {
    projectType?: 'movie' | 'series' | string
    extractTypes?: AssetExtractType[]
    characterTotalChars?: number
    episodeCount?: number
    characterGroupCount?: number
    characterGroupName?: string
    existingCharacterCount?: number
    scenePropTotalChars?: number
    scenePropTypes?: AssetExtractType[]
}

export interface AgentListRequest {
    bizCategoryCodes?: string[]
    projectId?: number
    episodeId?: number
}

export interface AgentInfoVO {
    id?: number
    agentCode?: string
    name?: string
    subTitle?: string
    introduction?: string
    iconUrl?: string | null
    agentIconUrl?: string | null
    modelCode?: string | null
    temperature?: number | null
    topP?: number | null
    maxTokens?: number | null
    bizCategoryCode?: string
    status?: number
}

export interface AgentListGroupVO {
    bizCategoryCode?: string | null
    agents?: AgentInfoVO[]
}

export type ProjectGenConfigSceneCode =
    | 'main_character_extract'
    | 'main_scene_extract'
    | 'main_prop_extract'
    | 'main_character_form'
    | 'main_scene_form'
    | 'main_prop_form'
    | 'main_character_image'
    | 'main_scene_image'
    | 'main_prop_image'
    | 'main_character_card_image'
    | 'main_storyboard_script'
    | 'main_storyboard_stylist'
    | 'main_storyboard_video_prompt'
    | 'main_storyboard_video_prompt_image'
    | 'main_storyboard_video_prompt_grid'
    | 'main_storyboard_image'

export type ProjectGenConfigSource = 'project' | 'default' | 'none'

export interface ProjectGenConfigVO {
    sceneCode: ProjectGenConfigSceneCode | string
    agentCode?: string | null
    agentIconUrl?: string | null
    modelCode?: string | null
    resolution?: string | null
    aspectRatio?: string | null
    source: ProjectGenConfigSource
    mode?: 'economy' | 'performance' | string | null
    availableModels: UserModelListItem[]
    agentPool?: string[]
    agentOptions?: AgentInfoVO[]
    applicable?: boolean
}

export interface ProjectGenConfigQueryRequest {
    projectId: number
    episodeId?: number
}

export interface ProjectGenConfigSaveItem {
    sceneCode: ProjectGenConfigSceneCode | string
    agentCode: string
    modelCode: string
    resolution?: string
    aspectRatio?: string
}

export interface ProjectGenConfigSaveRequest {
    projectId: number
    configs: ProjectGenConfigSaveItem[]
}

export interface ProjectGenConfigSavedItem {
    sceneCode: string
    agentCode: string
    modelCode: string
    resolution?: string | null
    aspectRatio?: string | null
    source: 'project'
}

export interface UserAssetExtractParallelRequest {
    projectId: number
    episodeId?: number
    extractTypes: AssetExtractType[]
    agentCodes: Partial<Record<AssetExtractType, string>> & Record<string, string>
    modelCodes?: Partial<Record<AssetExtractType, string>> & Record<string, string>
    overwrite?: boolean
}

export interface UserAssetExtractCancelRequest {
    taskId: number
}

export interface UserAssetExtractResumeRequest {
    taskId: number
}

export interface UserAssetExtractResumeData {
    taskId: number
    status: string
}

export interface AssetExtractTaskSyncVO {
    taskId?: number
    status?: string
    totalCount?: number
    assets?: unknown | null
    resultData?: string | null
    errorMessage?: string | null
}

export interface UserAssetExtractFormGenerateRequest {
    assetIds: number[]
    agentCode: string
    modelCode?: string
}

export interface UserAssetExtractFormGenerateTaskItem {
    assetId: number
    taskId: number
    status?: string
}

export interface UserAssetExtractFormGenerateFailedAsset {
    assetId: number
    message: string
}

export type UserAssetExtractFormGenerateData = AssetExtractTaskSyncVO & {
    taskIds?: number[]
    tasks?: UserAssetExtractFormGenerateTaskItem[]
    failedAssets?: UserAssetExtractFormGenerateFailedAsset[]
}

export interface UserAssetExtractFormGenerateImageRequest {
    formIds: number[]
    agentCode: string
    modelCode?: string
    resolution?: string
    aspectRatio?: string
}

export interface UserAssetExtractFormGenerateImageTaskItem {
    formId: number
    taskId: number
    status?: string
}

export interface UserAssetExtractFormGenerateImageFailedForm {
    formId: number
    message: string
}

export type UserAssetExtractFormGenerateImageData = AssetExtractTaskSyncVO & {
    taskIds?: number[]
    tasks?: UserAssetExtractFormGenerateImageTaskItem[]
    failedForms?: UserAssetExtractFormGenerateImageFailedForm[]
}

export interface UserAssetExtractFormGenerateCardImageRequest {
    imageIds: number[]
    agentCode: string
    modelCode?: string
    resolution?: string
    aspectRatio?: string
}

export type UserAssetExtractFormGenerateCardImageData = AssetExtractTaskSyncVO

export type UserTaskStatus = 'PENDING' | 'PROCESSING' | 'SUCCEEDED' | 'FAILED' | string

export interface UserTaskRow {
    id: number
    projectId?: number
    episodeId?: number
    userId?: number
    taskType?: string
    status: UserTaskStatus
    inputSnapshot?: string | null
    resultData?: string | null
    errorMessage?: string | null
    totalCount?: number
    modelCode?: string | null
    createTime?: string | null
    updateTime?: string | null
}

export interface UserTaskListRequest {
    projectId?: number
    taskType?: string
    status?: UserTaskStatus
    pageNum?: number
    pageSize?: number
}

export interface PaginatedListResult<T> {
    rows: T[]
    total: number
    pageNum: number
    pageSize: number
    hasMore: boolean
}

export interface UserTaskDetailRequest {
    taskId: number
}

export type VideoOperation =
    | 'ENHANCE'
    | 'REMOVE_SUBTITLE_AUTO'
    | 'REMOVE_SUBTITLE_REGION'
    | 'RESHOOT'
    | 'CONTINUE'
    | 'TRIM'
    | 'CROP'
    | 'DEPTH_CAPTURE'
    | 'SUBJECT_REMOVE'
    | 'SUBJECT_MODIFY'
    | 'SUBJECT_REPLACE'
    | 'SUBJECT_MATTING'
    | 'VOICE_ONLY'
    | 'BACKGROUND_ONLY'

export type VideoAudioOperation =
    | 'SEPARATE_AUDIO_VIDEO'
    | 'EXTRACT_VOCALS'
    | 'EXTRACT_BACKGROUND_AUDIO'

export interface VideoAudioOperationRequest {
    nodeId: string
    targetNodeIds: {
        videoNodeId: string
        audioNodeId: string
    }
    sourceVideoUrl: string
    operation: VideoAudioOperation
    projectId?: number
    episodeId?: number
    storyboardId?: number
    sourceRecordId?: number
}

export interface VideoAudioOperationData {
    taskId?: number
    videoUrl?: string
    audioUrl?: string
    videoRecordId?: number
    audioRecordId?: number
    data?: unknown
}

export interface VideoOperationRequest {
    nodeId: string
    targetNodeId: string
    sourceVideoUrl: string
    operation: VideoOperation
    modelCode?: string
    projectId?: number
    episodeId?: number
    storyboardId?: number
    sourceRecordId?: number
    parameters: {
        resolution?: '1080' | '2K' | '4K' | '480' | '720'
        interpolationMode?: 'none' | 'high_quality'
        frameRate?: number
        slowMotionFactor?: number
        regions?: Array<{ x: number; y: number; width: number; height: number }>
        clipRange?: { startSeconds: number; endSeconds: number }
        cropRect?: { x: number; y: number; width: number; height: number }
        prompt?: string
        subjectEdits?: import('./video-subject').VideoSubjectMark[]
    }
}

export interface VideoOperationData {
    taskId?: number
    videoUrl?: string
    fileUrl?: string
    outputUrl?: string
    recordId?: number
    data?: unknown
}

export interface UserTaskCancelRequest {
    taskId: number | string
    taskSource?: 'EXTRACT' | 'MEDIA'
}

export interface UserTaskCancelBatchRequest {
    taskIds: Array<number | string>
    taskSource?: 'EXTRACT' | 'MEDIA'
}

export interface UserTaskCancelBatchData {
    cancelCount: number
    alreadyCancelledCount?: number
    runningCount?: number
    finishedCount?: number
    rejectedCount?: number
    items?: Array<{
        taskId: string;
        status: 'CANCELLED' | 'ALREADY_CANCELLED' | 'IN_PROGRESS' | 'FINISHED' | 'REJECTED';
        message?: string
    }>
}

export interface TaskEtaData {
    phase?: string
    displayProgress?: number
    progressSource?: string
    remainingSecondsP50?: number
    remainingSecondsP90?: number
    estimatedStartAt?: number
    estimatedFinishAtP50?: number
    estimatedFinishAtP90?: number
    confidence?: string
    sampleCount?: number
    calculatedAt?: number
    totalCount?: number
    completedCount?: number
    runningCount?: number
    queuedCount?: number
    delayed?: boolean
    predictionVersion?: string
    waitReasonCode?: string
}

export interface UserTaskDetailData {
    taskId: number
    projectId?: number
    episodeId?: number
    taskType?: string
    status: UserTaskStatus
    inputSnapshot?: string | null
    resultData?: string | null
    errorMessage?: string | null
    totalCount?: number
    modelCode?: string | null
    queuePosition?: number | null
    createTime?: string | null
    updateTime?: string | null
    eta?: TaskEtaData
}

export interface OfficialPromptCategoryItem {
    categoryCode: string
    categoryName: string
    itemCount?: number
    sortOrder?: number
}

export interface OfficialPromptItemListRequest {
    categoryCode?: string
    categoryCodes?: string[]
    keyword?: string
    pageNum?: number
    pageSize?: number
}

export interface OfficialPromptItem {
    id: number
    categoryCode: string
    categoryName?: string
    itemName?: string
    promptText?: string
    promptTextEn?: string
    coverUrl?: string
    sortOrder?: number
    remark?: string
}

export interface OfficialPromptItemDetailRequest {
    id: number
}

export interface EnumDictListRequest {
    enumTypes: string[]
}

export interface EnumDictListItem {
    value: string
    desc: string
}

export interface EnumDictGroup {
    enumType: string
    items: EnumDictListItem[]
}

export interface UserAssetExtractFormGenerateMultiViewImageRequest {
    formId: number
    imageUrl: string
    anglePrompt: string
    modelCode: string
    aspectRatio?: string
}

export interface UserAssetExtractFormGenerateMultiViewImageData {
    taskId: number
    status: string
}

export interface UserAssetExtractStoryboardGenerateMultiViewGridImageRequest {
    formId: number
    imageUrl: string
    angles: string[]
    modelCode: string
    aspectRatio?: string
}

export interface UserAssetExtractStoryboardGenerateMultiViewGridImageData {
    taskId: number
    status: string
}

export interface UserStoryboardGenerateMultiViewGridImageRequest {
    storyboardId: number
    imageUrl: string
    angles: string[]
    modelCode: string
    aspectRatio?: string
}

export interface UserStoryboardGenerateMultiViewGridImageData {
    taskId: number
    status: string
}

export interface StoryboardMultiViewGridCompleteData {
    storyboardId?: number
    recordId?: number
    imageUrl?: string
    genType?: string
    anglesCount?: number
    aspectRatio?: string
}

export type FormCreationImageGenMode = 'edit' | 'chat'

export interface UserAssetExtractFormGenerateCreationImageRequest {
    formId: number
    genMode: FormCreationImageGenMode
    referenceImages?: string[]
    prompt: string
    modelCode: string
    aspectRatio: string
    size: string
    imageCount: number
}

export interface UserAssetExtractFormGenerateCreationImageData {
    taskId: number
    status: string
}

export type UserAssetExtractFormGenerateEditImageRequest =
    UserAssetExtractFormGenerateCreationImageRequest

export type UserAssetExtractFormGenerateEditImageData =
    UserAssetExtractFormGenerateCreationImageData

export interface EditImageCompleteData {
    formId?: number
    storyboardId?: number
    imageCount?: number
    imageIds?: number[]
    recordIds?: number[]
    items?: Array<{ imageId: number; imageUrl: string; recordId?: number }>
    aspectRatio?: string
    size?: string
    failCount?: number
    failedItems?: Array<{ index: number; message: string }>
}

export interface UserStoryboardGenerateEditImageRequest {
    storyboardId: number
    referenceImage: string
    prompt: string
    modelCode: string
    aspectRatio: string
    size: string
    imageCount: number
}

export interface UserStoryboardGenerateEditImageData {
    taskId: number
    status: string
}

export interface UserStoryboardGenerateUpscaleRequest {
    genRecordId: number
    modelCode: string
    resolution?: string
}

export interface UserStoryboardGenerateUpscaleData {
    taskId: number
    status: string
}

export interface StoryboardUpscaleCompleteData {
    genRecordId?: number
    recordId?: number
    imageUrl?: string
    imageId?: number
}

export interface UserPromptGetDataRequest {
    category?: string
    officialOnly?: boolean
    status?: string
}

export interface PromptLibItem {
    id: number
    promptType: string
    promptName?: string
    promptContent?: string
    coverUrl?: string
    sortOrder?: number
    status?: string
}

export interface PromptEnumItem {
    enumType: string
    value: string
    desc: string
    category?: string
}

export interface UserPromptGetDataData {
    promptLibList?: PromptLibItem[]
    enumList?: PromptEnumItem[]
}

export interface VoiceTagItem {
    tagCode: string
    tagName: string
}

export interface VoiceEnumItem {
    code: string
    name: string
}

export interface VoiceTagBundleData {
    characterTypes?: VoiceTagItem[]
    voiceStyles?: VoiceTagItem[]
    toneTags?: VoiceTagItem[]
    emotionTags?: VoiceTagItem[]
    enums?: Record<string, VoiceEnumItem[]>
}

export type OnboardingTourStatusApi = 'completed' | 'skipped' | 'in_progress'

export interface OnboardingTourProgressRow {
    tourId: string
    status: OnboardingTourStatusApi
    tourVersion: number
    lastStepId?: string | null
    updatedAt: string
}

export interface OnboardingProgressData {
    schemaVersion: number
    globalDismissed: boolean
    updatedAt: string
    tours: OnboardingTourProgressRow[]
}

export interface OnboardingProgressReportBody {
    tourId: string
    status: OnboardingTourStatusApi
    tourVersion: number
    lastStepId?: string | null
    clientUpdatedAt: string
}

export interface OnboardingProgressSyncBody {
    tours: OnboardingProgressReportBody[]
}

export interface OnboardingProgressDismissBody {
    dismissed: boolean
}

export interface OnboardingProgressReportResult {
    success: boolean
    applied?: boolean
}

export type HomeBannerType = 'image' | 'video' | 'gif'
export type HomeBannerLinkType = 'none' | 'external' | 'internal'

export interface HomeBannerListRequest {
    pageNum?: number
    pageSize?: number
}

export interface HomeBannerVO {
    id: number | string
    title: string
    summary?: string | null
    bannerType: HomeBannerType | string
    coverUrl?: string | null
    resourceUrl: string
    linkType: HomeBannerLinkType | string
    linkUrl?: string | null
    sortOrder?: number
}

export interface PublicBillingDetailRequest {
    modelType?: AiModelType | string
    modelName?: string
}

export interface BillingColumnVO {
    key: string
    label: string
    unit?: string | null
    type?: 'number' | 'text' | string
}

export interface BillingRuleItemVO {
    skuCode?: string | null
    skuName?: string | null
    meterType?: string | null
    meterTypeName?: string | null
    matchConditions?: Record<string, unknown> | null
    unit?: string | null
    unitName?: string | null
    estimated?: boolean | null
    resolution?: string | null
    generateMode?: string | null
    durationMin?: number | null
    durationMax?: number | null
    inputTokensMin?: number | null
    inputTokensMax?: number | null
    referenceImageCountMin?: number | null
    referenceImageCountMax?: number | null
    inputVideoCountMin?: number | null
    inputVideoCountMax?: number | null
    audioMode?: string | null
    unitPrice?: number | null
    pricePerSecond?: number | null
    packagePrice?: number | null
    inputPricePerMillion?: number | null
    outputPricePerMillion?: number | null
    inputImagePrice?: number | null
    inputImageFreeCount?: number | null
    inputVideoPricePerSecond?: number | null
}

export interface BillingInputPricingVO {
    imageSupported?: boolean | null
    imageUnitPrice?: number | null
    imageFreeCount?: number | null
    imageMaxCount?: number | null
    videoSupported?: boolean | null
    videoUnitPrice?: number | null
    videoMaxSeconds?: number | null
    videoMaxCount?: number | null
}

export interface ModelBillingDetailVO {
    id: number
    modelCode: string
    modelName: string
    providerName?: string | null
    providerLogo?: string | null
    modelType?: string | null
    modelTypeName?: string | null
    generateMode?: string | null
    billingMode?: string | null
    isFree?: boolean
    meterType?: string | null
    meterTypeName?: string | null
    billingDesc?: string | null
    creditUnit?: string | null
    columns: BillingColumnVO[]
    rules: BillingRuleItemVO[]
    inputPricing?: BillingInputPricingVO | null
}

export interface PublicBillingDetailData {
    creditUnit: string
    llm: ModelBillingDetailVO[]
    image: ModelBillingDetailVO[]
    video: ModelBillingDetailVO[]
    voice: ModelBillingDetailVO[]
}

export type BillingQuoteKnownType =
    | 'MEDIA_IMAGE'
    | 'MEDIA_IMAGE_PRICING'
    | 'MEDIA_VIDEO'
    | 'MEDIA_TEXT'
    | 'MEDIA_AUDIO'
    | 'ASSET_EXTRACT'
    | 'FORM_IMAGE'
    | 'FORM_GENERATE'
    | 'FORM_CARD_IMAGE'
    | 'FORM_IMAGE_UPSCALE'
    | 'FORM_EDIT_CHAT_IMAGE'
    | 'FORM_MULTI_VIEW_IMAGE'
    | 'STORYBOARD_SCRIPT'
    | 'STORYBOARD_IMAGE'
    | 'STORYBOARD_IMAGE_PROMPT'
    | 'STORYBOARD_IMAGE_WITH_PROMPT'
    | 'STORYBOARD_EDIT_IMAGE'
    | 'STORYBOARD_IMAGE_UPSCALE'
    | 'STORYBOARD_MULTI_VIEW_IMAGE'
    | 'STORYBOARD_MULTI_GRID_IMAGE'
    | 'STORYBOARD_VIDEO'
    | 'STORYBOARD_VIDEO_IMAGE'
    | 'STORYBOARD_VIDEO_GRID'
    | 'STORYBOARD_VIDEO_EDGE'
    | 'STORYBOARD_VIDEO_PROMPT'
    | 'STORYBOARD_VIDEO_PROMPT_IMAGE'
    | 'STORYBOARD_VIDEO_PROMPT_GRID'
    | 'STORYBOARD_VIDEO_WITH_PROMPT'
    | 'STORYBOARD_AUDIO'
    | 'STORYBOARD_AUDIO_BATCH'
    | 'STORYBOARD_LIP_SYNC'
    | 'STORYBOARD_LIP_SYNC_BATCH'
    | 'TASK_RESUME'

export type BillingQuoteType = BillingQuoteKnownType | (string & {})

export interface BillingQuoteRequest {
    quoteType: BillingQuoteType
    payload: Record<string, unknown>
    quantity?: number
}

export interface BillingQuoteVO {
    quoteType?: string | null
    modelCode?: string | null
    isFree?: boolean | null
    matched?: boolean | null
    skuCode?: string | null
    skuName?: string | null
    meterType?: string | null
    unit?: string | null
    unitName?: string | null
    matchConditions?: Record<string, unknown> | null
    quantity?: number | null
    amount?: number | null
    preHoldAmount?: number | null
    determined?: boolean | null
    estimated?: boolean | null
    displayText?: string | null
    items?: BillingQuoteVO[] | null
}

export type BillingQuoteWire = Omit<BillingQuoteVO, 'amount' | 'preHoldAmount' | 'items'> & {
    amount?: string | number | null
    preHoldAmount?: string | number | null
    items?: BillingQuoteWire[] | null
}

export interface UserNoticeListItem {
    id: string | number
    title: string
    description?: string | null
    imageUrl?: string | null
    isVideo?: boolean
    videoUrl?: string | null
    noticeType: 'system' | 'activity' | 'update'
    isTop?: boolean
    publishTime?: string | null
}

export interface UserNoticeDetail extends UserNoticeListItem {
    content?: string | null
}

export interface UserFaqListRequest {
    pageNum?: number
    pageSize?: number
    category?: string
    keyword?: string
}

export interface UserFaqListItem {
    id: number
    title: string
    category?: string | null
    sortOrder?: number
    viewCount?: number
    publishTime?: string | null
}

export interface UserFaqDetailRequest {
    id: number
}

export interface UserFaqDetail {
    id: number
    title: string
    category?: string | null
    content?: string | null
    viewCount?: number
    publishTime?: string | null
}
