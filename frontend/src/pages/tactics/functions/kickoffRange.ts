// The calendar uses Shanghai dates. The API excludes the upper bound.
export function kickoffRange(start: string, end: string) {
  const midnight = (day: string) => Date.parse(day + 'T00:00:00+08:00')
  const from = start ? midnight(start) : undefined
  const until = end ? midnight(end) + 86400000 : undefined
  if (Number.isNaN(from) || Number.isNaN(until) || (from !== undefined && until !== undefined && from >= until))
    return null
  return {
    from: from === undefined ? undefined : new Date(from).toISOString(),
    until: until === undefined ? undefined : new Date(until).toISOString(),
  }
}
