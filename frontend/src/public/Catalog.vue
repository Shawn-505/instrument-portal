<script setup>
import { computed, inject, onBeforeUnmount, ref, watch } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import { imagePath, publicApi } from '../api'
import LoadState from '../components/LoadState.vue'
import { useLoad } from '../components/useLoad'
import CategoryTree from './CategoryTree.vue'
import PageBanner from './PageBanner.vue'
import ProductCard from './ProductCard.vue'
import { catalogRoute, findCategoryPath } from './routes'

const route = useRoute()
const router = useRouter()
const categories = inject('publicCategories')
const categoryId = computed(() => typeof route.query.categoryId === 'string' ? route.query.categoryId : '')
const keyword = computed(() => typeof route.query.keyword === 'string' ? route.query.keyword.trim().slice(0, 100) : '')
const page = computed(() => /^[1-9]\d{0,7}$/.test(route.query.page || '') ? Number(route.query.page) : 1)
const path = computed(() => findCategoryPath(categories.data.value || [], categoryId.value))
const category = computed(() => path.value[path.value.length - 1])
const ancestors = computed(() => path.value.slice(0, -1).map(node => node.id))
const crumbs = computed(() => [
  { label: '产品中心', to: path.value.length ? '/products' : undefined },
  ...path.value.map((node, index) => ({ label: node.name, to: index < path.value.length - 1 ? catalogRoute(node.id, keyword.value) : undefined })),
])
const search = ref('')
const filterOpen = ref(false)
const extra = ref([])
const moreError = ref('')
const morePending = ref(false)
let moreRequest

function query(pageNum) { return { categoryId: categoryId.value, keyword: keyword.value, pageNum } }
const { data, pending, error, load } = useLoad(() => route.fullPath, async (signal) =>
  publicApi('/products', { query: query(page.value), signal }))
const lastPage = computed(() => Math.max(1, Math.ceil((data.value?.total || 0) / 12)))
watch([lastPage, data], () => {
  if (data.value && page.value > lastPage.value) router.replace(catalogRoute(categoryId.value, keyword.value, lastPage.value))
})
watch(() => route.fullPath, () => {
  search.value = keyword.value
  filterOpen.value = false
  extra.value = []
  moreError.value = ''
  moreRequest?.abort()
  moreRequest = undefined
  morePending.value = false
}, { immediate: true })
onBeforeUnmount(() => moreRequest?.abort())

async function more() {
  if (moreRequest) return
  const controller = new AbortController()
  moreRequest = controller
  morePending.value = true
  moreError.value = ''
  try {
    const result = await publicApi('/products', { query: query(page.value + extra.value.length + 1), signal: controller.signal })
    if (!controller.signal.aborted) extra.value = [...extra.value, result.data]
  } catch {
    if (!controller.signal.aborted) moreError.value = '下一页加载失败，请重试。'
  } finally {
    if (moreRequest === controller) {
      moreRequest = undefined
      morePending.value = false
    }
  }
}
</script>

<template>
  <PageBanner title="产品中心" description="按产品分类或名称查找所需仪表。" :items="crumbs" />
  <div class="wrap catalog-layout">
    <aside class="category-panel" :class="{ 'filter-open': filterOpen }" aria-label="产品分类">
      <h2>产品分类</h2>
      <div class="tree-row"><RouterLink :class="{ current: !categoryId }" to="/products">全部产品</RouterLink></div>
      <LoadState :pending="categories.pending.value" :error="categories.error.value && '分类暂时无法加载。'" @retry="categories.load">
        <CategoryTree :nodes="categories.data.value" :selected="categoryId" :ancestors="ancestors" :keyword="keyword" />
      </LoadState>
    </aside>
    <section>
      <div v-if="imagePath(category?.coverUrl)" class="category-cover"><img :src="imagePath(category.coverUrl)" :alt="category.name"></div>
      <div class="list-controls">
        <div><h2>{{ category?.name || '全部产品' }}</h2><p v-if="data" class="hint">共 {{ data.total }} 款产品</p></div>
        <button type="button" class="button outline mobile-filter" :aria-expanded="filterOpen" @click="filterOpen = !filterOpen">产品分类</button>
        <form class="search" role="search" @submit.prevent="router.push(catalogRoute(categoryId, search.trim()))">
          <input v-model="search" type="search" maxlength="100" aria-label="搜索产品" placeholder="搜索产品名称"><button>搜索</button>
        </form>
      </div>
      <LoadState :pending="pending" :error="error && error.status !== 404 ? '产品暂时无法加载。' : undefined"
        :empty="error?.status === 404 ? '该分类不存在或已停用。' : data?.data?.length === 0 ? (keyword ? '未找到相关产品。' : '暂无公开产品。') : ''" @retry="load">
        <template #empty><RouterLink class="button outline" to="/products">查看全部产品</RouterLink></template>
        <div class="cards">
          <ProductCard v-for="product in data?.data" :key="product.id" :product="product" />
          <template v-for="(group, index) in extra" :key="index"><ProductCard v-for="product in group" :key="product.id" :product="product" class="mobile-product" /></template>
        </div>
        <nav v-if="lastPage > 1" class="pagination" aria-label="产品分页">
          <RouterLink v-if="page > 1" class="button outline" :to="catalogRoute(categoryId, keyword, page - 1)">上一页</RouterLink>
          <span>第 {{ page }} / {{ lastPage }} 页</span>
          <RouterLink v-if="page < lastPage" class="button outline" :to="catalogRoute(categoryId, keyword, page + 1)">下一页</RouterLink>
        </nav>
        <div v-if="page + extra.length < lastPage" class="load-more">
          <p v-if="moreError" role="alert">{{ moreError }}</p>
          <button class="button outline" type="button" :disabled="morePending" @click="more">{{ morePending ? '正在加载…' : '加载更多' }}</button>
        </div>
      </LoadState>
    </section>
  </div>
</template>
