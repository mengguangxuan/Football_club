import { rows, group, type Row } from './readReport'
import { zone } from './pitch'

export function filterLosses(
  movement: Row,
  side: number,
  { cause, area, result }: { cause: string; area: string; result: string },
) {
  return rows(movement.turnovers).filter(
    (t) =>
      (!cause || t.cause === cause) &&
      (!area || zone(group(t.loss), side) === area) &&
      (!result || !!t[result]),
  )
}
