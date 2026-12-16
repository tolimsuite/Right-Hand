import type {DirectorCameraBodyId, DirectorLensSeriesId, DirectorLensSpec, DirectorSensorFormat} from '@/types'
import {translate as translateGlobal} from '@/locales'

export interface DirectorCameraBodyOption {
    id: DirectorCameraBodyId
    labelKey: string
    summaryKey: string
    nativeIsoKey?: string
    label: string
    summary: string
    maxResolution: string
    frameRate: string
    nativeIso: string
    mount: string
    sensorFormats: DirectorSensorFormat[]
    defaultSensorFormat: DirectorSensorFormat
}

export interface DirectorLensSeriesOption {
    id: DirectorLensSeriesId
    labelKey: string
    summaryKey: string
    label: string
    summary: string
    lensType: DirectorLensSpec['lensType']
    focalLengths: number[]
    apertures: number[]
    defaultFocalLength: number
    defaultAperture: number
}

function withLocalizedFields<T extends object, K extends keyof T>(base: Omit<T, K>, keys: Record<K, string>): T {
    const result = {...base} as T
    for (const [field, key] of Object.entries(keys)) {
        Object.defineProperty(result, field, {
            enumerable: true,
            configurable: true,
            get: () => translateGlobal(String(key))
        })
    }
    return result
}

export const DIRECTOR_CAMERA_BODIES: DirectorCameraBodyOption[] = [
    withLocalizedFields<DirectorCameraBodyOption, 'label' | 'summary' | 'nativeIso'>(
        {
            id: 'virtual-production',
            labelKey: 'components.studio.director.director.camera.catalog.9723baa5',
            summaryKey: 'components.studio.director.director.camera.catalog.59b98966',
            nativeIsoKey: 'components.studio.director.director.camera.catalog.2184ea66',
            maxResolution: '8K Open Gate',
            frameRate: '4K 120fps',
            mount: 'PL / LPL',
            sensorFormats: ['full-frame', 'super-35'],
            defaultSensorFormat: 'full-frame'
        },
        {
            label: 'components.studio.director.director.camera.catalog.9723baa5',
            summary: 'components.studio.director.director.camera.catalog.59b98966',
            nativeIso: 'components.studio.director.director.camera.catalog.2184ea66'
        }
    ),
    withLocalizedFields<DirectorCameraBodyOption, 'label' | 'summary' | 'nativeIso'>(
        {
            id: 'lightweight-handheld',
            labelKey: 'components.studio.director.director.camera.catalog.703697c6',
            summaryKey: 'components.studio.director.director.camera.catalog.83991227',
            nativeIsoKey: 'components.studio.director.director.camera.catalog.00093e56',
            maxResolution: '6K Open Gate',
            frameRate: '4K 120fps',
            mount: 'E / RF',
            sensorFormats: ['super-35', 'aps-c'],
            defaultSensorFormat: 'super-35'
        },
        {
            label: 'components.studio.director.director.camera.catalog.703697c6',
            summary: 'components.studio.director.director.camera.catalog.83991227',
            nativeIso: 'components.studio.director.director.camera.catalog.00093e56'
        }
    ),
    withLocalizedFields<DirectorCameraBodyOption, 'label' | 'summary' | 'nativeIso'>(
        {
            id: 'digital-cinema',
            labelKey: 'components.studio.director.director.camera.catalog.b5a0f855',
            summaryKey: 'components.studio.director.director.camera.catalog.a6ed8ac0',
            nativeIsoKey: 'components.studio.director.director.camera.catalog.2184ea66',
            maxResolution: '6K DCI',
            frameRate: '4K 120fps',
            mount: 'PL',
            sensorFormats: ['super-35', 'full-frame'],
            defaultSensorFormat: 'full-frame'
        },
        {
            label: 'components.studio.director.director.camera.catalog.b5a0f855',
            summary: 'components.studio.director.director.camera.catalog.a6ed8ac0',
            nativeIso: 'components.studio.director.director.camera.catalog.2184ea66'
        }
    )
]

