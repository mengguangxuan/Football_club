import { project } from '../functions/pitch'
import { group } from '../functions/readReport'
import { Pitch } from '@/ui/pitch/Pitch'
export function ReportPitch({ points, side, goals }: { points: unknown[]; side: number; goals?: boolean[] }) {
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
                side: (goals ? goals[i] : i === 0) ? ('home' as const) : ('away' as const),
              },
            ]
          : []
      })}
    />
  )
}
