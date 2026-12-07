<script setup>
import { computed, ref } from 'vue'
import Modal from '../components/Modal.vue'
import { useLoad } from '../components/useLoad'
import LoadState from '../components/LoadState.vue'
import AdminFields from './AdminFields.vue'
import AssetImage from './AssetImage.vue'
import UploadImages from './UploadImages.vue'
import { flattenTree, formatValue, messageStates, productStates, scopes, statusOptions, toggles } from './pages'
import { adminApi, can } from './session'

const props = defineProps({ page: Object, mode: String, rows: Array, categories: Array, departments: Array, roles: Array })
const emit = defineEmits(['close', 'saved'])
const { path, kind, id: idKey } = props.page
const row = props.rows[0]
const id = row?.[idKey]
const recordPath = id ? path + '/' + id : path
const draft = ref({})
const main = ref([])
const details = ref([])
const options = ref([])
const departments = ref([])
const file = ref()
const importResult = ref()
const busy = ref(false)
const uploads = ref(0)
const failure = ref('')
const duplicate = ref(false)
const action = props.mode
const editor = ['edit', 'create'].includes(action)
const detailsMode = ['detail', 'preview'].includes(action)
const labels = { create: '新增', edit: '编辑', detail: '查看详情', preview: '预览产品', remove: '确认删除', toggle: '更新状态',
  reset: '重置密码', handle: '处理留言', roles: '分配角色', scope: '设置数据范围', import: '导入用户' }
const editable = computed(() => !detailsMode && !importResult.value)

function selectOptions(items) { return items.map(item => ({ value: item.id, label: item.label, disabled: item.disabled })) }
function treeOptions(items) { return selectOptions(flattenTree(items)) }
function menuOptions(items) {
  return flattenTree(items).map(node => ({
    value: node.id, label: node.label, depth: node.depth, disabled: node.disabled,
    descendants: flattenTree(node.children).filter(child => !child.disabled).map(child => child.id),
  }))
}
const read = async () => (await adminApi(recordPath)).data
const { pending, error, load } = useLoad(() => action, async () => {
  const current = action === 'preview' ? (await adminApi(recordPath + '/preview')).data
    : (detailsMode || action === 'edit' || action === 'scope') ? await read() : row
  if (kind === 'products' && editor) {
    const data = current || { sortNum: 0 }
    draft.value = { ...data }
    main.value = data.mainAssetId ? [{ id: data.mainAssetId, url: data.mainImageUrl }] : []
    details.value = (data.detailAssetIds || []).map((assetId, index) => ({ id: assetId, url: data.detailImageUrls[index] }))
  } else if (kind === 'users' && editor) {
    const data = current || { status: 0, sex: 2, roleIds: [] }
    const available = [...props.roles]
    for (const [index, roleId] of (data.roleIds || []).entries()) {
      if (!available.some(role => role.value === roleId)) available.push({ value: roleId, label: data.roleNames?.[index] || roleId, disabled: true })
    }
    options.value = available
    draft.value = { ...data }
  } else if (action === 'roles') {
    const { data } = await adminApi(path + '/authRole/' + id)
    options.value = data.roles.map(role => ({ value: role.roleId, label: role.roleName, disabled: role.status !== 0 }))
    draft.value = { roleIds: data.roleIds }
  } else if (kind === 'roles' && (editor || action === 'scope')) {
    const data = current || { roleSort: 0, status: 0, dataScope: 1, menuIds: [], deptIds: [] }
    draft.value = { ...data, menuIds: data.menuIds || [], deptIds: data.deptIds || [] }
    if (action === 'scope') {
      const result = await adminApi(path + '/deptTree/' + id)
      departments.value = treeOptions(result.data.depts)
    } else if (action === 'edit') {
      const [menus, depts] = await Promise.all([
        adminApi('/system/menu/roleMenuTreeselect/' + id), adminApi(path + '/deptTree/' + id),
      ])
      options.value = menuOptions(menus.data.menus)
      departments.value = treeOptions(depts.data.depts)
    } else {
      if (can('system:menu:list')) options.value = menuOptions((await adminApi('/system/menu/treeselect?assignable=true')).data)
      departments.value = props.departments
    }
  } else if (action === 'handle') draft.value = { status: 1, handleRemark: '' }
  else draft.value = { ...current }
})

