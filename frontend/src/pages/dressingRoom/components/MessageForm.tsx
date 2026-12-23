import { TalkToPlayerApi } from '@/apis/dressingroom/TalkToPlayerApi'
import { useState } from 'react'
import { type ConversationActions } from '@/pages/dressingRoom/objects/ConversationActions'

export function MessageForm({ name, team, athleteId, busy, run }: ConversationActions & { name: string }) {
  const [message, setMessage] = useState('')
  async function sendMessage() {
    if (!message.trim()) return
    const accepted = await run(
      (send) => send((write) => new TalkToPlayerApi({ write, teamId: team, athleteId, message })),
      '球员已回复。',
    )
    if (accepted) setMessage('')
  }
  return (
    <form
      className="space-y-3"
      onSubmit={(event) => {
        event.preventDefault()
        void sendMessage()
      }}
    >
      <label className="block text-sm text-muted">
        给{name}发消息
        <textarea
          rows={3}
          maxLength={4000}
          className="field mt-1 resize-y"
          placeholder="例如：下场你可能首发，最近感觉怎么样？"
          value={message}
          onChange={(event) => setMessage(event.target.value)}
        />
      </label>
      <div className="flex justify-end">
        <button className="primary" disabled={busy || !message.trim()}>
          {busy ? '正在处理…' : '发送消息'}
        </button>
      </div>
    </form>
  )
}
