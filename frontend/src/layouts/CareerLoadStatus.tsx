import type { LoadState } from './useReadAt'

export function CareerLoadStatus({
  load,
  league,
  retry,
  chooseClub,
  signOut,
}: {
  load: Exclude<LoadState, { status: 'ready' }>
  league: string
  retry: () => void
  chooseClub: () => void
  signOut: () => void
}) {
  return (
    <main className="grid min-h-dvh place-items-center px-5">
      <section className="panel w-full max-w-md p-6 sm:p-8" aria-live="polite">
        <span className="grid size-11 place-items-center rounded-xl bg-accent text-xl font-black text-ink">
          边
        </span>
        <h1 className="mt-5 text-2xl font-bold">
          {load.status === 'loading'
            ? '正在载入执教存档'
            : load.status === 'unavailable'
              ? league + '暂未开放'
              : '暂时无法打开存档'}
        </h1>
        <p className="mt-3 text-sm leading-relaxed text-muted">
          {load.status === 'loading'
            ? '正在读取球队、赛程和战术。'
            : load.status === 'unavailable'
              ? '该联赛缺少开局数据，请返回选队页。'
              : load.message}
        </p>
        {load.status === 'error' && (
          <button type="button" className="primary mt-5" onClick={retry}>
            重试连接
          </button>
        )}
        {load.status === 'unavailable' && (
          <button type="button" className="primary mt-5" onClick={chooseClub}>
            返回选队
          </button>
        )}
        <button type="button" className="secondary mt-5 ml-2" onClick={signOut}>
          退出登录
        </button>
      </section>
    </main>
  )
}