const fields = computed(() => {
  if (action === 'roles') return [['roleIds', '角色', 'checks', { options: options.value }]]
  if (action === 'handle') return [
    ['status', '处理状态', 'select', { required: true, options: statusOptions(messageStates).slice(1) }],
    ['handleRemark', '处理备注', 'textarea', { max: 200 }],
  ]
  if (kind === 'products') return [
    ['name', '产品名称', 'text', { min: 2, max: 100, required: true }],
    ['categoryId', '所属分类', 'select', { required: true, options: props.categories.filter(item => item.leaf) }],
    ['subTitle', '一句话说明', 'textarea', { max: 200 }],
    ['sortNum', '排序', 'number', { min: 0, max: 2147483647, required: true }],
    ['remark', '备注', 'textarea', { max: 200 }],
  ]
  if (kind === 'users') return [
    ['userName', '登录账号', 'text', { min: 4, max: 30, required: true, pattern: '[A-Za-z0-9_]{4,30}', disabled: !!id }],
    ...(!id ? [['password', '初始密码', 'password', { min: 8, max: 20, required: true }]] : []),
    ['nickName', '昵称', 'text', { min: 2, max: 30, required: true }],
    ['deptId', '部门', 'select', { options: props.departments, required: true }],
    ['phonenumber', '手机号', 'tel', { max: 11, pattern: '1[3-9][0-9]{9}' }],
    ['email', '邮箱', 'email', { max: 50 }],
    ['sex', '性别', 'select', { options: statusOptions(['男', '女', '未知']) }],
    ['status', '状态', 'select', { options: statusOptions(toggles) }],
    ['roleIds', '角色', 'checks', { options: options.value }],
    ['remark', '备注', 'textarea', { max: 200 }],
  ]
  const scopeFields = [
    ['dataScope', '数据范围', 'select', { required: true, options: scopes.map((label, index) => ({ label, value: index + 1 })) }],
    ...(draft.value.dataScope === 2 ? [['deptIds', '授权部门', 'checks', { options: departments.value }]] : []),
  ]
  if (action === 'scope') return scopeFields
  return [
    ['roleName', '角色名称', 'text', { min: 2, max: 30, required: true }],
    ['roleKey', '权限字符', 'text', { min: 2, max: 50, required: true, pattern: '[a-z0-9:]{2,50}' }],
    ['roleSort', '排序', 'number', { min: 0, max: 2147483647, required: true }],
    ['status', '状态', 'select', { options: statusOptions(toggles) }],
    ...scopeFields,
    ...(options.value.length ? [['menuIds', '菜单及按钮权限', 'tree-checks', { options: options.value }]] : []),
    ['remark', '备注', 'textarea', { max: 200 }],
  ]
})

const detailFields = computed(() => {
  if (kind === 'messages') return [
    ['guestName', '姓名'], ['maskedPhone', '联系电话'], ...(draft.value.phone ? [['phone', '完整电话']] : []), ['company', '公司名称'],
    ['productName', '咨询产品'], ['content', '留言内容'], ['status', '状态'], ['sourceType', '来源'], ['sourcePage', '来源页面'],
    ...(draft.value.submitIp ? [['submitIp', '提交 IP']] : []),
    ['createTime', '提交时间'], ['handleByName', '处理人'], ['handleTime', '处理时间'], ['handleRemark', '处理备注'],
  ]
  if (kind === 'products') return [['name', '产品名称'], ['categoryPath', '分类'], ['subTitle', '一句话说明'],
    ...(action === 'preview' ? [] : [['status', '状态'], ['remark', '备注'], ['publishedAt', '上架时间'], ['unpublishedAt', '下架时间']])]
  return [...props.page.columns, ...(kind === 'roles' ? [['userCount', '关联用户数量'], ['updateTime', '更新时间']] : []), ['remark', '备注']]
})
const nextState = kind === 'products' ? (row?.status === 1 ? 2 : 1) : 1 - row?.status
const toggleLabel = kind === 'products' ? (nextState === 1 ? '上架' : '下架') : toggles[nextState]
const names = computed(() => props.rows.map(item => item.name || item.roleName || item.nickName || item.guestName).filter(Boolean).join('、'))

