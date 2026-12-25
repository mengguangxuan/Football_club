import { useEffect, useState } from 'react'
import { PreviewBoardSituationApi } from '@/apis/tactics/PreviewBoardSituationApi'
import type { SituationPreview } from '@/objects/tactics/apiTypes/SituationPreview'

type Request = ConstructorParameters<typeof PreviewBoardSituationApi>[0]
type Reply = { status: 'ready'; data: SituationPreview } | { status: 'error'; message: string }

export function useSituation(request: Request | null) {
  const [attempt, setAttempt] = useState(0)
  const [reply, setReply] = useState<{ key: string; result: Reply }>()
  const key = JSON.stringify([attempt, request])
  useEffect(() => {
    if (!request) return
    let current = true
    const timer = setTimeout(async () => {
      try {
        const data = await new PreviewBoardSituationApi(request).send()
        if (current) setReply({ key, result: { status: 'ready', data } })
      } catch (error) {
        const message = error instanceof Error ? error.message : '暂时无法推演'
        if (current) setReply({ key, result: { status: 'error', message } })
      }
    }, 150)
    return () => { current = false; clearTimeout(timer) }
  }, [key])
  return { reply: reply?.key === key ? reply.result : undefined, retry: () => setAttempt((v) => v + 1) }
}
