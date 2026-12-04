<script setup>
import { computed, ref, watch } from 'vue'
import LoadState from '../components/LoadState.vue'
import { useLoad } from '../components/useLoad'
import AssetImage from './AssetImage.vue'
import RecordEditor from './RecordEditor.vue'
import { flattenTree, formatValue, scopes } from './pages'
import { account, adminApi, adminRequest, can, download } from './session'

const props = defineProps({ page: { type: Object, required: true } })
const { kind, path, prefix, id } = props.page
const filters = ref({})
const applied = ref({})
const index = ref(1)
const size = ref(10)
const checked = ref([])
const dialog = ref()
const notice = ref('')
const actionError = ref('')
const fileBusy = ref(false)
const has = suffix => Boolean(prefix && can(prefix + ':' + suffix))
const options = useLoad(() => kind, async (signal) => {
  const categoryQuery = kind === 'products' && can('catalog:category:list')
    ? adminApi('/catalog/categories/tree', { signal })
    : Promise.resolve({ data: [] })
  const deptQuery = (kind === 'users' || kind === 'roles') && can('system:user:list')
    ? adminApi('/system/user/deptTree', { signal })
    : Promise.resolve({ data: [] })
  const roleQuery = kind === 'users' && can('system:role:query')
    ? adminApi('/system/role/optionselect', { signal })
    : Promise.resolve({ data: [] })
  const [categoryTree, deptTree, roles] = await Promise.all([categoryQuery, deptQuery, roleQuery])
  return {
    categories: flattenTree(categoryTree.data, 'name').map(node => ({
      value: node.id, label: node.label, disabled: node.status !== 0, leaf: node.nodeType === 'C',
    })),
    departments: flattenTree(deptTree.data).map(node => ({ value: node.id, label: node.label, disabled: node.disabled })),
    roles: roles.data.map(role => ({ value: role.roleId, label: role.roleName })),
  }
})
const { data, error, pending, load } = useLoad(() => [applied.value, index.value, size.value], async (signal) => {
  const query = { ...applied.value, pageNum: index.value, pageSize: size.value }
  return kind === 'logs'
    ? adminRequest(path, { query, signal })
    : adminApi(props.page.list || path, { query, signal })
})
const rows = computed(() => data.value?.data || data.value?.rows || [])
const total = computed(() => data.value?.total || 0)
const last = computed(() => Math.max(1, Math.ceil(total.value / size.value)))
const selection = computed(() => rows.value.filter(row => checked.value.includes(row[id])))
const selectionAllowed = computed(() => has('remove') || kind === 'messages' && has('handle') || kind === 'users' && has('edit'))
watch([index, size, applied], () => { checked.value = [] })
watch(data, (value) => { if (value && index.value > last.value) index.value = last.value })

function search() {
  const entries = Object.entries(filters.value).filter(([, value]) => value != null && value !== '')
  applied.value = Object.fromEntries(entries.map(([key, value]) => [key, typeof value === 'string' ? value.trim() : value]).filter(([, value]) => value !== ''))
  index.value = 1
}
function reset() { filters.value = {}; search() }
function selectable(row) {
  return !(kind === 'users' && (row.userId === '1' || row.userId === account.value.user.userId))
    && !(kind === 'roles' && row.roleId === '1')
}
function deletable(row) {
  return selectable(row) && (kind !== 'products' || row.status !== 1)
}
const selectableRows = computed(() => rows.value.filter(selectable))
function selectPage(value) { checked.value = value ? selectableRows.value.map(row => row[id]) : [] }
function open(mode, items = []) {
  notice.value = ''
  actionError.value = ''
  dialog.value = { mode, items }
}
async function updated(close = true) {
  if (close) dialog.value = undefined
  notice.value = '操作成功。'
  checked.value = []
  await load()
}
async function exportFile(template = false) {
  if (fileBusy.value) return
  actionError.value = ''
  fileBusy.value = true
  try {
    await download(path + (template ? '/importTemplate' : '/export'),
      template ? 'users-template.xlsx' : kind === 'users' ? 'users.xlsx' : 'messages.xlsx',
      template ? undefined : applied.value)
  } catch (failure) { actionError.value = failure.message }
  finally { fileBusy.value = false }
}
</script>