function uploadBusy(value) { uploads.value += value ? 1 : -1 }
async function uploadAvatar(event) {
  const selected = event.target.files[0]
  if (!selected || busy.value) return
  if (selected.size > 2 * 1024 * 1024) {
    failure.value = '头像文件不能超过 2MB。'
    event.target.value = ''
    return
  }
  const body = new FormData()
  body.set('file', selected)
  uploadBusy(true)
  failure.value = ''
  try { draft.value.avatar = (await adminApi('/assets/avatars', { method: 'POST', body })).data.url }
  catch (problem) { failure.value = problem.message }
  finally { uploadBusy(false); event.target.value = '' }
}

async function writeEditor() {
  const body = Object.fromEntries(fields.value.map(([key]) => [key, draft.value[key]]))
  if (kind === 'products') {
    if (!main.value.length) throw new Error('请先上传产品主图。')
    body.mainAssetId = main.value[0].id
    body.detailAssetIds = details.value.map(image => image.id)
    body.confirmDuplicateName = duplicate.value
    if (id) body.version = draft.value.version
  }
  if (kind === 'users') {
    if (!body.roleIds?.length) throw new Error('请至少选择一个角色。')
    body.avatar = draft.value.avatar || ''
  }
  if (kind === 'roles') {
    body.menuIds = draft.value.menuIds
    body.deptIds = body.dataScope === 2 ? draft.value.deptIds : []
  }
  if (id && kind !== 'products') body[idKey] = id
  await adminApi(kind === 'products' ? recordPath : path, { method: id ? 'PUT' : 'POST', body })
}

async function save() {
  if (busy.value || uploads.value) return
  failure.value = ''
  busy.value = true
  const ids = props.rows.map(item => item[idKey])
  try {
    if (editor) await writeEditor()
    else if (action === 'toggle') {
      const endpoint = kind === 'products' ? recordPath + '/status' : path + '/changeStatus'
      const body = kind === 'products' ? { status: nextState, version: row.version } : { [idKey]: id, status: nextState }
      await adminApi(endpoint, { method: 'PUT', body })
    } else if (action === 'remove') {
      if (kind === 'messages' || (kind === 'products' && ids.length > 1)) await adminApi(path + '/batch-delete', { method: 'POST', body: { ids } })
      else await adminApi(path + '/' + ids.join(','), { method: 'DELETE' })
    } else if (action === 'disable') await adminApi(path + '/batch-disable', { method: 'POST', body: { ids } })
    else if (action === 'reset') await adminApi(path + '/resetPwd', { method: 'PUT', body: { userId: id } })
    else if (action === 'roles') {
      if (!draft.value.roleIds?.length) throw new Error('请至少选择一个角色。')
      await adminApi(path + '/authRole', { method: 'PUT', body: { userId: id, roleIds: draft.value.roleIds } })
    } else if (action === 'scope') {
      await adminApi(path + '/dataScope', { method: 'PUT', body: { roleId: id, dataScope: draft.value.dataScope, deptIds: draft.value.deptIds } })
    } else if (action === 'handle') {
      const { status, handleRemark } = draft.value
      if (ids.length === 1) await adminApi(recordPath + '/handling', { method: 'PUT', body: { status, handleRemark } })
      else await adminApi(path + '/batch-handle', { method: 'POST', body: { status, handleRemark, items: ids.map(id => ({ id })) } })
    } else if (action === 'import') {
      if (!file.value) throw new Error('请选择导入文件。')
      const body = new FormData()
      body.set('file', file.value)
      body.set('updateSupport', Boolean(draft.value.updateSupport))
      importResult.value = (await adminApi(path + '/importData', { method: 'POST', body })).data
      emit('saved', false)
      return
    }
    emit('saved')
  } catch (problem) {
    failure.value = problem.message
    if (problem.reason === 'DUPLICATE_PRODUCT_NAME') duplicate.value = true
  } finally { busy.value = false }
}
</script>

