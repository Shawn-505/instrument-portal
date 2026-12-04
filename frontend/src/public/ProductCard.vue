<script setup>
import { imagePath } from '../api'
import placeholder from '../styles/assets/placeholder.webp'
defineProps({ product: { type: Object, required: true }, mini: Boolean })
function usePlaceholder(event) {
  if (event.target.getAttribute('src') !== placeholder) event.target.src = placeholder
}
</script>

<template>
  <RouterLink :class="mini ? 'mini-product' : 'card'" :to="{ name: 'product', params: { id: product.id } }">
    <img :src="imagePath(product.mainImageUrl) || placeholder" :alt="product.name" loading="lazy"
      @error="usePlaceholder">
    <template v-if="mini"><strong>{{ product.name }}</strong><span>{{ product.subTitle }}</span></template>
    <div v-else class="card-body"><h3>{{ product.name }}</h3><p>{{ product.subTitle }}</p></div>
  </RouterLink>
</template>
