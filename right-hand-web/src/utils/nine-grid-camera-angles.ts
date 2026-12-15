import {translate} from '@/locales'

const NINE_GRID_ANGLE_KEYS = [
    'components.supporting.utils.nine.grid.camera.angles.3cfe5d3a',
    'components.supporting.utils.nine.grid.camera.angles.837934f9',
    'components.supporting.utils.nine.grid.camera.angles.045523c8',
    'components.supporting.utils.nine.grid.camera.angles.52010efc',
    'components.supporting.utils.nine.grid.camera.angles.ae17587d',
    'components.supporting.utils.nine.grid.camera.angles.e563b5b6',
    'components.supporting.utils.nine.grid.camera.angles.f4db0a0f',
    'components.supporting.utils.nine.grid.camera.angles.2110889a',
    'components.supporting.utils.nine.grid.camera.angles.65095f61'
] as const
const NINE_GRID_CELL_KEY = 'components.supporting.utils.nine.grid.camera.angles.dab1e518'

export const DEFAULT_NINE_GRID_ANGLE_PROMPTS: readonly string[] = new Proxy(
    [] as readonly string[],
    {
        get(_target, property) {
            const values = createDefaultNineGridAngles()
            const value = Reflect.get(values, property)
            return typeof value === 'function' ? value.bind(values) : value
        }
    }
)

export const NINE_GRID_CELL_LABELS: readonly string[] = new Proxy([] as readonly string[], {
    get(_target, property) {
        const values = createDefaultNineGridAngles().map((_, index) =>
            translate(NINE_GRID_CELL_KEY, {p0: index + 1})
        )
        const value = Reflect.get(values, property)
        return typeof value === 'function' ? value.bind(values) : value
    }
})

export function createDefaultNineGridAngles(): string[] {
    return NINE_GRID_ANGLE_KEYS.map((key) => translate(key))
}

export const NINE_GRID_SPHERE_CAMERA_POSITIONS: ReadonlyArray<{
    yaw: number
    pitch: number
}> = [
    {yaw: 38, pitch: 32},
    {yaw: -38, pitch: 32},
    {yaw: 55, pitch: 14},
    {yaw: -55, pitch: 14},
    {yaw: 88, pitch: 0},
    {yaw: -88, pitch: 0},
    {yaw: 36, pitch: -34},
    {yaw: 0, pitch: -38},
    {yaw: -36, pitch: -34}
]
