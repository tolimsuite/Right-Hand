export function isStudioLocalDemoEnabled(): boolean {
  return process.env.NEXT_PUBLIC_STUDIO_DEMO_MODE === 'true'
}

export const STUDIO_LOCAL_DEMO_UNAVAILABLE_MESSAGE =
  '当前生成能力尚未接入真实服务；画布编辑、分组、连线和参数配置仍可正常使用'
