export const localInput = (date: string, hours = 0) =>
  new Date(new Date(date).getTime() + (hours + 8) * 3600000).toISOString().slice(0, 16)
