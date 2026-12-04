import assert from 'node:assert/strict'
import { readFile } from 'node:fs/promises'
import { createConnection } from 'node:net'
import { randomBytes } from 'node:crypto'

const base = 'http://127.0.0.1:5174'
const accounts = JSON.parse(await readFile(new URL('./integration-accounts.json', import.meta.url), 'utf8'))
const results = []
function mark(name) { results.push(name); console.log('PASS', name) }
const memory = new Map()
function redisAnswer(key) {
  assert.match(key, /^(?:captcha_codes:[a-f0-9]{32}|portal_msg:\{visitor\}:captcha:[a-f0-9-]{36})$/)
  const command = (...args) => '*' + args.length + '\r\n' + args.map(arg => '$' + Buffer.byteLength(arg) + '\r\n' + arg + '\r\n').join('')
  return new Promise((resolve, reject) => {
    const socket = createConnection({ host: '127.0.0.1', port: 6379 })
    let buffer = ''
    socket.setTimeout(2000)
    socket.on('connect', () => socket.write(command('SELECT', '14') + command('GET', key)))
    socket.on('error', reject)
    socket.on('timeout', () => socket.destroy(new Error('Local test Redis timed out')))
    socket.on('data', chunk => {
      buffer += chunk.toString()
      const parts = buffer.split('\r\n')
      if (parts.length < 4) return
      socket.end()
      if (parts[0] !== '+OK' || !parts[2]) return reject(new Error('Fixture captcha was not generated'))
      const answer = parts[2].startsWith('"') ? JSON.parse(parts[2]) : parts[2]
      resolve(String(answer))
    })
  })
}
async function api(path, method = 'GET', body, token, expected = 200) {
  const headers = {}
  if (token) headers.Authorization = 'Bearer ' + token
  if (body && !(body instanceof FormData)) {
    headers['Content-Type'] = 'application/json'
    body = JSON.stringify(body)
  }
  const response = await fetch(base + path, { method, headers, body })
  if (!response.headers.get('content-type')?.includes('json')) {
    assert.equal(response.status, expected, path)
    return response
  }
  const result = await response.json()
  assert.equal(response.status, expected, path + ' ' + (result.data?.reason || result.msg || ''))
  if (expected === 200) assert.equal(result.code, 200, path)
  return result
}
const adminPrefix = '/api/admin'
const portal = '/api/public'
async function login(user, password) {
  const { data } = await api(adminPrefix + '/captchaImage')
  assert.equal(data.captchaEnabled, true)
  assert.ok(data.img)
  const { data: session } = await api(adminPrefix + '/login', 'POST', {
    username: user, password, uuid: data.uuid, code: await redisAnswer('captcha_codes:' + data.uuid),
  })
  memory.set(user, session.token)
  return session
}
const { token } = await login('admin', accounts.admin)
const info = (await api(adminPrefix + '/getInfo', 'GET', undefined, token)).data
const routes = (await api(adminPrefix + '/getRouters', 'GET', undefined, token)).data
assert.equal(info.user.userName, 'admin')
assert.ok(info.permissions.includes('*:*:*'))
assert.ok(JSON.stringify(routes).includes('catalog/products/index'))
assert.ok(JSON.stringify(routes).includes('visitor/messages/index'))
mark('backend captcha, admin login, getInfo and getRouters through Vite proxy')

const sys = adminPrefix + '/system'
const rolePath = sys + '/role'
const menuPath = sys + '/menu'
const userPath = sys + '/user'
const nonce = randomBytes(3).toString('hex')
const { data: page } = await api(rolePath + '/list', 'GET', undefined, token)
const operator = page.find(role => role.roleKey === 'portal:operator')
assert.ok(operator.createTime)
const current = (await api(rolePath + '/' + operator.roleId, 'GET', undefined, token)).data
const managedMenus = (await api(menuPath + '/list', 'GET', undefined, token)).data
assert.ok(managedMenus.some(menu => current.menuIds.includes(menu.menuId) && current.menuIds.includes(menu.parentId)))
assert.ok(managedMenus.some(menu => menu.createTime))
const roleBody = { roleId: current.roleId, roleName: current.roleName, roleKey: current.roleKey,
  roleSort: current.roleSort, status: current.status, menuIds: current.menuIds, dataScope: 2, deptIds: ['101', '103'], remark: current.remark }