<template>
  <div class="admin-card">
    <form class="filters" @submit.prevent="search">
      <label v-for="[key, label, type, max] in page.filters" :key="key">{{ label }}
        <input v-if="!type || type === 'date'" v-model.trim="filters[key]" :type="type || 'search'" :maxlength="max">
        <select v-else v-model="filters[key]">
          <option :value="undefined">全部</option>
          <option v-for="option in typeof type === 'string' ? options.data.value?.[type] : type" :key="option.value" :value="option.value">{{ option.label }}</option>
        </select>
      </label>
      <div class="actions"><button class="button">查询</button><button class="button outline" type="button" @click="reset">重置</button></div>
    </form>
  </div>
  <p v-if="options.error.value" class="filter-error" role="alert">筛选选项加载失败。<button class="text-button" type="button" @click="options.load">重试</button></p>
  <div class="admin-card">
    <div class="table-head">
      <h2>查询结果</h2>
      <div class="actions">
        <button v-if="has('add')" class="button" :disabled="options.pending.value || !!options.error.value" type="button" @click="open('create')">新增</button>
        <button v-if="has('import')" class="button outline" :disabled="fileBusy" type="button" @click="exportFile(true)">下载导入模板</button>
        <button v-if="has('import')" class="button outline" type="button" @click="open('import')">导入</button>
        <button v-if="has('export') && (kind !== 'messages' || has('contact'))" class="button outline" :disabled="fileBusy" type="button" @click="exportFile()">导出</button>
        <button v-if="kind === 'users' && has('edit')" class="button outline" type="button" :disabled="!selection.length || selection.some(row => row.status === 1)" @click="open('disable', selection)">批量停用</button>
        <button v-if="kind === 'messages' && has('handle')" class="button outline" type="button" :disabled="!selection.length" @click="open('handle', selection)">批量处理</button>
        <button v-if="has('remove')" class="button outline" type="button" :disabled="!selection.length || !selection.every(deletable)" @click="open('remove', selection)">批量删除</button>
      </div>
    </div>
    <p v-if="actionError" class="editor-error filter-error" role="alert">{{ actionError }}</p>
    <p v-if="notice" class="filter-error" role="status">{{ notice }}</p>
    <LoadState :pending="pending" :error="error?.message" :empty="!rows.length ? '暂无匹配记录。' : ''" @retry="load">
      <div class="table-scroll"><table>
        <thead><tr>
          <th v-if="selectionAllowed"><input type="checkbox" aria-label="选择本页记录" :disabled="!selectableRows.length"
            :checked="checked.length > 0 && checked.length === selectableRows.length" @change="selectPage($event.target.checked)"></th>
          <th v-for="[key, label] in page.columns" :key="key" scope="col">{{ label }}</th>
          <th v-if="kind !== 'logs'" scope="col">操作</th>
        </tr></thead>
        <tbody><tr v-for="row in rows" :key="row[id]">
          <td v-if="selectionAllowed"><input v-model="checked" type="checkbox" :value="row[id]" :disabled="!selectable(row)" :aria-label="'选择记录 ' + row[id]"></td>
          <td v-for="[key] in page.columns" :key="key">
            <AssetImage v-if="key === 'mainImageUrl' && row[key]" :url="row[key]" class="thumb" :alt="row.name" />
            <span v-else-if="key === 'status'" class="tag" :class="{ good: page.states[Number(row.status)] === '已上架' || page.states[Number(row.status)] === '已处理' || page.states[Number(row.status)] === '启用' }">{{ page.states[Number(row.status)] || '—' }}</span>
            <span v-else-if="key === 'dataScope'">{{ scopes[row[key] - 1] }}</span>
            <span v-else class="ellipsis" :title="String(formatValue(row[key]))">{{ formatValue(row[key]) }}</span>
          </td>
          <td v-if="kind !== 'logs'"><div class="actions">
            <button v-if="has('query')" type="button" class="cell-link" @click="open('detail', [row])">详情</button>
            <button v-if="kind === 'products' && has('query')" type="button" class="cell-link" @click="open('preview', [row])">预览</button>
            <button v-if="has('edit') && has('query') && (kind === 'products' || row[id] !== '1')" type="button" class="cell-link"
              :disabled="options.pending.value || !!options.error.value" @click="open('edit', [row])">编辑</button>
            <button v-if="kind === 'products' && has(row.status === 1 ? 'unpublish' : 'publish')" type="button" class="cell-link" @click="open('toggle', [row])">{{ row.status === 1 ? '下架' : '上架' }}</button>
            <button v-if="['users', 'roles'].includes(kind) && has('edit') && selectable(row)" type="button" class="cell-link" @click="open('toggle', [row])">{{ row.status === 0 ? '停用' : '启用' }}</button>
            <button v-if="kind === 'users' && has('resetPwd') && selectable(row)" type="button" class="cell-link" @click="open('reset', [row])">重置密码</button>
            <button v-if="kind === 'users' && has('edit') && has('query') && selectable(row)" type="button" class="cell-link" @click="open('roles', [row])">分配角色</button>
            <button v-if="kind === 'roles' && has('edit') && has('query') && selectable(row)" type="button" class="cell-link" @click="open('scope', [row])">数据范围</button>
            <button v-if="kind === 'messages' && has('handle')" type="button" class="cell-link" @click="open('handle', [row])">处理</button>
            <button v-if="has('remove') && deletable(row)" type="button" class="cell-link danger" @click="open('remove', [row])">删除</button>
          </div></td>
        </tr></tbody>
      </table></div>
    </LoadState>
    <div class="table-pages" aria-label="分页">
      <span>共 {{ total }} 条</span>
      <select v-model="size" aria-label="每页条数" @change="index = 1"><option v-for="count in [10, 20, 50]" :key="count" :value="count">{{ count }} 条 / 页</option></select>
      <button class="button outline" type="button" :disabled="index <= 1 || pending" @click="index--">上一页</button>
      <span>{{ index }} / {{ last }}</span>
      <button class="button outline" type="button" :disabled="index >= last || pending" @click="index++">下一页</button>
    </div>
  </div>
  <RecordEditor v-if="dialog" :page="page" :mode="dialog.mode" :rows="dialog.items"
    :categories="options.data.value?.categories || []" :departments="options.data.value?.departments || []" :roles="options.data.value?.roles || []"
    @close="dialog = undefined" @saved="updated" />
</template>
