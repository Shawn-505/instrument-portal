<script setup>
import { computed, ref, watch } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import LoadState from '../components/LoadState.vue'
import Modal from '../components/Modal.vue'
import AdminLogin from './AdminLogin.vue'
import PasswordForm from './PasswordForm.vue'
import AdminRecords from './AdminRecords.vue'
import AdminTree from './AdminTree.vue'
import AdminDepartments from './AdminDepartments.vue'
import { account, can, logout, menus, refreshSession, signedIn } from './session'
import { pages } from './pages'
import '../styles/admin.css'

const router = useRouter()
const route = useRoute()
const loading = ref(false)
const error = ref('')
const actionError = ref('')
const passwordOpen = ref(false)
const passwordSaved = ref(false)
const nodes = computed(() => {
  const result = []
  function visit(routes, path = '', parentTitle = '', parentHidden = false) {
    for (const node of routes) {
      if (typeof node.path !== 'string' || !/^\/?[A-Za-z0-9_/-]+$/.test(node.path)) continue
      const next = node.path.startsWith('/') ? node.path : path + '/' + node.path
      const title = node.meta?.title || node.name
      const hidden = parentHidden || node.hidden
      const component = node.component?.replace(/^\//, '')
      const page = Object.prototype.hasOwnProperty.call(pages, component) ? pages[component] : undefined
      if (page && can(page.permission)) result.push({ path: '/admin' + next, title, group: parentTitle, page, hidden })
      if (node.children) visit(node.children, next, title, hidden)
    }
  }
  visit(menus.value)
  return result
})
const current = computed(() => nodes.value.find(node => node.path === route.path))
const sidebar = computed(() => nodes.value.filter(node => !node.hidden))

async function initialize() {
  loading.value = true
  error.value = ''
  try { await refreshSession() }
  catch (failure) { if (signedIn.value) error.value = failure.message }
  finally { loading.value = false }
}
watch(signedIn, (value) => {
  actionError.value = ''
  passwordOpen.value = false
  if (value) {
    passwordSaved.value = false
    initialize()
  }
}, { immediate: true })
watch([sidebar, () => route.path], ([items, path]) => {
  if (path === '/admin' && items.length) router.replace(items[0].path)
}, { immediate: true })

async function signOut() {
  actionError.value = ''
  try {
    await logout()
    await router.replace('/admin')
  } catch (failure) { actionError.value = failure.message }
}

function passwordComplete() {
  passwordSaved.value = true
  router.replace('/admin')
}
</script>

<template>
  <div class="admin-body">
    <p v-if="!signedIn && passwordSaved" class="login-alert" role="status">密码已更新，请重新登录。</p>
    <AdminLogin v-if="!signedIn" />
    <LoadState v-else-if="loading || error || !account" :pending="loading" :error="error" @retry="initialize" />
    <div v-else-if="account.mustChangePassword" class="login-main force-password">
      <main><h1>修改密码</h1><PasswordForm required @complete="passwordComplete" />
        <button class="text-button" type="button" @click="signOut">退出登录</button><p v-if="actionError" role="alert">{{ actionError }}</p>
      </main>
    </div>
    <div v-else class="admin-shell">
      <aside class="sidebar">
        <RouterLink class="brand" to="/admin"><span class="brand-mark">仪</span><strong>仪表门户后台</strong></RouterLink>
        <nav aria-label="管理菜单">
          <template v-for="(node, index) in sidebar" :key="node.path">
            <p v-if="node.group && (index === 0 || sidebar[index - 1].group !== node.group)" class="side-group">{{ node.group }}</p>
            <RouterLink class="side-link" :to="node.path">{{ node.title }}</RouterLink>
          </template>
        </nav>
      </aside>
      <div>
        <div class="admin-top">
          <p>{{ current?.group || '管理后台' }} <span v-if="current"> / {{ current.title }}</span></p>
          <div class="actions"><span>{{ account.user.nickName || account.user.userName }}</span>
            <button class="button outline" type="button" @click="passwordOpen = true">修改密码</button>
            <RouterLink class="button outline" to="/">查看官网</RouterLink>
            <button class="button outline" type="button" @click="signOut">退出登录</button>
          </div>
        </div>
        <main class="admin-content">
          <p v-if="actionError" role="alert" class="editor-error">{{ actionError }}</p>
          <template v-if="current">
            <h1>{{ current.title }}</h1>
            <AdminDepartments v-if="current.page.kind === 'departments'" />
            <AdminTree v-else-if="current.page.tree" :key="current.path" :page="current.page" />
            <AdminRecords v-else :key="current.path" :page="current.page" />
          </template>
          <p v-else class="empty">{{ route.path === '/admin' ? '暂无可访问的菜单。' : '当前页面不可访问。' }}</p>
        </main>
      </div>
      <Modal :open="passwordOpen" title="修改密码" @close="passwordOpen = false"><PasswordForm @complete="passwordComplete" @cancel="passwordOpen = false" /></Modal>
    </div>
  </div>
</template>
