export const DEFAULT_NINE_GRID_ANGLE_PROMPTS: readonly string[] = [
  '正面平视，半身近景，居中构图',
  '左侧 30°，半身近景',
  '右侧 30°，半身近景',
  '正面平视，全身远景',
  '正面平视，特写头部',
  '俯视 45°，半身',
  '仰视 30°，半身',
  '背面平视，全身',
  '侧面 90°，全身'
] as const

export const NINE_GRID_CELL_LABELS = [
  '格1',
  '格2',
  '格3',
  '格4',
  '格5',
  '格6',
  '格7',
  '格8',
  '格9'
] as const

export function createDefaultNineGridAngles(): string[] {
  return [...DEFAULT_NINE_GRID_ANGLE_PROMPTS]
}

export const NINE_GRID_SPHERE_CAMERA_POSITIONS: ReadonlyArray<{
  yaw: number
  pitch: number
}> = [
  { yaw: 38, pitch: 32 },
  { yaw: -38, pitch: 32 },
  { yaw: 55, pitch: 14 },
  { yaw: -55, pitch: 14 },
  { yaw: 88, pitch: 0 },
  { yaw: -88, pitch: 0 },
  { yaw: 36, pitch: -34 },
  { yaw: 0, pitch: -38 },
  { yaw: -36, pitch: -34 }
]
