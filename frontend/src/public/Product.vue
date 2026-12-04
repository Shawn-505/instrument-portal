<script setup>
import { computed, ref, watch } from 'vue'
import { useRoute } from 'vue-router'
import { imagePath, publicApi } from '../api'
import LoadState from '../components/LoadState.vue'
import Modal from '../components/Modal.vue'
import { useLoad } from '../components/useLoad'
import placeholder from '../styles/assets/placeholder.webp'
import PageBanner from './PageBanner.vue'
import ProductCard from './ProductCard.vue'
import { catalogRoute, contactRoute } from './routes'

const route = useRoute()
const { data, error, pending, load } = useLoad(() => route.params.id, async (signal) =>
  (await publicApi('/products/' + route.params.id, { signal })).data)
const pictures = computed(() => data.value ? [
  imagePath(data.value.mainImageUrl) || placeholder,
  ...(data.value.detailImageUrls || []).map(url => imagePath(url)).filter(Boolean),
] : [])
const crumbs = computed(() => [
  { label: '产品中心', to: '/products' },
  ...(data.value?.categoryPath || []).map(node => ({ label: node.name, to: catalogRoute(node.id) })),
  { label: data.value?.name || '产品详情' },
])
const slide = ref(-1)
watch(() => route.params.id, () => { slide.value = -1 })
function move(step) { slide.value = (slide.value + step + pictures.value.length) % pictures.value.length }
const unavailable = computed(() => {
  if (error.value?.status !== 404) return ''
  const messages = { PRODUCT_UNPUBLISHED: '该产品已下架。', CATEGORY_UNAVAILABLE: '该产品所属分类暂不可用。' }
  return messages[error.value.reason] || '该产品不存在。'
})
</script>

<template>
  <PageBanner :items="crumbs" />
  <div class="wrap">
    <LoadState :pending="pending" :error="error && !unavailable ? '产品暂时无法加载。' : undefined" :empty="unavailable" @retry="load">
      <template #empty><RouterLink class="button outline" to="/products">返回产品中心</RouterLink></template>
      <template v-if="data">
        <section class="detail-head split">
          <button type="button" class="image-button" aria-label="放大产品主图" @click="slide = 0"><img :src="pictures[0]" :alt="data.name"></button>
          <div><h1>{{ data.name }}</h1><p>{{ data.subTitle }}</p><RouterLink class="button" :to="contactRoute(data)">立即咨询</RouterLink></div>
        </section>
        <section v-if="pictures.length > 1" class="section detail-images">
          <div class="section-head"><h2>产品详情</h2></div>
          <button v-for="(picture, index) in pictures.slice(1)" :key="index" class="image-button" type="button"
            :aria-label="'放大详情图 ' + (index + 1)" @click="slide = index + 1"><img :src="picture" :alt="data.name + '详情图 ' + (index + 1)" loading="lazy"></button>
        </section>
        <section v-if="data.relatedProducts?.length" class="section">
          <div class="section-head"><h2>相关产品</h2></div>
          <div class="cards"><ProductCard v-for="item in data.relatedProducts" :key="item.id" :product="item" /></div>
        </section>
        <div class="detail-cta"><strong>{{ data.name }}</strong><RouterLink class="button" :to="contactRoute(data)">立即咨询</RouterLink></div>
      </template>
    </LoadState>
  </div>
  <Modal :open="slide >= 0" :title="data?.name || '产品图片'" @close="slide = -1">
    <div @keydown.left.prevent="move(-1)" @keydown.right.prevent="move(1)">
      <img class="dialog-photo" :src="pictures[slide]" :alt="'产品图片 ' + (slide + 1)">
      <div v-if="pictures.length > 1" class="dialog-actions">
        <button class="button outline" type="button" @click="move(-1)">上一张</button><span>{{ slide + 1 }} / {{ pictures.length }}</span>
        <button class="button outline" type="button" @click="move(1)">下一张</button>
      </div>
    </div>
  </Modal>
</template>
