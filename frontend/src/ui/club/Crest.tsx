const crests: Record<string, { glyph: string; color: string }> = {
  north: { glyph: 'N', color: '#b9e884' },
  harbor: { glyph: 'H', color: '#f5aa89' },
  oldtown: { glyph: 'O', color: '#c0aff1' },
  redbridge: { glyph: 'R', color: '#eca3a9' },
  'man-utd': { glyph: 'MU', color: '#ef969c' },
  'man-city': { glyph: 'MC', color: '#99cdf3' },
  arsenal: { glyph: 'A', color: '#f0a581' },
  liverpool: { glyph: 'L', color: '#e98baa' },
  'real-madrid': { glyph: 'RM', color: '#e7deae' },
  barcelona: { glyph: 'B', color: '#a7a9eb' },
  atletico: { glyph: 'AM', color: '#f09a91' },
  athletic: { glyph: 'AB', color: '#f8c8a9' },
  inter: { glyph: 'I', color: '#89bbed' },
  milan: { glyph: 'M', color: '#ef8b8a' },
  juventus: { glyph: 'J', color: '#e4e5e9' },
  napoli: { glyph: 'N', color: '#a4d6ed' },
  bayern: { glyph: 'B', color: '#f0a1a5' },
  dortmund: { glyph: 'D', color: '#f0d580' },
  leverkusen: { glyph: 'L', color: '#e491a7' },
  leipzig: { glyph: 'RB', color: '#edc3bc' },
  psg: { glyph: 'P', color: '#9fb6ea' },
  marseille: { glyph: 'OM', color: '#addbea' },
  lyon: { glyph: 'OL', color: '#c1b9eb' },
  monaco: { glyph: 'M', color: '#f0a5a3' },
}

export function Crest({ id, size = 'md' }: { id: string; size?: 'sm' | 'md' | 'lg' }) {
  const { glyph, color } = crests[id] ?? { glyph: id.slice(0, 1).toUpperCase(), color: '#abc8df' }
  const sizing = {
    sm: 'size-7 text-xs',
    md: 'size-11 text-lg',
    lg: 'size-16 sm:size-20 text-2xl sm:text-3xl',
  }
  return (
    <span
      aria-hidden
      className={`crest inline-grid shrink-0 place-items-center font-black text-slate-950 ${sizing[size]}`}
      style={{ backgroundColor: color }}
    >
      {glyph}
    </span>
  )
}
