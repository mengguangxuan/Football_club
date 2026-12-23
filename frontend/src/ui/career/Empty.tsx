import type { ReactNode } from 'react'

export function Empty({ children }: { children: ReactNode }) {
  return (
    <p className="rounded-xl border border-dashed border-line px-5 py-8 text-center text-sm text-muted">
      {children}
    </p>
  )
}
