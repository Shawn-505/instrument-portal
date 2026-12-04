export class ApiError extends Error {
  constructor(message, status, data) {
    super(message)
    this.status = status
    this.data = data
    this.reason = data?.reason
  }
}

export async function request(path, { method = 'GET', query, body, token, signal, raw = false } = {}) {
  const params = new URLSearchParams()
  for (const [key, value] of Object.entries(query || {})) {
    if (value !== '' && value != null) params.set(key, value)
  }
  const headers = new Headers()
  if (token) headers.set('Authorization', 'Bearer ' + token)
  if (body != null && !(body instanceof FormData)) {
    headers.set('Content-Type', 'application/json')
    body = JSON.stringify(body)
  }
  let response
  try {
    const search = params.toString()
    response = await fetch(path + (search ? '?' + search : ''), {
      method, headers, body, signal, cache: 'no-store',
    })
  } catch (error) {
    if (error.name === 'AbortError') throw error
    throw new ApiError('暂时无法连接服务器，请稍后重试。', 0)
  }
  const json = response.headers.get('Content-Type')?.includes('json')
  if (response.ok && raw && !json) return response
  let result
  if (json) {
    try {
      result = await response.json()
    } catch (error) {
      if (error.name === 'AbortError') throw error
      throw new ApiError('服务器响应格式有误，请稍后重试。', response.status)
    }
  }
  if (!response.ok || result?.code !== 200) {
    throw new ApiError(result?.msg || '请求失败，请稍后重试。', response.ok ? result?.code || 502 : response.status, result?.data)
  }
  return result
}

export const publicApi = (path, options) => request('/api/public' + path, options)

export function imagePath(path, scope = 'public') {
  const prefix = '/api/' + scope + '/assets/images/'
  return typeof path === 'string' && path.startsWith(prefix) && /^[1-9][0-9]{0,18}$/.test(path.slice(prefix.length))
    ? path
    : ''
}
