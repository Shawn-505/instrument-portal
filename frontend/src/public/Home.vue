<script setup>
import { computed, inject } from 'vue'
import { imagePath, publicApi } from '../api'
import LoadState from '../components/LoadState.vue'
import { useLoad } from '../components/useLoad'
import ProductCard from './ProductCard.vue'
import plant from '../styles/assets/plant.webp'
import { catalogRoute, contactRoute } from './routes'

const categories = inject('publicCategories')
const { data, pending, error, load } = useLoad(() => true, async (signal) => (await publicApi('/home/product-groups', { signal })).data)
const covers = computed(() => Object.fromEntries((categories.data.value || []).map(node => [node.id, imagePath(node.coverUrl)])))
const industries = ['石油', '化工', '电力', '冶金', '水处理', '制药', '食品']
</script>

<template>
  <section class="hero">
    <div class="wrap hero-content">
      <p class="eyebrow">Industrial instrumentation</p>
      <h1>工业测量<br>与过程控制仪表</h1>
      <p class="description">面向温度、压力、流量与物位测量，提供仪表选型、显示控制及配套设备。</p>
      <div class="hero-actions"><RouterLink class="button" to="/products">浏览产品中心</RouterLink><RouterLink class="button outline" to="/contact">联系我们</RouterLink></div>
    </div>
    <span class="hero-caption">工业场景示意</span>
  </section>
  <section class="section tint"><div class="wrap">
    <div class="section-head"><div><h2>主营产品方向</h2><p>按测量对象浏览仪表及配套产品。</p></div><RouterLink class="button outline" to="/products">查看全部产品</RouterLink></div>
    <LoadState :pending="pending" :error="error && '产品暂时无法加载。'" :empty="data?.length === 0 ? '暂无公开产品。' : ''" @retry="load">
      <div class="directions">
        <article v-for="group in data" :key="group.categoryId" class="direction">
          <div class="direction-head"><h3><RouterLink :to="catalogRoute(group.categoryId)">{{ group.categoryName }}</RouterLink></h3></div>
          <RouterLink v-if="covers[group.categoryId]" class="category-cover" :to="catalogRoute(group.categoryId)"><img :src="covers[group.categoryId]" :alt="group.categoryName" loading="lazy"></RouterLink>
          <div class="mini-products"><ProductCard v-for="product in group.products" :key="product.id" :product="product" mini /></div>
        </article>
      </div>
    </LoadState>
  </div></section>
  <section class="section"><div class="wrap">
    <div class="section-head"><h2>企业实力</h2></div>
    <div class="strengths">
      <div v-for="label in ['成长年限', '资质认证', '知识产权', '服务客户']" :key="label" class="strength"><span>{{ label }}</span></div>
    </div>
  </div></section>
  <section class="section"><div class="wrap">
    <div class="section-head"><h2>应用领域</h2></div>
    <div class="industry-grid"><RouterLink v-for="item in industries" :key="item" class="industry" :to="{ name: 'about', hash: '#applications' }">{{ item }}</RouterLink></div>
  </div></section>
  <section class="section tint"><div class="wrap split">
    <img :src="plant" alt="工业车间示意图" loading="lazy">
    <div><h2>公司简介</h2><RouterLink class="button outline" to="/about">了解更多</RouterLink></div>
  </div></section>
  <section class="section"><div class="wrap">
    <div class="section-head"><h2>资质荣誉与合作客户</h2></div>
    <RouterLink class="button outline" :to="{ name: 'about', hash: '#credentials' }">查看企业资质栏目</RouterLink>
  </div></section>
  <section class="cta"><div class="wrap"><h2>联系技术与销售团队</h2><RouterLink class="button" :to="contactRoute()">在线留言</RouterLink></div></section>
</template>
