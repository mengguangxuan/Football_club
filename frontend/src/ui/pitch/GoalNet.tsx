import { memo, useEffect, useRef } from 'react'

export type Impact = { side: 'left' | 'right'; at: number; height: number }

// In local coordinates the posts stay fixed at x=0. Only the mesh moves.
export function mesh(depth: number, hit: number) {
  const point = (i: number, j: number) => {
    const u = i / 6, v = j / 12
    const spread = Math.exp(-6 * (v - hit) ** 2)
    const x = u * (32 + depth * spread * Math.sin(Math.PI * v) ** 0.5)
    return x.toFixed(2) + ',' + (v * 100 + u * (6 - v * 12)).toFixed(2)
  }
  const path = (n: number, at: (i: number) => string) => 'M' + Array.from({ length: n }, (_, i) => at(i)).join('L')
  return Array.from({ length: 7 }, (_, i) => path(13, j => point(i, j))).join('') +
    Array.from({ length: 13 }, (_, j) => path(7, i => point(i, j))).join('')
}

const rest = mesh(0, .5)

export const GoalNet = memo(function GoalNet({ side, impact }: { side: Impact['side']; impact?: Impact }) {
  const net = useRef<SVGPathElement>(null)
  const at = impact?.at, height = impact?.height
  useEffect(() => {
    const node = net.current
    if (!node || at == null || height == null || window.matchMedia('(prefers-reduced-motion: reduce)').matches) return
    const start = performance.now()
    let frame: number
    const tick = (now: number) => {
      const t = (now - start) / 1000
      const depth = 38 * Math.exp(-4.4 * t) * Math.sin(17 * t)
      node.setAttribute('d', t < 1.25 ? mesh(depth, height) : rest)
      if (t < 1.25) frame = requestAnimationFrame(tick)
    }
    frame = requestAnimationFrame(tick)
    return () => { cancelAnimationFrame(frame); node.setAttribute('d', rest) }
  }, [at, height])
  return (
    <svg aria-label={side === 'left' ? '左侧球门' : '右侧球门'} viewBox="0 0 64 100" preserveAspectRatio="none"
      className={'absolute top-1/2 h-[11%] w-[5%] -translate-y-1/2 overflow-visible ' +
        (side === 'left' ? 'right-full -scale-x-100' : 'left-full')}>
      <path d="M0 0L32 6V94L0 100Z" fill="#08241f" opacity=".5" />
      <path ref={net} d={rest} fill="none" stroke={impact ? '#d6ff80' : '#d4ebe5'} strokeWidth="1.4" opacity=".88" />
      <path d="M0 0V100" stroke="white" strokeWidth="4" />
      {[0, 100].map(y => <circle key={y} cy={y} r="5" fill="white" stroke="#183329" strokeWidth="1.5" />)}
    </svg>
  )
})
