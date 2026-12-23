import { useState } from 'react'
import type { AuthMode } from '@/system/session/auth'

export interface AuthProps {
  busy: boolean
  authenticate: (mode: AuthMode, username: string, password: string) => Promise<void>
}

export function Credentials({ busy, authenticate, mode }: AuthProps & { mode: AuthMode }) {
  const [username, setUsername] = useState('')
  const [password, setPassword] = useState('')
  return (
    <div className="grid items-stretch gap-6 lg:grid-cols-[1.25fr_1fr]">
      <section className="pitch-turf relative flex min-h-52 items-center overflow-hidden rounded-2xl border border-line p-8 sm:p-12">
        <div
          className="pointer-events-none absolute inset-[8%] rounded-sm border border-white/20"
          aria-hidden
        />
        <div
          className="pointer-events-none absolute top-1/2 right-[10%] size-36 -translate-y-1/2 rounded-full border border-white/20"
          aria-hidden
        />
        <h1 className="relative text-3xl leading-tight font-black sm:text-5xl">你的执教生涯</h1>
      </section>
      <section className="panel p-6 sm:p-8">
        <h2 className="mb-5 text-xl font-bold">{mode === 'login' ? '登录' : '创建账号'}</h2>
        <form
          className="space-y-4"
          onSubmit={(event) => {
            event.preventDefault()
            void authenticate(mode, username, password)
          }}
        >
          <label className="block space-y-1 text-sm text-muted">
            用户名
            <input
              className="field"
              autoComplete="username"
              value={username}
              onChange={(event) => setUsername(event.target.value)}
              required
              minLength={3}
              maxLength={24}
              pattern="[A-Za-z0-9_]{3,24}"
            />
          </label>
          <label className="block space-y-1 text-sm text-muted">
            密码
            <input
              className="field"
              type="password"
              autoComplete={mode === 'login' ? 'current-password' : 'new-password'}
              value={password}
              onChange={(event) => setPassword(event.target.value)}
              required
              minLength={8}
              maxLength={128}
            />
          </label>
          <button className="primary w-full" disabled={busy}>
            {busy ? '处理中…' : mode === 'login' ? '登录' : '创建账号'}
          </button>
        </form>
        <button
          className="secondary mt-4 w-full"
          type="button"
          disabled={busy}
          onClick={() => {
            location.hash = mode === 'login' ? '/register' : '/login'
            setPassword('')
          }}
        >
          {mode === 'login' ? '注册新账号' : '返回登录'}
        </button>
      </section>
    </div>
  )
}
