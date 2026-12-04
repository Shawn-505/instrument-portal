<script setup>
import { ref, watch } from 'vue'
import { imagePath } from '../api'
import { adminRequest } from './session'
const props = defineProps({ url: String, alt: { type: String, default: '' } })
const src = ref('')
const failed = ref(false)

watch(() => props.url, async (url, previous, cleanup) => {
  const controller = new AbortController()
  let localUrl
  cleanup(() => {
    controller.abort()
    if (localUrl) URL.revokeObjectURL(localUrl)
  })
  src.value = ''
  failed.value = false
  if (!imagePath(url, 'admin')) return
  try {
    const response = await adminRequest(url, { raw: true, signal: controller.signal })
    const blob = await response.blob()
    if (!blob.type.startsWith('image/')) throw new Error('响应不是图片')
    if (!controller.signal.aborted) {
      localUrl = URL.createObjectURL(blob)
      src.value = localUrl
    }
  } catch {
    if (!controller.signal.aborted) failed.value = true
  }
}, { immediate: true })
</script>

<template><img v-if="src" :src="src" :alt="alt"><span v-else-if="failed">图片读取失败</span></template>