<template>
  <Modal open :title="labels[action] || '批量停用'" :busy="busy || uploads > 0" @close="emit('close')">
    <LoadState :pending="pending" :error="error?.message" @retry="load">
      <form class="editor-grid" @submit.prevent="save">
        <template v-if="detailsMode">
          <dl class="details"><template v-for="[key, label] in detailFields" :key="key"><dt>{{ label }}</dt>
            <dd>{{ key === 'status' ? page.states?.[draft.status] : key === 'dataScope' ? scopes[draft.dataScope - 1]
              : key === 'sourceType' ? ({ PRODUCT_DETAIL: '产品详情', CONTACT: '联系我们' }[draft[key]] || '—') : formatValue(draft[key]) }}</dd>
          </template></dl>
          <div v-if="kind === 'products'" class="form-wide detail-images">
            <AssetImage v-if="draft.mainImageUrl" :url="draft.mainImageUrl" :alt="draft.name" />
            <AssetImage v-for="(url, index) in draft.detailImageUrls" :key="url" :url="url" :alt="'详情图 ' + (index + 1)" />
          </div>
          <RouterLink v-if="kind === 'products' && row.status === 1" class="button outline" :to="{ name: 'product', params: { id } }" target="_blank" rel="noopener">打开官网详情</RouterLink>
        </template>
        <template v-else-if="editor || ['handle', 'roles', 'scope'].includes(action)">
          <p v-if="action === 'handle'" class="form-wide">将处理 {{ rows.length }} 条留言。</p>
          <AdminFields v-model="draft" :fields="fields" />
          <template v-if="editor && kind === 'products'">
            <UploadImages v-model="main" label="产品主图（必填）" purpose="PRODUCT_MAIN" @busy="uploadBusy" />
            <UploadImages v-model="details" label="详情图片（最多 20 张）" purpose="PRODUCT_DETAIL" :max="20" @busy="uploadBusy" />
          </template>
          <div v-if="editor && kind === 'users'" class="form-wide">
            <label>头像<input type="file" accept="image/jpeg,image/png" :disabled="uploads > 0 || busy" @change="uploadAvatar"></label>
            <div v-if="draft.avatar?.startsWith('/profile/')" class="actions">
              <img class="preview-image" :src="draft.avatar" alt="用户头像"><button class="cell-link" type="button" @click="draft.avatar = ''">移除头像</button>
            </div>
          </div>
        </template>
        <template v-else-if="action === 'import'">
          <template v-if="importResult">
            <p class="form-wide" role="status">新增 {{ importResult.inserted }} 行，更新 {{ importResult.updated }} 行，失败 {{ importResult.failed }} 行。</p>
            <ul v-if="importResult.errors?.length" class="form-wide"><li v-for="item in importResult.errors" :key="item.row">第 {{ item.row }} 行 · {{ item.message }}</li></ul>
          </template>
          <template v-else><label>导入工作簿<input type="file" accept=".xlsx" required @change="file = $event.target.files[0]"></label>
            <label class="check"><input v-model="draft.updateSupport" type="checkbox"> 更新已有账号</label></template>
        </template>
        <p v-else class="form-wide">确认{{ action === 'toggle' ? toggleLabel : action === 'remove' ? '删除' : action === 'reset' ? '重置密码' : '停用' }}「{{ names }}」？</p>
        <p v-if="failure" class="editor-error" role="alert">{{ failure }}</p>
        <div class="editor-footer">
          <button type="button" class="button outline" :disabled="busy || uploads > 0" @click="emit('close')">{{ editable ? '取消' : '关闭' }}</button>
          <button v-if="editable" class="button" :disabled="busy || uploads > 0">{{ busy ? '正在提交…' : duplicate ? '确认重名并保存' : '确认' }}</button>
        </div>
      </form>
    </LoadState>
  </Modal>
</template>
