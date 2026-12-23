import type { ReadAt } from '@/objects/timeline/ReadAt'
import { ResolveRevisionApi } from '@/apis/timeline/ResolveRevisionApi'
import { StartImportedCareerApi } from '@/apis/career/StartImportedCareerApi'
import { useEffect, useState } from 'react'
import { ApiError } from '@/system/api/ApiMessage'

export type LoadState =
  | { status: 'loading' }
  | { status: 'unavailable' }
  | { status: 'error'; message: string }
  | { status: 'ready'; at: ReadAt }

async function open(worldId: string): Promise<ReadAt | null> {
  const resolve = () => new ResolveRevisionApi({ worldId }).send()
  try {
    return await resolve()
  } catch (error) {
    if (!(error instanceof ApiError && error.status === 404 && error.code === 'Missing')) throw error
  }
  return (await new StartImportedCareerApi().send()) ? resolve() : null
}

export function useReadAt(worldId: string) {
  const [load, set] = useState<LoadState>({ status: 'loading' })
  const [attempt, retry] = useState(0)
  useEffect(() => {
    let current = true
    set({ status: 'loading' })
    open(worldId)
      .then((at) => {
        if (current) set(at ? { status: 'ready', at } : { status: 'unavailable' })
      })
      .catch((error) => {
        if (current) set({ status: 'error', message: error.message })
      })
    return () => {
      current = false
    }
  }, [worldId, attempt])
  return { load, retry: () => retry((n) => n + 1), update: (at: ReadAt) => set({ status: 'ready', at }) }
}
