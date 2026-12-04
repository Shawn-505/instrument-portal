<script setup>
import { ref, watchEffect } from 'vue'
import { catalogRoute } from './routes'
const props = defineProps({ nodes: Array, selected: String, ancestors: Array, keyword: String })
const expanded = ref(new Set())
watchEffect(() => {
  for (const id of props.ancestors || []) expanded.value.add(id)
})
function toggle(id) {
  if (expanded.value.has(id)) expanded.value.delete(id)
  else expanded.value.add(id)
}
</script>

<template>
  <ul class="tree">
    <li v-for="node in nodes" :key="node.id">
      <div class="tree-row">
        <RouterLink :class="{ current: node.id === selected }" :to="catalogRoute(node.id, keyword)">{{ node.name }}</RouterLink>
        <button v-if="node.children?.length" class="tree-toggle" type="button" :aria-label="'展开或收起' + node.name"
          :aria-expanded="expanded.has(node.id)" @click="toggle(node.id)">{{ expanded.has(node.id) ? '−' : '+' }}</button>
      </div>
      <CategoryTree v-if="node.children?.length && expanded.has(node.id)" :nodes="node.children" :selected="selected" :ancestors="ancestors" :keyword="keyword" />
    </li>
  </ul>
</template>