await api(rolePath, 'PUT', roleBody, token)
const roleAfter = (await api(rolePath + '/' + current.roleId, 'GET', undefined, token)).data
assert.deepEqual(new Set(roleAfter.menuIds), new Set(current.menuIds))
assert.deepEqual(new Set(roleAfter.deptIds), new Set(['101', '103']))
const selectedDepts = (await api(rolePath + '/deptTree/' + current.roleId, 'GET', undefined, token)).data
assert.deepEqual(new Set(selectedDepts.checkedKeys), new Set(['101', '103']))
const selectedMenus = (await api(menuPath + '/roleMenuTreeselect/' + current.roleId, 'GET', undefined, token)).data
assert.deepEqual(new Set(selectedMenus.checkedKeys), new Set(current.menuIds))
await api(rolePath + '/dataScope', 'PUT', { roleId: current.roleId, dataScope: current.dataScope, deptIds: current.deptIds }, token)
mark('historical parent and child menu grants, exact department selections and audit dates')

const parent = managedMenus.find(menu => menu.menuType === 'C')
const forbidden = await api(menuPath, 'POST', { parentId: parent.menuId, menuName: '保留权限检验 ' + nonce,
  menuType: 'F', perms: '*:*:*' }, token, 400)
assert.equal(forbidden.data.reason, 'BAD_REQUEST')
mark('reserved wildcard is rejected as a menu permission')

const actorName = 'qa_' + nonce
const profile = { userName: actorName, nickName: '审查用户 ' + nonce, password: 'Qa9!' + nonce,
  deptId: '103', roleIds: [operator.roleId], avatar: '/profile/avatar/qa.png' }
const userId = (await api(userPath, 'POST', profile, token)).data.id
assert.equal((await api(userPath + '/' + userId, 'GET', undefined, token)).data.avatar, profile.avatar)
await api(userPath, 'PUT', { userId, nickName: profile.nickName, deptId: profile.deptId, roleIds: profile.roleIds, avatar: '' }, token)
assert.equal((await api(userPath + '/' + userId, 'GET', undefined, token)).data.avatar, '')
mark('explicit avatar clearing persists to MySQL')

const statuses = []
async function race(path, method, body) {
  const response = await fetch(base + path, {
    method, headers: { Authorization: 'Bearer ' + token, 'Content-Type': 'application/json' },
    body: body ? JSON.stringify(body) : undefined,
  })
  return response.status
}
for (let index = 0; index < 4; index++) {
  const roleId = (await api(rolePath, 'POST', { roleName: '并发审查 ' + nonce + index, roleKey: 'qa:' + nonce + ':' + index,
    roleSort: 50, dataScope: 1, menuIds: [], status: 0 }, token)).data.id
  const pair = await Promise.all([
    race(userPath + '/authRole', 'PUT', { userId, roleIds: [operator.roleId, roleId] }),
    race(rolePath + '/' + roleId, 'DELETE'),
  ])
  assert.ok(JSON.stringify(pair) === '[200,409]' || JSON.stringify(pair) === '[400,200]', 'invalid concurrent result: ' + pair)
  statuses.push(pair.join('/'))
  const related = (await api(userPath + '/' + userId, 'GET', undefined, token)).data.roleIds
  assert.equal(related.includes(roleId), pair[0] === 200)
}
const boundKey = 'qa:bound:' + nonce
const boundRole = (await api(rolePath, 'POST', { roleName: '绑定后删除 ' + nonce, roleKey: boundKey,
  roleSort: 100, dataScope: 3, menuIds: [], status: 0 }, token)).data.id
await api(userPath + '/authRole', 'PUT', { userId, roleIds: [operator.roleId, boundRole] }, token)
await api(rolePath + '/' + boundRole, 'DELETE', undefined, token, 409)
const actor = (await login(actorName, profile.password)).token
assert.ok((await api(adminPrefix + '/getInfo', 'GET', undefined, actor)).data.roles.includes(boundKey))
await api(rolePath + '/changeStatus', 'PUT', { roleId: boundRole, status: 1 }, token)
assert.ok(!(await api(adminPrefix + '/getInfo', 'GET', undefined, actor)).data.roles.includes(boundKey))
await api(adminPrefix + '/logout', 'POST', undefined, actor)
assert.ok((await api(sys + '/dict/data/type/portal_product_status', 'GET', undefined, token)).data.length)
assert.ok(Array.isArray((await api('/monitor/operlog/list', 'GET', undefined, token)).rows))
assert.ok(Array.isArray((await api('/monitor/logininfor/list', 'GET', undefined, token)).rows))
mark('bound-role protection, live role disable, dictionary lookup and read-only audit lists')
await api(adminPrefix + '/logout', 'POST', undefined, token)
mark('role assignment and deletion serialize without dangling grants (' + statuses.join(', ') + ')')