export const DIRECTOR_LENS_SERIES: DirectorLensSeriesOption[] = [
    withLocalizedFields<DirectorLensSeriesOption, 'label' | 'summary'>(
        {
            id: 'cine-prime',
            labelKey: 'components.studio.director.director.camera.catalog.982a9bc4',
            summaryKey: 'components.studio.director.director.camera.catalog.92a01798',
            lensType: 'prime',
            focalLengths: [18, 24, 28, 35, 50, 65, 85, 100, 135],
            apertures: [1.4, 2, 2.8, 4, 5.6, 8, 11, 16],
            defaultFocalLength: 50,
            defaultAperture: 2.8
        },
        {
            label: 'components.studio.director.director.camera.catalog.982a9bc4',
            summary: 'components.studio.director.director.camera.catalog.92a01798'
        }
    ),
    withLocalizedFields<DirectorLensSeriesOption, 'label' | 'summary'>(
        {
            id: 'cine-zoom',
            labelKey: 'components.studio.director.director.camera.catalog.c985dfd4',
            summaryKey: 'components.studio.director.director.camera.catalog.8c1a31a4',
            lensType: 'zoom',
            focalLengths: [18, 24, 28, 35, 50, 70, 85, 100, 135, 200],
            apertures: [2.8, 4, 5.6, 8, 11, 16],
            defaultFocalLength: 50,
            defaultAperture: 2.8
        },
        {
            label: 'components.studio.director.director.camera.catalog.c985dfd4',
            summary: 'components.studio.director.director.camera.catalog.8c1a31a4'
        }
    ),
    withLocalizedFields<DirectorLensSeriesOption, 'label' | 'summary'>(
        {
            id: 'anamorphic-prime',
            labelKey: 'components.studio.director.director.camera.catalog.3a8c6080',
            summaryKey: 'components.studio.director.director.camera.catalog.2aee5a7e',
            lensType: 'prime',
            focalLengths: [32, 40, 50, 75, 100, 135],
            apertures: [2, 2.8, 4, 5.6, 8, 11],
            defaultFocalLength: 50,
            defaultAperture: 2.8
        },
        {
            label: 'components.studio.director.director.camera.catalog.3a8c6080',
            summary: 'components.studio.director.director.camera.catalog.2aee5a7e'
        }
    ),
    withLocalizedFields<DirectorLensSeriesOption, 'label' | 'summary'>(
        {
            id: 'documentary-zoom',
            labelKey: 'components.studio.director.director.camera.catalog.78fcae9d',
            summaryKey: 'components.studio.director.director.camera.catalog.97659191',
            lensType: 'zoom',
            focalLengths: [18, 24, 35, 50, 70, 105, 135],
            apertures: [2.8, 4, 5.6, 8, 11, 16],
            defaultFocalLength: 35,
            defaultAperture: 4
        },
        {
            label: 'components.studio.director.director.camera.catalog.78fcae9d',
            summary: 'components.studio.director.director.camera.catalog.97659191'
        }
    )
]

export const DIRECTOR_SENSOR_FORMATS: Array<{
    id: DirectorSensorFormat
    labelKey?: string
    summaryKey: string
    label: string
    sensorWidthMm: number
    summary: string
}> = [
    withLocalizedFields<
        {
            id: DirectorSensorFormat
            labelKey?: string
            summaryKey: string
            label: string
            sensorWidthMm: number
            summary: string
        },
        'label' | 'summary'
    >(
        {
            id: 'full-frame',
            labelKey: 'components.studio.director.director.camera.catalog.10c4ca24',
            summaryKey: 'components.studio.director.director.camera.catalog.88fac489',
            sensorWidthMm: 36
        },
        {
            label: 'components.studio.director.director.camera.catalog.10c4ca24',
            summary: 'components.studio.director.director.camera.catalog.88fac489'
        }
    ),
    withLocalizedFields<
        {
            id: DirectorSensorFormat
            labelKey?: string
            summaryKey: string
            label: string
            sensorWidthMm: number
            summary: string
        },
        'summary'
    >(
        {
            id: 'super-35',
            label: 'Super 35',
            summaryKey: 'components.studio.director.director.camera.catalog.64e7423d',
            sensorWidthMm: 24.89
        },
        {
            summary: 'components.studio.director.director.camera.catalog.64e7423d'
        }
    ),
    withLocalizedFields<
        {
            id: DirectorSensorFormat
            labelKey?: string
            summaryKey: string
            label: string
            sensorWidthMm: number
            summary: string
        },
        'summary'
    >(
        {
            id: 'aps-c',
            label: 'APS-C',
            summaryKey: 'components.studio.director.director.camera.catalog.1859f94d',
            sensorWidthMm: 23.6
        },
        {
            summary: 'components.studio.director.director.camera.catalog.1859f94d'
        }
    )
]

