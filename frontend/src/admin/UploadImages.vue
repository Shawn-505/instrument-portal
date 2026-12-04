<script setup>
import { ref } from 'vue'
import { adminApi } from './session'
import AssetImage from './AssetImage.vue'
const model = defineModel({ type: Array, required: true })
const props = defineProps({ purpose: String, label: String, max: { type: Number, default: 1 } })
const emit = defineEmits(['busy'])
const busy = ref(false)
const error = ref('')

function move(index, offset) {
  const items = [...model.value]
  const [image] = items.splice(index, 1)
  items.splice(index + offset, 0, image)
  model.value = items
}

async function upload(event) {
  const files = Array.from(event.target.files)
  event.target.value = ''
  error.value = ''
  if (!files.length || busy.value) return
  if (files.length > props.max - (props.max === 1 ? 0 : model.value.length)) {
    error.value = '图片数量超出上限。'
    return
  }
  if (files.some(file => !['image/jpeg', 'image/png'].includes(file.type) || file.size > 5 * 1024 * 1024)) {
    error.value = '请选择不超过 5 MB 的 JPG 或 PNG 图片。'
    return
  }
  busy.value = true
  emit('busy', true)
  try {
    let items = props.max === 1 ? [] : [...model.value]
    for (const file of files) {
      const body = new FormData()
      body.set('file', file)
      body.set('purpose', props.purpose)
      const { data } = await adminApi('/assets/images', { method: 'POST', body })
      items = [...items, { id: data.assetId, url: data.previewUrl }]
      model.value = items
    }
  } catch (failure) { error.value = failure.message }
  finally {
    busy.value = false
    emit('busy', false)
  }
}
</script>

<template>
  <div class="form-wide">
    <label>{{ label }}<input type="file" accept="image/jpeg,image/png" :multiple="max > 1" :disabled="busy" @change="upload"></label>
    <p v-if="busy" role="status">正在上传…</p><p v-if="error" class="editor-error" role="alert">{{ error }}</p>
    <div v-if="model.length" class="image-list">
      <div v-for="(image, index) in model" :key="image.id">
        <AssetImage :url="image.url" :alt="label + ' ' + (index + 1)" class="preview-image" />
        <div class="actions">
          <button v-if="max > 1" class="cell-link" type="button" :disabled="busy || index === 0" @click="move(index, -1)">前移</button>
          <button v-if="max > 1" class="cell-link" type="button" :disabled="busy || index === model.length - 1" @click="move(index, 1)">后移</button>
          <button class="cell-link danger" type="button" :disabled="busy" @click="model = model.filter(item => item.id !== image.id)">移除</button>
        </div>
      </div>
    </div>
  </div>
</template>
