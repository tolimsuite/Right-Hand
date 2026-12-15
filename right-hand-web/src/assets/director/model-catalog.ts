import {translate} from '@/locales'
import bedSingleUrl from './props/furniture/bed-single.glb?url'
import bookshelfUrl from './props/furniture/bookshelf.glb?url'
import chairUrl from './props/furniture/chair.glb?url'
import coffeeTableUrl from './props/furniture/coffee-table.glb?url'
import couchUrl from './props/furniture/couch.glb?url'
import squareTableUrl from './props/furniture/square-table.glb?url'
import pottedPlantUrl from './props/decor/potted-plant.glb?url'
import vaseUrl from './props/decor/vase.glb?url'
import floorLampUrl from './props/lighting/floor-lamp.glb?url'
import tableLampUrl from './props/lighting/table-lamp.glb?url'

export const DIRECTOR_BUILTIN_MODEL_ASSETS = [
    {
        id: 'bed-single',
        nameKey: 'components.supporting.assets.director.model.catalog.d35a5473',
        categoryKey: 'components.supporting.assets.director.model.catalog.ac917d53',
        get name() {
            return translate(this.nameKey)
        },
        get category() {
            return translate(this.categoryKey)
        },
        file: 'props/furniture/bed-single.glb',
        url: bedSingleUrl
    },
    {
        id: 'bookshelf',
        nameKey: 'components.supporting.assets.director.model.catalog.5c1d2bb4',
        categoryKey: 'components.supporting.assets.director.model.catalog.ac917d53',
        get name() {
            return translate(this.nameKey)
        },
        get category() {
            return translate(this.categoryKey)
        },
        file: 'props/furniture/bookshelf.glb',
        url: bookshelfUrl
    },
    {
        id: 'chair',
        nameKey: 'components.supporting.assets.director.model.catalog.aa149ce8',
        categoryKey: 'components.supporting.assets.director.model.catalog.ac917d53',
        get name() {
            return translate(this.nameKey)
        },
        get category() {
            return translate(this.categoryKey)
        },
        file: 'props/furniture/chair.glb',
        url: chairUrl
    },
    {
        id: 'coffee-table',
        nameKey: 'components.supporting.assets.director.model.catalog.4dbf2107',
        categoryKey: 'components.supporting.assets.director.model.catalog.ac917d53',
        get name() {
            return translate(this.nameKey)
        },
        get category() {
            return translate(this.categoryKey)
        },
        file: 'props/furniture/coffee-table.glb',
        url: coffeeTableUrl
    },
    {
        id: 'couch',
        nameKey: 'components.supporting.assets.director.model.catalog.2125b6b4',
        categoryKey: 'components.supporting.assets.director.model.catalog.ac917d53',
        get name() {
            return translate(this.nameKey)
        },
        get category() {
            return translate(this.categoryKey)
        },
        file: 'props/furniture/couch.glb',
        url: couchUrl
    },
    {
        id: 'square-table',
        nameKey: 'components.supporting.assets.director.model.catalog.e821c0e4',
        categoryKey: 'components.supporting.assets.director.model.catalog.ac917d53',
        get name() {
            return translate(this.nameKey)
        },
        get category() {
            return translate(this.categoryKey)
        },
        file: 'props/furniture/square-table.glb',
        url: squareTableUrl
    },
    {
        id: 'potted-plant',
        nameKey: 'components.supporting.assets.director.model.catalog.6f0dd207',
        categoryKey: 'components.supporting.assets.director.model.catalog.e22f160d',
        get name() {
            return translate(this.nameKey)
        },
        get category() {
            return translate(this.categoryKey)
        },
        file: 'props/decor/potted-plant.glb',
        url: pottedPlantUrl
    },
    {
        id: 'vase',
        nameKey: 'components.supporting.assets.director.model.catalog.086bc1bf',
        categoryKey: 'components.supporting.assets.director.model.catalog.e22f160d',
        get name() {
            return translate(this.nameKey)
        },
        get category() {
            return translate(this.categoryKey)
        },
        file: 'props/decor/vase.glb',
        url: vaseUrl
    },
    {
        id: 'floor-lamp',
        nameKey: 'components.supporting.assets.director.model.catalog.6c3e34dc',
        categoryKey: 'components.supporting.assets.director.model.catalog.f95a9bce',
        get name() {
            return translate(this.nameKey)
        },
        get category() {
            return translate(this.categoryKey)
        },
        file: 'props/lighting/floor-lamp.glb',
        url: floorLampUrl
    },
    {
        id: 'table-lamp',
        nameKey: 'components.supporting.assets.director.model.catalog.e437bde9',
        categoryKey: 'components.supporting.assets.director.model.catalog.f95a9bce',
        get name() {
            return translate(this.nameKey)
        },
        get category() {
            return translate(this.categoryKey)
        },
        file: 'props/lighting/table-lamp.glb',
        url: tableLampUrl
    }
] as const
