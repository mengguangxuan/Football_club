import { useEffect, useRef } from 'react'

// Front view. The rim is pinned, the impact spreads from the reported crossing point.
function weave(x: number, y: number, power: number) {
  const point = (i: number, j: number) => {
    const u = i / 36, v = j / 12
    const px = 40 + 740 * u, py = 34 + 250 * v
    const radius = ((px - x) ** 2 + (py - y) ** 2) / 12800
    const tension = Math.min(1, u * 10, (1 - u) * 10, v * 5, (1 - v) * 5)
    const pull = power * Math.exp(-radius) * tension
    return (px + (x - px) * pull).toFixed(1) + ',' + (py + (y - py - 24) * pull).toFixed(1)
  }
  let path = ''
  for (let i = 0; i <= 36; i++)
    for (let j = 0; j <= 12; j++) path += (j ? 'L' : 'M') + point(i, j)
  for (let j = 0; j <= 12; j++)
    for (let i = 0; i <= 36; i++) path += (i ? 'L' : 'M') + point(i, j)
  return path
}

const rest = weave(0, 0, 0)
export function GoalMesh({ x, y }: { x: number; y: number }) {
  const net = useRef<SVGPathElement>(null)
  useEffect(() => {
    const node = net.current
    if (!node || window.matchMedia('(prefers-reduced-motion: reduce)').matches) return
    const start = performance.now()
    let frame: number
    const tick = (now: number) => {
      const t = (now - start) / 1000
      const power = 1.15 * Math.exp(-3.6 * t) * Math.sin(15 * t)
      node.setAttribute('d', t < 1.4 ? weave(x, y, power) : rest)
      if (t < 1.4) frame = requestAnimationFrame(tick)
    }
    frame = requestAnimationFrame(tick)
    return () => cancelAnimationFrame(frame)
  }, [x, y])
  return <path ref={net} d={rest} fill="none" stroke="#b8d8cf" strokeOpacity=".45" strokeWidth="1.6" />
}
