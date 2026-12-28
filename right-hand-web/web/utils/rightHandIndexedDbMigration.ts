export interface RightHandIndexedDbMigration {
  name: string
  legacyName: string
  version: number
  upgrade?: (database: IDBDatabase) => void
  stores?: readonly string[]
}

const completed = new Set<string>()

function openRaw(name: string, version?: number, upgrade?: (database: IDBDatabase) => void): Promise<IDBDatabase> {
  return new Promise((resolve, reject) => {
    const request = version === undefined ? indexedDB.open(name) : indexedDB.open(name, version)
    if (version !== undefined) {
      request.onupgradeneeded = () => upgrade?.(request.result)
    }
    request.onsuccess = () => resolve(request.result)
    request.onerror = () => reject(request.error || new Error('IndexedDB 打开失败'))
    request.onblocked = () => reject(new Error('IndexedDB 被其他窗口占用，请关闭旧窗口后重试'))
  })
}

function done(transaction: IDBTransaction): Promise<void> {
  return new Promise((resolve, reject) => {
    transaction.oncomplete = () => resolve()
    transaction.onerror = transaction.onabort = () => reject(transaction.error || new Error('IndexedDB 事务失败'))
  })
}

interface StoredRecord { key: IDBValidKey; value: unknown }

function readRecords(database: IDBDatabase, storeName: string): Promise<StoredRecord[]> {
  return new Promise((resolve, reject) => {
    const transaction = database.transaction(storeName, 'readonly')
    const store = transaction.objectStore(storeName)
    const keysRequest = store.getAllKeys()
    const valuesRequest = store.getAll()
    let keys: IDBValidKey[] | undefined
    let values: unknown[] | undefined
    const finish = () => {
      if (!keys || !values) return
      resolve(keys.map((key, index) => ({ key, value: values![index] })))
    }
    keysRequest.onsuccess = () => { keys = keysRequest.result; finish() }
    valuesRequest.onsuccess = () => { values = valuesRequest.result; finish() }
    transaction.onerror = transaction.onabort = () => reject(transaction.error || new Error('IndexedDB 读取失败'))
  })
}

function token(key: IDBValidKey): string {
  return JSON.stringify(key)
}

async function copyRecord(database: IDBDatabase, storeName: string, record: StoredRecord): Promise<void> {
  const transaction = database.transaction(storeName, 'readwrite')
  const store = transaction.objectStore(storeName)
  if (store.keyPath === null) store.put(record.value, record.key)
  else store.put(record.value)
  await done(transaction)
}

async function legacyExists(name: string): Promise<boolean | null> {
  const factory = indexedDB as IDBFactory & { databases?: () => Promise<Array<{ name?: string }>> }
  if (typeof factory.databases !== 'function') return null
  try {
    const databases = await factory.databases()
    return databases.some(database => database.name === name)
  } catch {
    return null
  }
}

/** Copy records missing from the new store. The legacy database is never mutated or deleted. */
async function copyLegacyRecords(legacy: IDBDatabase, current: IDBDatabase, stores?: readonly string[]): Promise<void> {
  const names = stores || Array.from(legacy.objectStoreNames)
  for (const storeName of names) {
    if (!legacy.objectStoreNames.contains(storeName) || !current.objectStoreNames.contains(storeName)) continue
    const source = await readRecords(legacy, storeName)
    if (!source.length) continue
    const existing = new Set((await readRecords(current, storeName)).map(record => token(record.key)))
    for (const record of source) {
      if (!existing.has(token(record.key))) {
        await copyRecord(current, storeName, record)
        existing.add(token(record.key))
      }
    }
    const verified = new Set((await readRecords(current, storeName)).map(record => token(record.key)))
    if (source.some(record => !verified.has(token(record.key)))) throw new Error('IndexedDB 迁移校验失败')
  }
}

/**
 * Open the RightHand database, copy missing records from the legacy AID database once per page,
 * and keep the old database as a read-only rollback source. If migration fails, the legacy
 * database is returned so existing drafts and scenes remain visible instead of silently disappearing.
 */
export async function openRightHandIndexedDb(options: RightHandIndexedDbMigration): Promise<IDBDatabase> {
  const current = await openRaw(options.name, options.version, options.upgrade)
  if (completed.has(options.name)) return current
  let legacy: IDBDatabase | undefined
  try {
    const exists = await legacyExists(options.legacyName)
    if (exists === false) {
      completed.add(options.name)
      return current
    }
    let createdMissingLegacy = false
    legacy = await openRaw(options.legacyName, exists === null ? 1 : undefined, () => { createdMissingLegacy = true })
    if (createdMissingLegacy) {
      legacy.close()
      completed.add(options.name)
      return current
    }
    await copyLegacyRecords(legacy, current, options.stores)
    completed.add(options.name)
    return current
  } catch (error) {
    current.close()
    try { legacy?.close() } catch {}
    try {
      return await openRaw(options.legacyName)
    } catch {
      throw error
    }
  } finally {
    try { legacy?.close() } catch {}
  }
}
