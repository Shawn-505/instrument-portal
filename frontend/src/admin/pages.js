export const toggles = ['启用', '停用']
export const productStates = ['草稿', '已上架', '已下架']
export const messageStates = ['待处理', '已处理', '已忽略']
export const scopes = ['全部数据', '自定义数据', '本部门数据', '本部门及以下', '仅本人数据']
export const nodeTypes = { M: '目录', C: '分类', F: '按钮' }
export const statusOptions = labels => labels.map((label, value) => ({ value, label }))
const dates = [['startDate', '开始日期', 'date'], ['endDate', '结束日期', 'date']]
const status = labels => ['status', '状态', statusOptions(labels)]

export const pages = {
  'catalog/categories/index': { tree: 'category', permission: 'catalog:category:list' },
  'system/menu/index': { tree: 'menu', permission: 'system:menu:list' },
  'system/dept/index': { kind: 'departments', permission: 'system:dept:list' },
  'catalog/products/index': {
    kind: 'products', path: '/catalog/products', id: 'id', prefix: 'catalog:product', permission: 'catalog:product:list',
    filters: [['name', '产品名称', null, 100], ['categoryId', '产品分类', 'categories'], status(productStates), ...dates],
    columns: [['mainImageUrl', '主图'], ['name', '产品名称'], ['categoryPath', '分类路径'], ['status', '状态'], ['sortNum', '排序'],
      ['detailImageCount', '详情图'], ['publishedAt', '上架时间'], ['unpublishedAt', '下架时间'], ['createTime', '创建时间'], ['updateTime', '更新时间']],
    states: productStates,
  },
  'visitor/messages/index': {
    kind: 'messages', path: '/visitor/messages', id: 'id', prefix: 'visitor:message', permission: 'visitor:message:list',
    filters: [['guestName', '访客姓名', null, 20], ['phone', '联系电话', null, 20], ['productName', '咨询产品', null, 100], status(messageStates), ...dates],
    columns: [['guestName', '访客姓名'], ['maskedPhone', '联系电话'], ['company', '公司名称'], ['productName', '咨询产品'],
      ['contentSummary', '留言摘要'], ['status', '状态'], ['createTime', '提交时间']],
    states: messageStates,
  },
  'system/user/index': {
    kind: 'users', path: '/system/user', list: '/system/user/list', id: 'userId', prefix: 'system:user', permission: 'system:user:list',
    filters: [['userName', '账号', null, 30], ['nickName', '昵称', null, 30], ['phonenumber', '手机号', null, 11],
      ['deptId', '部门', 'departments'], ['roleId', '角色', 'roles'], status(toggles), ...dates],
    columns: [['userName', '账号'], ['nickName', '昵称'], ['deptName', '部门'], ['phonenumber', '手机号'], ['roleNames', '角色'],
      ['status', '状态'], ['loginDate', '最近登录'], ['createTime', '创建时间']],
    states: toggles,
  },
  'system/role/index': {
    kind: 'roles', path: '/system/role', list: '/system/role/list', id: 'roleId', prefix: 'system:role', permission: 'system:role:list',
    filters: [['roleName', '角色名称', null, 30], ['roleKey', '权限字符', null, 50], status(toggles), ...dates],
    columns: [['roleName', '角色名称'], ['roleKey', '权限字符'], ['roleSort', '排序'], ['dataScope', '数据范围'],
      ['status', '状态'], ['createTime', '创建时间']],
    states: toggles,
  },
  'monitor/operlog/index': {
    kind: 'logs', path: '/monitor/operlog/list', id: 'operId', permission: 'monitor:operlog:list',
    filters: [['title', '系统模块'], ['operName', '操作人员'], ['operIp', '操作 IP'], ['status', '状态', statusOptions(['成功', '失败'])]],
    columns: [['operId', '日志编号'], ['title', '系统模块'], ['requestMethod', '请求方法'], ['operName', '操作人员'],
      ['operIp', '操作 IP'], ['status', '状态'], ['operTime', '操作时间'], ['costTime', '耗时（毫秒）']],
    states: ['成功', '失败'],
  },
  'monitor/logininfor/index': {
    kind: 'logs', path: '/monitor/logininfor/list', id: 'infoId', permission: 'monitor:logininfor:list',
    filters: [['userName', '账号'], ['ipaddr', '登录 IP'], ['status', '状态', statusOptions(['成功', '失败'])]],
    columns: [['infoId', '日志编号'], ['userName', '账号'], ['ipaddr', '登录 IP'], ['browser', '浏览器'], ['os', '操作系统'],
      ['status', '状态'], ['msg', '提示'], ['loginTime', '登录时间']],
    states: ['成功', '失败'],
  },
}

export function flattenTree(nodes, labelKey = 'label', ancestors = []) {
  return (nodes || []).flatMap(node => {
    const path = [...ancestors, node[labelKey]]
    return [{ ...node, label: path.join(' / '), depth: ancestors.length }, ...flattenTree(node.children, labelKey, path)]
  })
}

export function formatValue(value) {
  if (value == null || value === '') return '—'
  if (Array.isArray(value)) return value.map(item => typeof item === 'object' ? item.name : item).join(' / ') || '—'
  if (typeof value === 'string' && /^\d{4}-\d\d-\d\dT\d\d:\d\d:\d\d/.test(value)) {
    return new Intl.DateTimeFormat('zh-CN', {
      timeZone: 'Asia/Shanghai', year: 'numeric', month: '2-digit', day: '2-digit',
      hour: '2-digit', minute: '2-digit', second: '2-digit', hour12: false,
    }).format(new Date(value))
  }
  return value
}
