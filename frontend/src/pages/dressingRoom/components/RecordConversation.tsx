import { RecordConversationApi } from '@/apis/dressingroom/RecordConversationApi'
import { useState } from 'react'
import { type ConversationActions } from '@/pages/dressingRoom/objects/ConversationActions'

export function RecordConversation({ team, athleteId, busy, run }: ConversationActions) {
  const [statement, setStatement] = useState('')
  const [reply, setReply] = useState('')
  async function record() {
    if (!statement.trim() || !reply.trim()) return
    const accepted = await run(
      (send) =>
        send(
          (write) =>
            new RecordConversationApi({
              write,
              teamId: team,
              athleteId,
              playerStatement: statement,
              coachReply: reply,
            }),
        ),
      '谈话原文已保存。',
    )
    if (accepted) {
      setStatement('')
      setReply('')
    }
  }
  return (
    <details className="border-t border-line pt-3">
      <summary className="cursor-pointer text-sm text-muted">补录已有谈话</summary>
      <form
        className="mt-3 space-y-3"
        onSubmit={(event) => {
          event.preventDefault()
          void record()
        }}
      >
        <label className="block text-sm text-muted">
          球员原话
          <textarea
            rows={2}
            maxLength={4000}
            className="field mt-1 resize-y"
            value={statement}
            onChange={(event) => setStatement(event.target.value)}
          />
        </label>
        <label className="block text-sm text-muted">
          教练答复
          <textarea
            rows={2}
            maxLength={4000}
            className="field mt-1 resize-y"
            value={reply}
            onChange={(event) => setReply(event.target.value)}
          />
        </label>
        <button className="secondary" disabled={busy || !statement.trim() || !reply.trim()}>
          保存谈话
        </button>
      </form>
    </details>
  )
}
