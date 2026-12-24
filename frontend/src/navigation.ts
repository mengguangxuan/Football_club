export const paths = {
  overview: '/desk',
  squad: '/squad',
  transfers: '/transfers',
  tactics: '/tactics',
  training: '/training',
  room: '/dressing-room',
  match: '/matches',
} as const

export type DeskPage = keyof typeof paths

export function navigate(page: DeskPage) {
  location.hash = paths[page]
}
export function matchPath(id: string) {
  return '#/matches/' + encodeURIComponent(id)
}
export function routeOf(hash: string) {
  const [path, query] = hash.slice(1).split('?')
  const match = /^\/matches\/([^/]+)(\/analysis)?$/.exec(path)
  let id: string | undefined
  try {
    if (match) id = decodeURIComponent(match[1])
  } catch {
    /* malformed address */
  }
  const page = id
    ? 'match'
    : ((Object.keys(paths) as DeskPage[]).find((key) => paths[key] === path) ?? 'overview')
  return { path, page, id, analysis: !!match?.[2], params: new URLSearchParams(query) }
}
