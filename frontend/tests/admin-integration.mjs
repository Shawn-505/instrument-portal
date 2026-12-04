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

const idOf = result => result.data.id
const nonce = randomBytes(3).toString('hex')
const system = adminPrefix + '/system'
const rolePath = system + '/role'
const menuPath = system + '/menu'
const userPath = system + '/user'
const categoriesPath = adminPrefix + '/catalog/categories'

const directoryA = idOf(await api(categoriesPath, 'POST', { parentId: '0', name: '移动起点 ' + nonce, nodeType: 'M', orderNum: 20 }, token))
const directoryB = idOf(await api(categoriesPath, 'POST', { parentId: '0', name: '移动目标 ' + nonce, nodeType: 'M', orderNum: 21 }, token))
const first = idOf(await api(categoriesPath, 'POST', { parentId: directoryB, name: '联调分类甲 ' + nonce, nodeType: 'C', orderNum: 0 }, token))
const moved = idOf(await api(categoriesPath, 'POST', { parentId: directoryA, name: '联调分类乙 ' + nonce, nodeType: 'C', orderNum: 1 }, token))
await api(categoriesPath + '/' + moved + '/position', 'PUT', { targetParentId: directoryB, orderedIds: [moved, first] }, token)
const categoryTree = (await api(categoriesPath + '/tree', 'GET', undefined, token)).data
assert.deepEqual(categoryTree.find(node => node.id === directoryB).children.map(node => node.id), [moved, first])
mark('category parent change and reordering')

const menuBase = { menuType: 'M', path: 'qa' + nonce, status: 1, visible: 1, isCache: 1 }
const menuTop = idOf(await api(menuPath, 'POST', { ...menuBase, parentId: '0', menuName: '联调目录 ' + nonce, orderNum: 120 }, token))
const menuBody = { parentId: menuTop, menuName: '联调菜单 ' + nonce, menuType: 'C', path: 'qa', component: 'system/user/index', perms: 'qa:ui:p' + nonce, orderNum: 1, visible: 1, status: 1, isCache: 1 }
const menuId = idOf(await api(menuPath, 'POST', menuBody, token))
await api(menuPath, 'PUT', { ...menuBody, menuId, orderNum: 2 }, token)
const menu = (await api(menuPath + '/' + menuId, 'GET', undefined, token)).data
assert.equal(menu.orderNum, 2)

const roleKey = 'qa:' + nonce
const roleId = idOf(await api(rolePath, 'POST', { roleName: '联调角色 ' + nonce, roleKey, roleSort: 50, dataScope: 1, menuIds: [], deptIds: [], status: 0 }, token))
const deptTree = (await api(rolePath + '/deptTree/' + roleId, 'GET', undefined, token)).data
assert.ok(deptTree.depts.length)
const menuTree = (await api(menuPath + '/roleMenuTreeselect/' + roleId, 'GET', undefined, token)).data
assert.ok(menuTree.menus.length)
await api(rolePath + '/dataScope', 'PUT', { roleId, dataScope: 2, deptIds: ['103'] }, token)
assert.equal((await api(rolePath + '/' + roleId, 'GET', undefined, token)).data.dataScope, 2)

const username = 'ui_' + nonce
const userId = idOf(await api(userPath, 'POST', {
  userName: username, nickName: '联调用户 ' + nonce, password: 'Initial9!' + nonce, deptId: '103',
  roleIds: [roleId], sex: 2, status: 0, email: 'ui_' + nonce + '@example.com',
}, token))
const user = (await api(userPath + '/' + userId, 'GET', undefined, token)).data
assert.deepEqual(user.roleIds, [roleId])
const userRoles = (await api(userPath + '/authRole/' + userId, 'GET', undefined, token)).data
assert.ok(userRoles.roleIds.includes(roleId))
await api(userPath + '/changeStatus', 'PUT', { userId, status: 1 }, token)
assert.equal((await api(userPath + '/' + userId, 'GET', undefined, token)).data.status, 1)
const workbook = await api(userPath + '/export', 'POST', { userName: username }, token)
assert.ok(workbook.headers.get('content-type').includes('spreadsheetml'))
const log = await api('/monitor/operlog/list', 'GET', undefined, token)
assert.ok(Array.isArray(log.rows))
const logins = await api('/monitor/logininfor/list', 'GET', undefined, token)
assert.ok(Array.isArray(logins.rows))
await api(adminPrefix + '/logout', 'POST', undefined, token)
mark('menu maintenance, role scopes, user roles and state, export and both audit lists')


