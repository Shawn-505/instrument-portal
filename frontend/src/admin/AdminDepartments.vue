<script setup>
import { computed, ref } from 'vue'
import LoadState from '../components/LoadState.vue'
import Modal from '../components/Modal.vue'
import { useLoad } from '../components/useLoad'
import { flattenTree, toggles } from './pages'
import { adminApi, can } from './session'

const path = '/system/dept'
const hasAdd = can('system:dept:add')
const hasEdit = can('system:dept:edit')
const { data, pending, error, load } = useLoad(() => path, async signal => (await adminApi(path + '/tree', { signal })).data)
const collapsed = ref(new Set())
const mode = ref('')
const selected = ref()
const draft = ref()
const busy = ref(false)
const failure = ref('')
const notice = ref('')
const all = computed(() => flattenTree(data.value, 'deptName'))

function openRows(nodes) {
  return nodes.map(node => ({
    ...node,
    hasChildren: node.children.length > 0,
    children: collapsed.value.has(node.deptId) ? [] : openRows(node.children),
  }))
}

const visible = computed(() => flattenTree(openRows(data.value || []), 'deptName'))
const parentOptions = computed(() => {
  const blocked = new Set(flattenTree(selected.value ? [selected.value] : [], 'deptName').map(row => row.deptId))
  return all.value.filter(row => !blocked.has(row.deptId) && (row.status === 0 || row.deptId === selected.value?.parentId))
})
const statusAction = computed(() => selected.value?.status === 0 ? '停用' : '启用')
const title = computed(() => mode.value === 'status' ? statusAction.value + '部门' : mode.value === 'edit' ? '编辑部门' : '新增部门')

function open(action, row, parentId = '0') {
  selected.value = action === 'create' ? undefined : all.value.find(node => node.deptId === row.deptId)
  draft.value = action === 'edit'
    ? { parentId: row.parentId, deptName: row.deptName, orderNum: row.orderNum }
    : { parentId, deptName: '', orderNum: 0 }
  failure.value = ''
  notice.value = ''
  mode.value = action
}

async function save() {
  if (busy.value) return
  busy.value = true
  failure.value = ''
  try {
    if (mode.value === 'create') {
      await adminApi(path, { method: 'POST', body: draft.value })
    } else if (mode.value === 'edit') {
      await adminApi(path + '/' + selected.value.deptId, { method: 'PUT', body: draft.value })
    } else {
      await adminApi(path + '/' + selected.value.deptId + '/status', {
        method: 'PUT', body: { status: selected.value.status === 0 ? 1 : 0 },
      })
    }
    collapsed.value.delete(draft.value.parentId)
    notice.value = title.value + '成功'
    mode.value = ''
    await load()
  } catch (problem) {
    failure.value = problem.message
  } finally {
    busy.value = false
  }
}
</script>

<template>
  <div class="admin-card">
    <div class="table-head">
      <div class="actions">
        <button v-if="hasAdd" type="button" class="button" :disabled="pending || !!error" @click="open('create')">新增部门</button>
        <button type="button" class="button outline" @click="collapsed = new Set()">全部展开</button>
        <button type="button" class="button outline" @click="collapsed = new Set(all.map(row => row.deptId))">全部收起</button>
      </div>
      <p v-if="notice" role="status">{{ notice }}</p>
    </div>
    <LoadState :pending="pending" :error="error?.message" :empty="!visible.length ? '暂无部门。' : ''" @retry="load">
      <div class="table-scroll"><table>
        <thead><tr><th>部门名称</th><th>排序</th><th>状态</th><th>操作</th></tr></thead>
        <tbody>
          <tr v-for="row in visible" :key="row.deptId">
            <td><span class="tree-indent" :style="{ paddingLeft: row.depth * 20 + 'px' }">
              <button v-if="row.hasChildren" type="button" class="cell-link"
                :aria-label="'展开或收起' + row.deptName" :aria-expanded="!collapsed.has(row.deptId)"
                @click="collapsed.has(row.deptId) ? collapsed.delete(row.deptId) : collapsed.add(row.deptId)">
                {{ collapsed.has(row.deptId) ? '+' : '−' }}
              </button>{{ row.deptName }}
            </span></td>
            <td>{{ row.orderNum }}</td>
            <td><span class="tag" :class="{ good: row.status === 0 }">{{ toggles[row.status] }}</span></td>
            <td><div class="actions">
              <button v-if="hasAdd && row.status === 0" type="button" class="cell-link" @click="open('create', null, row.deptId)">新增下级</button>
              <button v-if="hasEdit" type="button" class="cell-link" @click="open('edit', row)">编辑</button>
              <button v-if="hasEdit" type="button" class="cell-link" @click="open('status', row)">{{ row.status === 0 ? '停用' : '启用' }}</button>
            </div></td>
          </tr>
        </tbody>
      </table></div>
    </LoadState>
  </div>
  <Modal :open="!!mode" :title="title" :busy="busy" @close="mode = ''">
    <form class="editor-grid" @submit.prevent="save">
      <p v-if="mode === 'status'" class="form-wide">确定{{ statusAction }}「{{ selected.deptName }}」？</p>
      <template v-else>
        <label>部门名称<input v-model.trim="draft.deptName" required maxlength="30"></label>
        <label>上级部门<select v-model="draft.parentId">
          <option value="0">无上级部门</option>
          <option v-for="row in parentOptions" :key="row.deptId" :value="row.deptId">{{ row.label }}</option>
        </select></label>
        <label>排序<input v-model.number="draft.orderNum" type="number" min="0" max="2147483647" step="1" required></label>
        <p v-if="mode === 'edit' && draft.parentId !== selected.parentId" class="form-wide">
          调整上级会同步移动下级部门，并改变「本部门及以下」的数据范围。
        </p>
      </template>
      <p v-if="failure" class="editor-error" role="alert">{{ failure }}</p>
      <div class="editor-footer">
        <button type="button" class="button outline" :disabled="busy" @click="mode = ''">取消</button>
        <button class="button" :disabled="busy">{{ busy ? '正在提交…' : '确认' }}</button>
      </div>
    </form>
  </Modal>
</template>
