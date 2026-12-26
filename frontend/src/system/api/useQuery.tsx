import { useEffect, useState, type ReactNode } from 'react'

type Query<T> = { status: 'loading' } | { status: 'error'; message: string } | { status: 'ready'; data: T }

export function useQuery<T>(key: string, load: () => Promise<T>, keepReady = false) {
  const [attempt, retry] = useState(0)
  const [result, set] = useState<{ key: string; state: Query<T> }>()
  useEffect(() => {
    let current = true
    set(prev => keepReady && prev?.state.status === 'ready' ? prev : { key, state: { status: 'loading' } })
    load()
      .then((data) => {
        if (current) set({ key, state: { status: 'ready', data } })
      })
      .catch((error) => {
        if (current)
          set({
            key,
            state: { status: 'error', message: error instanceof Error ? error.message : '读取失败' },
          })
      })
    return () => {
      current = false
    }
  }, [key, attempt, keepReady])
  const state: Query<T> = result?.key === key || (keepReady && result?.state.status === 'ready')
    ? result.state : { status: 'loading' }
  return { state, retry: () => retry((v) => v + 1) }
}

export function QueryView<T>({
  query,
  children,
}: {
  query: ReturnType<typeof useQuery<T>>
  children: (data: T) => ReactNode
}) {
  const { state, retry } = query
  if (state.status === 'loading') return <p role="status">正在读取…</p>
  if (state.status === 'error')
    return (
      <div className="panel p-5" role="alert">
        {state.message}
        <button className="secondary ml-3" onClick={retry}>
          重试
        </button>
      </div>
    )
  return children(state.data)
}
