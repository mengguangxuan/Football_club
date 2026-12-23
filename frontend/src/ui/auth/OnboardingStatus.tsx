export function OnboardingStatus({
  stage,
  failed,
  retryCatalog,
}: {
  stage: 'loading' | 'catalog'
  failed: boolean
  retryCatalog: () => void
}) {
  if (stage === 'loading')
    return (
      <p role="status" className="text-muted">
        正在恢复登录…
      </p>
    )
  if (failed)
    return (
      <button className="primary" onClick={retryCatalog}>
        重新读取俱乐部名单
      </button>
    )
  return (
    <p role="status" className="text-muted">
      正在读取俱乐部名单…
    </p>
  )
}
