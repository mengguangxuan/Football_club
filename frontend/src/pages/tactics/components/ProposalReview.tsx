import type { Athlete } from '@/objects/athlete/athlete/Athlete'
import type { Translation, TranslationItem } from '@/objects/tactics/apiTypes/TranslationResult'
import { entryLines } from '../functions/review'

interface Props {
  items: TranslationItem[]
  selected: boolean[]
  roster: Athlete[]
  disabled: boolean
  toggle: (index: number) => void
  adopt: () => void
  cancel: () => void
}

function Feedback({ result }: { result: Exclude<Translation, { Proposed: unknown }> }) {
  if ('Unsupported' in result) return (
    <>
      <strong className="text-muted">暂不支持</strong>
      {result.Unsupported.requirements.map((reason, i) => <p key={i}>{reason}</p>)}
    </>
  )
  if ('NeedsClarification' in result) return (
    <>
      <strong className="text-amber-200">需要澄清</strong>
      <p>{result.NeedsClarification.question}</p>
    </>
  )
  return (
    <>
      <strong className="text-rose-action">未通过校验</strong>
      <p>助教未能生成有效规则，请修改原话或重新生成。</p>
    </>
  )
}

export function ProposalReview({ items, selected, roster, disabled, toggle, adopt, cancel }: Props) {
  const available = items.filter(({ translation }) => 'Proposed' in translation).length
  const count = selected.filter(Boolean).length
  return (
    <section aria-label="助教提案" className="space-y-2">
      <div className="flex flex-wrap items-center justify-between gap-2">
        <strong>共 {items.length} 项 · 可采纳 {available} 项</strong>
        {available > 0 && <span role="status" className="text-accent">已选 {count} 项</span>}
      </div>
      <ol className="max-h-[55vh] space-y-2 overflow-y-auto wrap-anywhere">
        {items.map(({ source, translation }, index) => {
          const quote = <span className="block whitespace-pre-wrap text-muted">「{source}」</span>
          if (!('Proposed' in translation)) return (
            <li key={index} className="space-y-1 rounded-lg border border-line bg-inset p-3">
              {quote}
              <Feedback result={translation} />
            </li>
          )
          const proposal = translation.Proposed
          return (
            <li key={index}>
              <label className={'flex cursor-pointer items-start gap-3 rounded-lg border p-3 ' +
                (selected[index] ? 'border-accent/50 bg-accent-soft' : 'border-line bg-inset')}>
                <input type="checkbox" aria-label={source} className="mt-0.5 size-4 shrink-0 accent-accent"
                  checked={selected[index]} disabled={disabled} onChange={() => toggle(index)} />
                <span className="min-w-0 space-y-1">
                  <strong className="block">{proposal.name}</strong>
                  {quote}
                  <span className="block">{proposal.explanation}</span>
                  {entryLines(proposal, roster).map((line, i) => (
                    <span key={i} className="block text-xs leading-5 text-sky-200">{line}</span>
                  ))}
                </span>
              </label>
            </li>
          )
        })}
      </ol>
      <p className="text-xs text-muted">
        {available ? '每项配合整组加入。未采纳的原话会留在输入框中。' : '请在上方修改原话后重新生成。'}
      </p>
      <div className="flex flex-wrap gap-2">
        {available > 0 && (
          <button type="button" className="primary" disabled={disabled || !count} onClick={adopt}>加入草稿</button>
        )}
        <button type="button" className="secondary" onClick={cancel}>取消</button>
      </div>
    </section>
  )
}
