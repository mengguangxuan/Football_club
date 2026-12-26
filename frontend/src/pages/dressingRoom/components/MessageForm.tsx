import { TalkToPlayerApi } from '@/apis/dressingroom/TalkToPlayerApi'
import { useState } from 'react'
import { type ConversationActions } from '@/pages/dressingRoom/objects/ConversationActions'

export function MessageForm({ name, team, athleteId, busy, run }: ConversationActions & { name: string }) {
  const [message, setMessage] = useState('')
  const [waiting, setWaiting] = useState(false)
  async function sendMessage() {
    if (!message.trim()) return
    setWaiting(true)
    try {
      const accepted = await run(
        (send) => send((write) => new TalkToPlayerApi({ write, teamId: team, athleteId, message })),
        '球员已回复。',
      )
      if (accepted) setMessage('')
    } finally {
      setWaiting(false)
    }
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
        给{name}发消息 · 每轮 3 分钟
        <textarea
          disabled={waiting}
          rows={3}
          maxLength={4000}
          className="field mt-1 resize-y"
          placeholder="例如：B 费抬头时，你准备从左路怎么跑？"
          value={message}
          onChange={(event) => setMessage(event.target.value)}
        />
      </label>
      <p className="text-xs leading-relaxed text-muted">
        启用 AI 时，Codex 会收到本条消息、近期私聊和球员资料。请勿填写私人信息。服务不可用时由本地模拟回复。
      </p>
      <div className="flex items-center justify-end gap-3">
        {waiting && <span role="status" className="text-sm text-muted">正在等待{name}回复…</span>}
        <button className="primary" disabled={busy || !message.trim()}>
          {waiting ? '等待回复…' : '发送消息'}
        </button>
      </div>
    </form>
  )
}
