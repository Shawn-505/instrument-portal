import { computed, ref, shallowRef } from 'vue'
import { request } from '../api'

const key = 'instrument-admin-session'
const token = ref(sessionStorage.getItem(key))
export const account = shallowRef()
export const menus = shallowRef([])
export const signedIn = computed(() => Boolean(token.value))

function setToken(value) {
  token.value = value
  if (value) sessionStorage.setItem(key, value)
  else sessionStorage.removeItem(key)
}

export function clearSession() {
  setToken(null)
  account.value = undefined
  menus.value = []
}

export async function adminRequest(path, options = {}) {
  const current = token.value
  try {
    return await request(path, { ...options, token: current })
  } catch (error) {
    if (error.status === 401 && current && current === token.value) clearSession()
    throw error
  }
}

export const adminApi = (path, options) => adminRequest('/api/admin' + path, options)
export const anonymousAdmin = (path, options) => request('/api/admin' + path, options)

export async function refreshSession() {
  const current = token.value
  if (!current) return
  const { data } = await adminApi('/getInfo')
  const routes = data.mustChangePassword ? [] : (await adminApi('/getRouters')).data
  if (token.value === current) {
    menus.value = routes
    account.value = data
  }
}

export async function login(body) {
  const { data } = await anonymousAdmin('/login', { method: 'POST', body })
  setToken(data.token)
}

export async function logout() {
  try {
    await adminApi('/logout', { method: 'POST' })
  } catch (error) {
    if (error.status !== 401) throw error
  }
  clearSession()
}

export function can(permission) {
  const allowed = account.value?.permissions || []
  return allowed.includes('*:*:*') || allowed.includes(permission)
}

export async function download(path, filename, body) {
  const response = await adminApi(path, { method: 'POST', body, raw: true })
  const blob = await response.blob()
  if (!blob.type.includes('spreadsheetml')) throw new Error('文件响应格式有误。')
  const url = URL.createObjectURL(blob)
  const link = document.createElement('a')
  link.href = url
  link.download = filename
  link.click()
  setTimeout(() => URL.revokeObjectURL(url), 1000)
}
