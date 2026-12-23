import { project } from '../functions/pitch'
import { group } from '../functions/readReport'
import { Pitch } from '@/ui/pitch/Pitch'
export function ReportPitch({ points, side }: { points: unknown[]; side: number }) {
  return (
    <Pitch
      labels={false}
      markers={points.flatMap((point, i) => {
        const pos = project(group(point), side)
        return pos
          ? [
              {
                point: pos,
                id: String(i),
                number: i + 1,
                label: String(i + 1),
                side: i === 0 ? ('home' as const) : ('away' as const),
              },
            ]
          : []
      })}
    />
  )
}
