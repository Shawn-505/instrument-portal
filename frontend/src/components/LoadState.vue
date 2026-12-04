<script setup>
defineProps({ pending: Boolean, error: String, empty: String })
defineEmits(['retry'])
</script>

<template>
  <p v-if="pending" class="empty" role="status">正在加载…</p>
  <div v-else-if="error" class="empty" role="alert">
    <p>{{ error }}</p>
    <button type="button" class="button outline" @click="$emit('retry')">重新加载</button>
  </div>
  <div v-else-if="empty" class="empty">
    <p>{{ empty }}</p>
    <slot name="empty" />
  </div>
  <slot v-else />
</template>
