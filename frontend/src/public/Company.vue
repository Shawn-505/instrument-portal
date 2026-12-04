<script setup>
import PageBanner from './PageBanner.vue'
import { contactRoute } from './routes'
const sections = [
  ['overview', '企业概况'],
  ['history', '发展历程'],
  ['credentials', '资质荣誉'],
  ['applications', '应用领域'],
  ['facility', '企业文化与厂区实景'],
]
const industries = ['石油', '化工', '电力', '冶金', '水处理', '制药', '食品']
</script>

<template>
  <PageBanner title="公司简介" />
  <nav class="wrap anchors" aria-label="公司简介目录">
    <RouterLink v-for="[id, title] in sections" :key="id" :to="{ name: 'about', hash: '#' + id }">{{ title }}</RouterLink>
  </nav>
  <section v-for="[id, title] in sections" :id="id" :key="id" class="section anchor-section company-section">
    <div class="wrap">
      <div class="section-head"><h2>{{ title }}</h2></div>
      <div v-if="id === 'applications'" class="industry-grid"><span v-for="item in industries" :key="item" class="industry">{{ item }}</span></div>
    </div>
  </section>
  <section class="cta"><div class="wrap"><h2>联系技术与销售团队</h2><RouterLink class="button" :to="contactRoute()">在线留言</RouterLink></div></section>
</template>
