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

const existing = (await api(adminPrefix + '/catalog/categories/tree', 'GET', undefined, token)).data
const tag = randomBytes(3).toString('hex')
const group = (await api(adminPrefix + '/catalog/categories', 'POST', { parentId: '0', name: '联调仪表 ' + tag, nodeType: 'M', orderNum: 10 }, token)).data.id
const category = (await api(adminPrefix + '/catalog/categories', 'POST', { parentId: group, name: '联调流量计 ' + tag, nodeType: 'C', orderNum: 0 }, token)).data.id
assert.ok((await api(portal + '/categories')).data.some(node => node.id === group && node.children.some(child => child.id === category)))
assert.ok(!existing.some(item => item.id === group))

const plant = await readFile(new URL('../src/styles/assets/placeholder.webp', import.meta.url))
assert.ok(plant.length)
const png = Buffer.from('iVBORw0KGgoAAAANSUhEUgAAAAEAAAABCAQAAAC1HAwCAAAAC0lEQVR42mP8/x8AAwMCAO+/2z0AAAAASUVORK5CYII=', 'base64')
async function upload(purpose) {
  const form = new FormData()
  form.set('file', new Blob([png], { type: 'image/png' }), 'ui-test.png')
  form.set('purpose', purpose)
  return (await api(adminPrefix + '/assets/images', 'POST', form, token)).data
}
const main = await upload('PRODUCT_MAIN')
const detail = await upload('PRODUCT_DETAIL')
assert.ok((await api(main.previewUrl, 'GET', undefined, token)).headers.get('content-type').startsWith('image/'))
await api(portal + '/assets/images/' + main.assetId, 'GET', undefined, undefined, 404)
mark('category creation, visibility tree, authenticated uploads and unpublished image isolation')

const productName = '联调电磁流量计 ' + tag
const productPath = '/catalog/products'
const productId = (await api(adminPrefix + productPath, 'POST', {
  categoryId: category, name: productName, subTitle: '前后端接口联调样例', mainAssetId: main.assetId, detailAssetIds: [detail.assetId], sortNum: 0,
}, token)).data.id
const detailPath = adminPrefix + productPath + '/' + productId
const itemPath = portal + '/products/' + productId
async function product() { return (await api(detailPath, 'GET', undefined, token)).data }
async function change(status) { return api(detailPath + '/status', 'PUT', { status, version: (await product()).version }, token) }
assert.equal((await product()).status, 0)
assert.equal((await api(itemPath, 'GET', undefined, undefined, 404)).data.reason, 'PRODUCT_NOT_FOUND')
assert.equal((await api(detailPath + '/preview', 'GET', undefined, token)).data.name, productName)
await change(1)
let listing = await api(portal + '/products?keyword=' + encodeURIComponent(productName) + '&categoryId=' + group)
assert.equal(listing.total, 1)
assert.equal(listing.data[0].id, productId)
assert.ok((await api(portal + '/home/product-groups')).data.some(item => item.products.some(product => product.id === productId)))
assert.deepEqual((await api(itemPath)).data.categoryPath.map(node => node.id), [group, category])
assert.equal((await api(itemPath)).data.detailImageUrls.length, 1)
assert.ok((await api(portal + '/assets/images/' + main.assetId)).headers.get('content-type').startsWith('image/'))
await change(2)
assert.equal((await api(itemPath, 'GET', undefined, undefined, 404)).data.reason, 'PRODUCT_UNPUBLISHED')
await api(portal + '/assets/images/' + main.assetId, 'GET', undefined, undefined, 404)
await change(1)
await api(adminPrefix + '/catalog/categories/' + group + '/status', 'PUT', { status: 1 }, token)
assert.equal((await api(itemPath, 'GET', undefined, undefined, 404)).data.reason, 'CATEGORY_UNAVAILABLE')
await api(adminPrefix + '/catalog/categories/' + group + '/status', 'PUT', { status: 0 }, token)
assert.equal((await api(itemPath)).data.id, productId)
mark('draft preview, publish, search, home, detail, unpublish, category disable/enable and image revocation')

const { token: editor } = await login('test', accounts.editor)
const editorInfo = (await api(adminPrefix + '/getInfo', 'GET', undefined, editor)).data
assert.ok(editorInfo.permissions.includes('catalog:product:edit'))
assert.ok(!editorInfo.permissions.includes('catalog:product:unpublish'))
await api(detailPath + '/status', 'PUT', { status: 2, version: (await product()).version }, editor, 403)
await api(adminPrefix + '/visitor/messages', 'GET', undefined, editor, 403)
const forced = await login('ui_force', accounts.forced)
assert.equal(forced.mustChangePassword, true)
assert.equal((await api(adminPrefix + '/getInfo', 'GET', undefined, forced.token)).data.mustChangePassword, true)
assert.equal((await api(adminPrefix + '/getRouters', 'GET', undefined, forced.token, 403)).data.reason, 'PASSWORD_CHANGE_REQUIRED')
const newPassword = 'Updated9!' + randomBytes(4).toString('hex')
await api(adminPrefix + '/system/user/profile/updatePwd', 'PUT', { oldPassword: accounts.forced, newPassword }, forced.token)
await api(adminPrefix + '/getInfo', 'GET', undefined, forced.token, 401)
accounts.forced = newPassword
await import('node:fs/promises').then(({writeFile}) => writeFile(new URL('./integration-accounts.json', import.meta.url), JSON.stringify(accounts)))
mark('editor restrictions, forced password update and old session revocation')

const { data: captcha } = await api(portal + '/messages/captcha')
assert.ok(captcha.imageDataUrl.startsWith('data:image/png;base64,'))
const messagePath = adminPrefix + '/visitor/messages'
const message = { guestName: '联调访客 ' + tag, phone: '139' + String(parseInt(tag,16)).padStart(8,'0'), company: '联调测试', productName, productId,
  content: '这是一条用于验收产品咨询流转的联调测试留言。', captchaId: captcha.captchaId,
  captchaCode: await redisAnswer('portal_msg:{visitor}:captcha:' + captcha.captchaId), privacyAccepted: true, privacyVersion: captcha.privacyVersion }
await api(portal + '/messages', 'POST', message)
const messages = await api(messagePath + '?guestName=' + encodeURIComponent(message.guestName), 'GET', undefined, token)
assert.equal(messages.total, 1)
const row = messages.data[0]
assert.notEqual(row.maskedPhone, message.phone)
assert.equal(row.productId, productId)
const messageDetail = (await api(messagePath + '/' + row.id, 'GET', undefined, token)).data
assert.equal(messageDetail.phone, message.phone)
assert.equal(messageDetail.sourceType, 'PRODUCT_DETAIL')
await api(messagePath + '/' + row.id + '/handling', 'PUT', { status: 1, handleRemark: '联调已处理', version: row.version }, token)
assert.equal((await api(messagePath + '/' + row.id, 'GET', undefined, token)).data.status, 1)
const file = await api(messagePath + '/export', 'POST', { guestName: message.guestName }, token)
assert.ok(file.headers.get('content-type').includes('spreadsheetml'))
mark('product inquiry captcha, real MySQL insert, masked listing, handling and export')

for (const [name, sessionToken] of memory) {
  if (name === 'ui_force') continue
  await api(adminPrefix + '/logout', 'POST', undefined, sessionToken)
  await api(adminPrefix + '/getInfo', 'GET', undefined, sessionToken, 401)
}
mark('logout revokes both sessions')
console.log(JSON.stringify({ productId, productName, categoryId: category, checks: results.length }))


