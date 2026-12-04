<script setup>
import { nextTick, onBeforeUnmount, ref, watch } from 'vue'
import dialogPolyfill from 'dialog-polyfill'
import 'dialog-polyfill/dist/dialog-polyfill.css'

const props = defineProps({ open: Boolean, title: String, busy: Boolean })
const emit = defineEmits(['close'])
const dialog = ref()

watch(() => props.open, async (open) => {
  await nextTick()
  const element = dialog.value
  if (!element || open !== props.open) return
  if (typeof element.showModal !== 'function') {
    element.classList.add('fixed')
    dialogPolyfill.registerDialog(element)
  }
  if (open && !element.open) element.showModal()
  if (!open && element.open) element.close()
}, { immediate: true })
onBeforeUnmount(() => { if (dialog.value?.open) dialog.value.close() })
</script>

<template>
  <dialog ref="dialog" :aria-label="title" @cancel.prevent="!busy && emit('close')">
    <div class="dialog-head">
      <h2>{{ title }}</h2>
      <button type="button" aria-label="关闭" :disabled="busy" @click="emit('close')">×</button>
    </div>
    <div v-if="open" class="dialog-content"><slot /></div>
  </dialog>
</template>
