<script setup>
import { computed, ref } from 'vue'
import LoadState from '../components/LoadState.vue'
import Modal from '../components/Modal.vue'
import { useLoad } from '../components/useLoad'
import AdminFields from './AdminFields.vue'
import UploadImages from './UploadImages.vue'
import { formatValue, statusOptions, toggles } from './pages'
import { adminApi, can, refreshSession } from './session'

const props = defineProps({ page: { type: Object, required: true } })
const category = props.page.tree === 'category'
const path = category ? '/catalog/categories' : '/system/menu'
const prefix = category ? 'catalog:category:' : 'system:menu:'
const idKey = category ? 'id' : 'menuId'
const nameKey = category ? 'name' : 'menuName'
const typeKey = category ? 'nodeType' : 'menuType'
const types = [{ value: 'M', label: '目录' }, { value: 'C', label: category ? '分类' : '菜单' }, ...(!category ? [{ value: 'F', label: '按钮' }] : [])]
const { data, pending, error, load } = useLoad(() => path, async (signal) =>
  (await adminApi(path + (category ? '/tree' : '/list'), { signal })).data)
const all = computed(() => {
  const rows = category ? (data.value || []).flatMap(function collect(node) { return [node, ...(node.children || []).flatMap(collect)] }) : data.value || []
  const parents = new Map(rows.map(row => [row[idKey], row]))
  function label(row, seen = new Set()) {
    if (!row || seen.has(row[idKey])) return ''
    seen.add(row[idKey])
    return [label(parents.get(row.parentId), seen), row[nameKey]].filter(Boolean).join(' / ')
  }
  return rows.map(row => ({ ...row, label: label(row) }))
})
const keyword = ref('')
const statusFilter = ref('')
const collapsed = ref(new Set())
const visible = computed(() => {
  const matches = new Set()
  const active = keyword.value.trim() || statusFilter.value !== ''
  const index = new Map(all.value.map(row => [row[idKey], row]))
  if (active) {
    for (const item of all.value) {
      if (!item[nameKey].toLowerCase().includes(keyword.value.trim().toLowerCase()) ||
        (statusFilter.value !== '' && item.status !== statusFilter.value)) continue
      let row = item
      while (row && !matches.has(row[idKey])) {
        matches.add(row[idKey])
        row = index.get(row.parentId)
      }
    }
  }
  const groups = new Map()
  for (const row of all.value) {
    const parent = index.has(row.parentId) ? row.parentId : '0'
    if (!groups.has(parent)) groups.set(parent, [])
    groups.get(parent).push(row)
  }
  function branch(parent, depth = 0) {
    return (groups.get(parent) || []).filter(row => !active || matches.has(row[idKey])).flatMap(row => {
      const id = row[idKey]
      const children = active || !collapsed.value.has(id) ? branch(id, depth + 1) : []
      return [{ ...row, depth, hasChildren: groups.has(id) }, ...children]
    })
  }
  return branch('0')
})
const mode = ref('')
const selected = ref()
const draft = ref({})
const cover = ref([])
const position = ref('')
const busy = ref(false)
const uploading = ref(false)
const failure = ref('')
const notice = ref('')
const moveTarget = ref(null)
const dragged = ref('')
const dropTarget = ref('')
const canEdit = computed(() => can(prefix + 'edit'))
const filtering = computed(() => Boolean(keyword.value.trim()) || statusFilter.value !== '')

const fields = computed(() => {
  const shared = [
    [nameKey, category ? '分类名称' : '菜单名称', 'text', { required: true, max: 50 }],
    [typeKey, '节点类型', 'select', { required: true, options: types }],
    ['orderNum', '排序', 'number', { min: 0, max: 2147483647, required: true }],
    ['icon', '图标', 'text', { max: 100 }],
  ]
  if (category) return [...shared, ['remark', '备注', 'textarea', { max: 200 }]]
  return [...shared,
    ['path', '路由地址', 'text', { max: 200 }], ['component', '组件路径', 'text', { max: 255 }],
    ['perms', '权限标识', 'text', { max: 100 }], ['isCache', '路由缓存', 'select', { options: statusOptions(['缓存', '不缓存']) }],
    ['visible', '菜单显示', 'select', { options: statusOptions(['显示', '隐藏']) }], ['status', '状态', 'select', { options: statusOptions(toggles) }],
  ]
})

function canParent(row) { return category ? row[typeKey] === 'M' : row[typeKey] !== 'F' }

