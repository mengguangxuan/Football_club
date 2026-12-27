import type { PitchPoint } from '@/objects/matches/matchplay/field/PitchPoint'

// The SVG viewBox uses metres. Pitch points are percentages of the field.
export function PitchArrow({ start, end, dashed, width, size = 1 }: {
  start: PitchPoint
  end: PitchPoint
  dashed: boolean
  width: number
  size?: number
}) {
  const dx = (end.x - start.x) * 1.1
  const dy = (end.y - start.y) * .72
  const distance = Math.hypot(dx, dy)
  if (distance < .1) return null
  const tip = Math.min(distance, 2.2 * size + width)
  return (
    <g transform={`translate(${start.x * 1.1} ${start.y * .72}) rotate(${Math.atan2(dy, dx) * 180 / Math.PI})`}>
      <line x2={distance - tip * .65} stroke="currentColor" strokeWidth={width}
        strokeDasharray={dashed ? `${1.5 * size} ${size}` : undefined} />
      <path transform={`translate(${distance} 0)`} fill="currentColor"
        d={`M0 0 L${-tip} ${-tip * .52} L${-tip * .8} 0 L${-tip} ${tip * .52} Z`} />
    </g>
  )
}
