export const dateLabel = (date: string, options?: Intl.DateTimeFormatOptions) =>
  new Intl.DateTimeFormat('zh-CN', {
    timeZone: 'Asia/Shanghai',
    month: 'long',
    day: 'numeric',
    ...options,
  }).format(new Date(date))
export const dateTime = (date: string) =>
  dateLabel(date, { hour: '2-digit', minute: '2-digit', hourCycle: 'h23' })
export const clockLabel = (date: string) =>
  dateLabel(date, { month: undefined, day: undefined, hour: '2-digit', minute: '2-digit', hourCycle: 'h23' })