export const DEFAULT_DIRECTOR_LENS_SPEC: DirectorLensSpec = {
    cameraBody: 'digital-cinema',
    lensSeries: 'cine-prime',
    bodyName: 'full-frame',
    lensType: 'prime',
    focalLengthMm: 50,
    apertureF: 2.8,
    sensorWidthMm: 36
}

export function findDirectorCameraBody(id: DirectorCameraBodyId | undefined): DirectorCameraBodyOption {
    return DIRECTOR_CAMERA_BODIES.find((item) => item.id === id) ?? DIRECTOR_CAMERA_BODIES[2]
}

export function findDirectorLensSeries(id: DirectorLensSeriesId | undefined): DirectorLensSeriesOption {
    return DIRECTOR_LENS_SERIES.find((item) => item.id === id) ?? DIRECTOR_LENS_SERIES[0]
}

export function findDirectorSensorFormat(id: DirectorSensorFormat): (typeof DIRECTOR_SENSOR_FORMATS)[number] {
    return DIRECTOR_SENSOR_FORMATS.find((item) => item.id === id) ?? DIRECTOR_SENSOR_FORMATS[1]
}

export function normalizeDirectorLensSpec(input?: Partial<DirectorLensSpec>): DirectorLensSpec {
    const inferredBody = input?.cameraBody ?? (input?.bodyName === 'aps-c' ? 'lightweight-handheld' : 'digital-cinema')
    const cameraBody = findDirectorCameraBody(inferredBody)
    const inferredSeries = input?.lensSeries ?? (input?.lensType === 'zoom' ? 'cine-zoom' : 'cine-prime')
    const lensSeries = findDirectorLensSeries(inferredSeries)
    const requestedFormat = input?.bodyName
    const bodyName =
        requestedFormat && cameraBody.sensorFormats.includes(requestedFormat)
            ? requestedFormat
            : cameraBody.defaultSensorFormat
    const sensor = findDirectorSensorFormat(bodyName)
    return {
        cameraBody: cameraBody.id,
        lensSeries: lensSeries.id,
        bodyName,
        lensType: lensSeries.lensType,
        focalLengthMm: clampNumber(input?.focalLengthMm, 8, 1000, lensSeries.defaultFocalLength),
        apertureF: clampNumber(input?.apertureF, 0.7, 32, lensSeries.defaultAperture),
        sensorWidthMm: sensor.sensorWidthMm
    }
}

export function changeDirectorCameraBody(spec: DirectorLensSpec, id: DirectorCameraBodyId): DirectorLensSpec {
    const body = findDirectorCameraBody(id)
    const format = body.sensorFormats.includes(spec.bodyName) ? spec.bodyName : body.defaultSensorFormat
    return normalizeDirectorLensSpec({...spec, cameraBody: id, bodyName: format})
}

export function changeDirectorLensSeries(spec: DirectorLensSpec, id: DirectorLensSeriesId): DirectorLensSpec {
    const series = findDirectorLensSeries(id)
    return normalizeDirectorLensSpec({
        ...spec,
        lensSeries: id,
        lensType: series.lensType,
        focalLengthMm: series.focalLengths.includes(spec.focalLengthMm)
            ? spec.focalLengthMm
            : series.defaultFocalLength,
        apertureF: series.apertures.includes(spec.apertureF ?? 0) ? spec.apertureF : series.defaultAperture
    })
}

export function changeDirectorSensorFormat(spec: DirectorLensSpec, id: DirectorSensorFormat): DirectorLensSpec {
    return normalizeDirectorLensSpec({...spec, bodyName: id, sensorWidthMm: findDirectorSensorFormat(id).sensorWidthMm})
}

function clampNumber(value: number | undefined, min: number, max: number, fallback: number): number {
    if (!Number.isFinite(value)) return fallback
    return Math.min(max, Math.max(min, Number(value)))
}
