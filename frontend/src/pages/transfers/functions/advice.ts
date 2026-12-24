import { euros, type rounds } from './budget'

type Round = ReturnType<typeof rounds>[number]

export function advice(last: Round | undefined, available: number, reference: number, salePercent: number) {
  if (!last) return {
    tip: '先询价，了解对方愿意多少钱放人。询价不花钱，也不用承诺一定买。',
    draft: '我们有意引进这名球员。贵方愿意谈转会吗？希望了解你们的估价依据。',
    bid: null,
  }
  if (last.status === 'Accepted') return {
    tip: '双方已谈妥。现在可以确认签入，确认前不会扣款。', draft: '', bid: null,
  }
  const ask = last.priceEur
  const previous = last.offerEur
  const rejected = last.status === 'Rejected'
  const target = previous === null ? Math.min(reference, ask)
    : Math.min(ask, Math.max(Math.min(reference, ask), Math.ceil((previous + ask) / 2)))
  const draft = previous === null
    ? '我们认可他的能力，但希望把转会费控制在合理范围。这份报价还有商量的空间吗？'
    : rejected ? '我们重新评估了预算，提高了报价。贵方能否也调整一下要价？'
      : '感谢你们的回应。我们愿意再加一点，希望双方各让一步。'
  const gap = target - available
  const bid = gap <= 0 ? target : null
  const tip = previous === null
    ? '首轮可以先按参考价试探，给后续加价留点空间。'
    : rejected ? '对方拒绝了上次报价。可以加价再谈，也可以先看其他人。'
      : '对方提出了还价。试试取上次报价和新要价的中间值，过低时先靠近参考价。'
  const short = gap > 0 ? '离建议报价还差 ' + euros(gap) + '。' +
    (salePercent > 0 ? '按卖人返还比例，卖出约 ' + euros(Math.ceil(gap * 100 / salePercent)) + ' 可补足差额。' : '') : ''
  return {
    tip: target === ask ? '按要价报价，卖方就会接受。你仍需另行确认签入。' : tip,
    draft, bid, target, short,
  }
}

export function offerNote(last: Round, amount: number, available: number) {
  if (amount === last.priceEur) return '按要价报价，卖方会接受。'
  if (last.offerEur !== null && amount <= last.offerEur) return '这次没有加价，对方可能维持原来的立场。'
  return '比要价低 ' + euros(last.priceEur - amount) + '，可能收到还价或拒绝。' +
    (available === amount ? '这会用完全部预算。' : '')
}
