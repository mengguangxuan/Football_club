import { useEffect, useRef, useState } from 'react'
import { ApiError } from '../../../apis/ApiMessage'
import type { Account, ClubEntry } from '../../../apis/accounts/objects/account'
import { GetWorldApi } from '../../../apis/football/GetWorldApi'
import { openCareer } from '../functions/seed'
import type { LoadState, Run } from '../objects/desk'

const messageOf = (error: unknown) => error instanceof Error ? error.message : '操作未完成。'

export function useCareer(account: Account, club: ClubEntry, catalog: ClubEntry[]) {
  const worldId = account.id
  const [load, setLoad] = useState<LoadState>({ status: 'loading' })
  const [attempt, setAttempt] = useState(0)
  const [busy, setBusy] = useState(false)
  const [notice, setNotice] = useState<{ tone: 'success' | 'error'; message: string } | null>(null)
  const active = useRef(false)

  useEffect(() => {
    let current = true
    const request = openCareer(account, club, catalog)
    void request.then(
      snapshot => { if (current) setLoad({ status: 'ready', snapshot }) },
      error => { if (current) setLoad({ status: 'error', message: messageOf(error) }) },
    )
    return () => { current = false }
  }, [account, club, catalog, attempt])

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
    load, busy, notice, run, worldId,
    retry: () => { setLoad({ status: 'loading' }); setAttempt(value => value + 1) },
    dismiss: () => setNotice(null),
  }
}
