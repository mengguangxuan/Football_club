const key = 'touchline-session'

export const sessionToken = () => sessionStorage.getItem(key)
export function saveSession(token: string | null) {
  if (token) sessionStorage.setItem(key, token)
  else sessionStorage.removeItem(key)
}
export function expireSession() {
  saveSession(null)
  window.dispatchEvent(new Event('touchline:session-expired'))
}
