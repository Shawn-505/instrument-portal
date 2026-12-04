<script setup>
defineProps({ title: String, description: String, items: { type: Array, default: () => [] } })
</script>

<template>
  <nav class="wrap crumbs" aria-label="面包屑">
    <RouterLink to="/">首页</RouterLink>
    <template v-for="item in items" :key="item.label">
      <span aria-hidden="true">/</span><RouterLink v-if="item.to" :to="item.to">{{ item.label }}</RouterLink>
      <span v-else aria-current="page">{{ item.label }}</span>
    </template>
    <template v-if="!items.length"><span aria-hidden="true">/</span><span aria-current="page">{{ title }}</span></template>
  </nav>
  <section v-if="title" class="page-banner">
    <div class="wrap"><h1>{{ title }}</h1><p v-if="description">{{ description }}</p></div>
  </section>
</template>