function open(action, row, parentId = '0') {
  mode.value = action
  selected.value = row
  failure.value = ''
  notice.value = ''
  moveTarget.value = null
  position.value = ''
  cover.value = row?.coverAssetId ? [{ id: row.coverAssetId, url: row.coverUrl }] : []
  draft.value = row ? { ...row } : { parentId, [typeKey]: 'M', orderNum: 0, status: 0, visible: 0, isCache: 1 }
}

function isDescendant(target, source) {
  const index = new Map(all.value.map(row => [row[idKey], row]))
  const seen = new Set()
  while (target && !seen.has(target[idKey])) {
    if (target[idKey] === source[idKey]) return true
    seen.add(target[idKey])
    target = index.get(target.parentId)
  }
  return false
}

const possibleTargets = computed(() => all.value.filter(row => !selected.value || !isDescendant(row, selected.value)))

function destination(source, target, placement) {
  const parentId = !target ? '0' : placement === 'inside' ? target[idKey] : target.parentId
  const siblings = all.value.filter(row => row.parentId === parentId && row[idKey] !== source[idKey]).map(row => row[idKey])
  const at = target && placement !== 'inside' ? siblings.indexOf(target[idKey]) + (placement === 'after' ? 1 : 0) : siblings.length
  siblings.splice(Math.max(0, at), 0, source[idKey])
  return { targetParentId: parentId, orderedIds: siblings }
}

function drop(event, target) {
  const source = all.value.find(row => row[idKey] === dragged.value)
  dragged.value = ''
  dropTarget.value = ''
  if (!source || isDescendant(target, source)) return
  const box = event.currentTarget.getBoundingClientRect()
  const offset = (event.clientY - box.top) / box.height
  const placement = offset < 0.3 ? 'before' : offset > 0.7 ? 'after' : canParent(target) ? 'inside' : 'after'
  open('move', source)
  moveTarget.value = target
  position.value = placement
}

async function save() {
  if (busy.value || uploading.value) return
  busy.value = true
  failure.value = ''
  const id = selected.value?.[idKey]
  const base = id ? path + '/' + id : path
  try {
    if (mode.value === 'remove') await adminApi(base, { method: 'DELETE' })
    else if (mode.value === 'status') await adminApi(base + '/status', { method: 'PUT', body: { status: 1 - selected.value.status } })
    else if (mode.value === 'move') {
      if (!position.value) throw new Error('请选择移动位置。')
      if (position.value !== 'inside' && !moveTarget.value) throw new Error('请选择目标节点。')
      if (position.value === 'inside' && moveTarget.value && !canParent(moveTarget.value)) throw new Error('目标节点不能包含子节点。')
      await adminApi(base + '/position', { method: 'PUT', body: destination(selected.value, moveTarget.value, position.value) })
    } else {
      const body = Object.fromEntries(fields.value.map(([key]) => [key, draft.value[key]]))
      if (category) body.coverAssetId = cover.value[0]?.id || null
      if (!category || !id) body.parentId = draft.value.parentId
      if (!category && id) body.menuId = id
      await adminApi(category ? base : path, { method: id ? 'PUT' : 'POST', body })
    }
    mode.value = ''
    notice.value = '操作成功。'
    await load()
    if (!category) {
      try { await refreshSession() }
      catch { notice.value = '操作已保存，菜单暂未刷新。' }
    }
  } catch (problem) { failure.value = problem.message }
  finally { busy.value = false }
}
</script>

