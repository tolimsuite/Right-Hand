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
  { id: 'bed-single', name: '单人床', category: '家具', file: 'props/furniture/bed-single.glb', url: bedSingleUrl },
  { id: 'bookshelf', name: '书架', category: '家具', file: 'props/furniture/bookshelf.glb', url: bookshelfUrl },
  { id: 'chair', name: '椅子', category: '家具', file: 'props/furniture/chair.glb', url: chairUrl },
  { id: 'coffee-table', name: '茶几', category: '家具', file: 'props/furniture/coffee-table.glb', url: coffeeTableUrl },
  { id: 'couch', name: '沙发', category: '家具', file: 'props/furniture/couch.glb', url: couchUrl },
  { id: 'square-table', name: '方桌', category: '家具', file: 'props/furniture/square-table.glb', url: squareTableUrl },
  { id: 'potted-plant', name: '盆栽', category: '装饰', file: 'props/decor/potted-plant.glb', url: pottedPlantUrl },
  { id: 'vase', name: '花瓶', category: '装饰', file: 'props/decor/vase.glb', url: vaseUrl },
  { id: 'floor-lamp', name: '落地灯', category: '灯具', file: 'props/lighting/floor-lamp.glb', url: floorLampUrl },
  { id: 'table-lamp', name: '台灯', category: '灯具', file: 'props/lighting/table-lamp.glb', url: tableLampUrl }
] as const
