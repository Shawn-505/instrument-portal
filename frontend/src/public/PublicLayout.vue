<script setup>
import { onMounted, onUnmounted, provide, ref, watch } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import { publicApi } from '../api'
import { useLoad } from '../components/useLoad'
import { catalogRoute, contactRoute } from './routes'

const route = useRoute()
const router = useRouter()
const keyword = ref('')
const mobileNav = ref(false)
const showTop = ref(false)
const categories = useLoad(() => route.path, async (signal) => (await publicApi('/categories', { signal })).data)
provide('publicCategories', categories)

watch(() => route.fullPath, () => {
  mobileNav.value = false
  keyword.value = typeof route.query.keyword === 'string' ? route.query.keyword : ''
}, { immediate: true })

function updateScroll() { showTop.value = window.scrollY > window.innerHeight }
function scrollTop() {
  window.scrollTo({ top: 0, behavior: matchMedia('(prefers-reduced-motion: reduce)').matches ? 'auto' : 'smooth' })
}
onMounted(() => window.addEventListener('scroll', updateScroll, { passive: true }))
onUnmounted(() => window.removeEventListener('scroll', updateScroll))
</script>

<template>
  <a class="skip-link" href="#main-content">跳到主要内容</a>
  <header class="header">
    <div class="wrap header-row">
      <RouterLink class="brand" to="/"><span class="brand-mark">仪</span><strong>仪表门户</strong></RouterLink>
      <nav id="site-nav" class="nav" :class="{ open: mobileNav }" aria-label="主要导航">
        <RouterLink to="/" :class="{ active: route.name === 'home' }">首页</RouterLink>
        <div class="nav-product">
          <RouterLink to="/products" :class="{ active: ['catalog', 'product'].includes(route.name) }">产品中心</RouterLink>
          <div v-if="categories.data.value?.length" class="mega">
            <div v-for="node in categories.data.value" :key="node.id">
              <RouterLink :to="catalogRoute(node.id)">{{ node.name }}</RouterLink>
              <RouterLink v-for="child in node.children" :key="child.id" :to="catalogRoute(child.id)">{{ child.name }}</RouterLink>
            </div>
          </div>
        </div>
        <RouterLink to="/about" :class="{ active: route.name === 'about' }">公司简介</RouterLink>
        <RouterLink to="/contact" :class="{ active: route.name === 'contact' }">联系我们</RouterLink>
      </nav>
      <div class="utilities">
        <form class="search" role="search" @submit.prevent="router.push(catalogRoute('', keyword.trim()))">
          <input v-model="keyword" type="search" aria-label="按产品名称搜索" placeholder="搜索产品名称" maxlength="100">
          <button aria-label="搜索产品">搜索</button>
        </form>
        <button type="button" class="icon-button menu-toggle" aria-controls="site-nav" :aria-expanded="mobileNav" @click="mobileNav = !mobileNav">菜单</button>
      </div>
    </div>
  </header>
  <main id="main-content" tabindex="-1"><RouterView /></main>
  <footer class="footer site-footer">
    <div class="wrap">
      <div class="footer-grid">
        <div><RouterLink class="brand" to="/"><span class="brand-mark">仪</span><strong>仪表门户</strong></RouterLink></div>
        <div><h3>快速导航</h3><RouterLink to="/products">产品中心</RouterLink><RouterLink to="/about">公司简介</RouterLink><RouterLink :to="contactRoute()">在线留言</RouterLink></div>
        <div><h3>联系信息</h3><RouterLink to="/contact">联系我们</RouterLink></div>
      </div>
    </div>
  </footer>
  <button v-show="showTop" class="button to-top" type="button" @click="scrollTop">回到顶部</button>
</template>
