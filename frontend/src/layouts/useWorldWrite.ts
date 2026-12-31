import type { ReadAt } from '@/objects/timeline/ReadAt'
import { ResolveRevisionApi } from '@/apis/timeline/ResolveRevisionApi'
import type { WorldUpdate } from '@/objects/career/apiTypes/WorldUpdate'
import type { WorldWrite } from '@/objects/career/apiTypes/WorldWrite'
import { useRef, useState } from 'react'
import { ApiError, type ApiMessage } from '@/system/api/ApiMessage'

export type Notice = { tone: 'error' | 'success'; message: string }
export type Send = (command: (write: WorldWrite) => ApiMessage<unknown, WorldUpdate>) => Promise<WorldUpdate>
export type Run = (work: (send: Send) => Promise<unknown>, success: string) => Promise<boolean>

export function useWorldWrite(at: ReadAt, update: (next: ReadAt) => void) {
  const lock = useRef(false)
  const [busy, setBusy] = useState(false)
  const [notice, setNotice] = useState<Notice | null>(null)
  const [pending, setPending] = useState<null | (() => Promise<void>)>(null)
  async function refresh(revision?: number) {
    try {
      const next = await new ResolveRevisionApi({ worldId: at.worldId, revision }).send()
      update(next)
      setPending(null)
    } catch {
      setNotice({ tone: 'error', message: '读取最新进度失败。只需重新读取，无需重复提交。' })
      setPending(() => () => refresh(revision))
    }
  }
  const run: Run = async (work, success) => {
    if (lock.current || pending) return false
    lock.current = true
    setBusy(true)
    setNotice(null)
    let training = false
    let reaction = false
    let revision = at.revision
    let uncertain: ApiMessage<unknown, WorldUpdate> | undefined
    const send: Send = async (command) => {
      uncertain = command({
        worldId: at.worldId,
        expectedRevision: revision,
        operationId: crypto.randomUUID(),
      })
      const receipt = await uncertain.send()
      training ||= receipt.events.some(e => 'TrainingCompleted' in e)
      reaction ||= receipt.events.some(e => 'AthleteActed' in e ||
        ('PlayerRequestChanged' in e && ['Broken', 'Fulfilled'].includes(e.PlayerRequestChanged.status)))
      revision = receipt.revision
      uncertain = undefined
      return receipt
    }
    try {
      const result = await work(send)
      const message = result && typeof result === 'object' && 'calendarNotice' in result
        ? String(result.calendarNotice) : success + (training ? '训练已结束，请查看训练记录。' : '')
      setNotice({ tone: 'success', message: message + (reaction ? '更衣室有新的球员动态。' : '') })
      await refresh(revision)
      return true
    } catch (error) {
      const conflict = error instanceof ApiError && error.code === 'Conflict'
      setNotice({
        tone: 'error',
        message: conflict
          ? '存档版本已变化，请重新确认操作。'
          : error instanceof Error
            ? error.message
            : '操作失败',
      })
      if (uncertain && error instanceof ApiError && (error.status === 0 || error.status >= 500)) {
        const command = uncertain
        setPending(
          () =>
            async function retry() {
              setBusy(true)
              try {
                const result = await command.send()
                setNotice({ tone: 'success', message: '操作已确认，请从当前进度继续。' })
                await refresh(result.revision)
              } catch (e) {
                setNotice({ tone: 'error', message: e instanceof Error ? e.message : '无法确认结果' })
                if (e instanceof ApiError && e.status > 0 && e.status < 500) await refresh()
              } finally {
                setBusy(false)
              }
            },
        )
      } else if (conflict || revision !== at.revision) await refresh()
      return false
    } finally {
      setBusy(false)
      lock.current = false
    }
  }
  return { run, busy, notice, pending, dismiss: () => setNotice(null) }
}