<template>
  <div class="admin-card">
    <div class="filters">
      <label>节点名称<input v-model="keyword" type="search" maxlength="50" placeholder="搜索名称并显示完整路径"></label>
      <label>状态<select v-model="statusFilter"><option value="">全部</option><option v-for="option in statusOptions(toggles)" :key="option.value" :value="option.value">{{ option.label }}</option></select></label>
      <div class="actions"><button v-if="can(prefix + 'add')" type="button" class="button" @click="open('create')">新增节点</button>
        <button type="button" class="button outline" @click="collapsed = new Set()">全部展开</button>
        <button type="button" class="button outline" @click="collapsed = new Set(all.map(row => row[idKey]))">全部收起</button>
      </div>
    </div>
    <p v-if="notice" class="filter-error" role="status">{{ notice }}</p>
    <LoadState :pending="pending" :error="error?.message" :empty="!visible.length ? '暂无匹配节点。' : ''" @retry="load">
      <div class="table-scroll"><table>
        <thead><tr><th>名称</th><th>类型</th><th>排序</th><th v-if="!category">路由 / 权限</th><th>状态</th><th>操作</th></tr></thead>
        <tbody><tr v-for="row in visible" :key="row[idKey]" :data-node="row[idKey]" :draggable="canEdit" :data-drop="dropTarget === row[idKey] ? 'inside' : undefined"
          @dragstart="dragged = row[idKey]; $event.dataTransfer.setData('text/plain', row[idKey])" @dragend="dragged = ''; dropTarget = ''"
          @dragover="dragged && $event.preventDefault()" @dragenter="dragged && (dropTarget = row[idKey])" @drop.prevent="drop($event, row)">
          <td><span class="tree-indent" :style="{ paddingLeft: row.depth * 20 + 'px' }" :title="row.label">
            <button v-if="row.hasChildren && !filtering" class="cell-link" type="button" :aria-expanded="!collapsed.has(row[idKey])"
              :aria-label="'展开或收起' + row[nameKey]" @click="collapsed.has(row[idKey]) ? collapsed.delete(row[idKey]) : collapsed.add(row[idKey])">{{ collapsed.has(row[idKey]) ? '+' : '−' }}</button>
            {{ row[nameKey] }}</span></td>
          <td>{{ types.find(type => type.value === row[typeKey])?.label }}</td><td>{{ row.orderNum }}</td>
          <td v-if="!category">{{ formatValue(row.perms || row.path) }}</td>
          <td><span class="tag" :class="{ good: row.status === 0 }">{{ toggles[row.status] }}</span></td>
          <td><div class="actions">
            <button v-if="can(prefix + 'query')" type="button" class="cell-link" @click="open('detail', row)">详情</button>
            <button v-if="canEdit" type="button" class="cell-link" @click="open('edit', row)">编辑</button>
            <button v-if="canEdit" type="button" class="cell-link" @click="open('move', row)">移动</button>
            <button v-if="can(prefix + 'add') && canParent(row)" type="button" class="cell-link" @click="open('create', null, row[idKey])">新增子节点</button>
            <button v-if="category && can(prefix + 'status')" type="button" class="cell-link" @click="open('status', row)">{{ row.status === 0 ? '停用' : '启用' }}</button>
            <button v-if="can(prefix + 'remove')" type="button" class="cell-link danger" @click="open('remove', row)">删除</button>
          </div></td>
        </tr></tbody>
      </table></div>
    </LoadState>
  </div>
  <Modal :open="!!mode" :title="({ create: '新增节点', edit: '编辑节点', move: '移动节点', status: '更新状态', remove: '删除节点', detail: '节点详情' })[mode]" :busy="busy || uploading" @close="mode = ''">
    <form class="editor-grid" @submit.prevent="save">
      <template v-if="mode === 'create' || mode === 'edit'">
        <label v-if="mode === 'create'">上级节点<select v-model="draft.parentId"><option value="0">根节点</option><option v-for="row in all.filter(canParent)" :key="row[idKey]" :value="row[idKey]">{{ row.label }}</option></select></label>
        <AdminFields v-model="draft" :fields="fields" />
        <UploadImages v-if="category" v-model="cover" purpose="CATEGORY_COVER" label="分类封面" @busy="uploading = $event" />
      </template>
      <template v-else-if="mode === 'move'">
        <label>目标节点<select v-model="moveTarget"><option :value="null">根节点</option><option v-for="row in possibleTargets" :key="row[idKey]" :value="row">{{ row.label }}</option></select></label>
        <label>移动位置<select v-model="position" required><option value="" disabled>请选择</option><option value="inside" :disabled="moveTarget && !canParent(moveTarget)">移入末尾</option><option value="before" :disabled="!moveTarget">移到目标前</option><option value="after" :disabled="!moveTarget">移到目标后</option></select></label>
      </template>
      <dl v-else-if="mode === 'detail'" class="details"><dt>节点路径</dt><dd>{{ selected.label }}</dd><template v-for="[key, label] in fields" :key="key"><dt>{{ label }}</dt><dd>{{ formatValue(selected[key]) }}</dd></template></dl>
      <p v-else class="form-wide">确认{{ mode === 'remove' ? '删除' : selected?.status === 0 ? '停用' : '启用' }}「{{ selected?.[nameKey] }}」？</p>
      <p v-if="failure" class="editor-error" role="alert">{{ failure }}</p>
      <div class="editor-footer"><button type="button" class="button outline" :disabled="busy || uploading" @click="mode = ''">{{ mode === 'detail' ? '关闭' : '取消' }}</button>
        <button v-if="mode !== 'detail'" class="button" :disabled="busy || uploading">{{ busy ? '正在提交…' : '确认' }}</button>
      </div>
    </form>
  </Modal>
</template>
