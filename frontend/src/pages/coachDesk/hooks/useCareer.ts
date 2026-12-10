import { useEffect, useRef, useState } from 'react'
import { ApiError } from '../../../apis/ApiMessage'
import { GetWorldApi } from '../../../apis/career/GetWorldApi'
import { StartImportedCareerApi } from '../../../apis/career/StartImportedCareerApi'
import { controlTactic, defaultTactic } from '../functions/tactics'
import type { LoadState, Notice, Run } from '../objects/desk'

const messageOf = (error: unknown) => error instanceof Error ? error.message : '操作未完成。'

async function openCareer(worldId: string) {
  const fetchWorld = () => new GetWorldApi({ worldId }).send()
  try {
    return await fetchWorld()
  } catch (error) {
    if (!(error instanceof ApiError) || error.status !== 404) throw error
  }
  const started = await new StartImportedCareerApi({ tactics: [defaultTactic, controlTactic] }).send()
  return started ? fetchWorld() : null
}

export function useCareer(worldId: string) {
  const [load, setLoad] = useState<LoadState>({ status: 'loading' })
  const [attempt, setAttempt] = useState(0)
  const [busy, setBusy] = useState(false)
  const [notice, setNotice] = useState<Notice | null>(null)
  const active = useRef(false)

  useEffect(() => {
    let current = true
    void openCareer(worldId).then(
      snapshot => { if (current) setLoad(snapshot ? { status: 'ready', snapshot } : { status: 'unavailable' }) },
      error => { if (current) setLoad({ status: 'error', message: messageOf(error) }) },
    )
    return () => { current = false }
  }, [worldId, attempt])

  const run: Run = async (work, success) => {
    if (active.current || load.status !== 'ready') return false
    active.current = true
    let revision = load.snapshot.revision
    const refresh = async () => {
      const snapshot = await new GetWorldApi({ worldId }).send()
      setLoad({ status: 'ready', snapshot })
    }
    setBusy(true)
    setNotice(null)
    try {
      await work(async command => {
        const receipt = await command({ worldId, expectedRevision: revision, operationId: crypto.randomUUID() }).send()
        revision = receipt.revision
        return receipt
      })
      await refresh()
      setNotice({ tone: 'success', message: success })
      return true
    } catch (error) {
      if (revision !== load.snapshot.revision || (error instanceof ApiError && error.status === 409)) {
        await refresh().catch(() => {})
      }
      setNotice({ tone: 'error', message: messageOf(error) })
      return false
    } finally {
      active.current = false
      setBusy(false)
    }
  }

  return {
    load, busy, notice, run,
    retry: () => { setLoad({ status: 'loading' }); setAttempt(value => value + 1) },
    dismiss: () => setNotice(null),
  }
}
