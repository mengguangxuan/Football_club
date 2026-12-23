import { expireSession, sessionToken } from '../session/session'

export class ApiError extends Error {
  constructor(
    readonly status: number,
    message: string,
    readonly code?: string,
  ) {
    super(message)
  }
}

export abstract class ApiMessage<Request, Response> {
  protected constructor(
    private readonly name: string,
    private readonly payload: Request,
  ) {}

  async send(): Promise<Response> {
    const url = this.name.replace(/Message$/, '').toLowerCase()
    const token = sessionToken()
    let response: ResponseType
    try {
      response = await fetch('/api/' + url, {
        method: 'POST',
        headers: {
          'Content-Type': 'application/json',
          ...(token ? { Authorization: 'Bearer ' + token } : {}),
        },
        body: JSON.stringify(this.payload),
      })
    } catch {
      throw new ApiError(0, '无法连接 Scala 后端，请确认服务已启动。')
    }
    const result = await response.json().catch(() => null)
    if (!response.ok || result === null) {
      if (response.status === 401 && token && sessionToken() === token) expireSession()
      throw new ApiError(
        response.ok ? 0 : response.status,
        result?.message || '后端暂不可用，请确认 Scala 服务已启动。',
        result?.code,
      )
    }
    return result
  }
}

type ResponseType = Awaited<ReturnType<typeof fetch>>
