<script setup>
import { reactive, ref } from 'vue'
import { adminApi, clearSession } from './session'
const form = reactive({ oldPassword: '', newPassword: '', confirmation: '' })
const busy = ref(false)
const error = ref('')
const emit = defineEmits(['complete', 'cancel'])
defineProps({ required: Boolean })

async function save() {
  error.value = ''
  const groups = [/[a-z]/, /[A-Z]/, /[0-9]/, /[^a-zA-Z0-9]/]
  if (groups.filter(rule => rule.test(form.newPassword)).length < 3) {
    error.value = '新密码须包含大小写字母、数字、符号中的至少三类。'
    return
  }
  if (form.newPassword !== form.confirmation) {
    error.value = '两次输入的新密码不一致。'
    return
  }
  busy.value = true
  try {
    await adminApi('/system/user/profile/updatePwd', { method: 'PUT', body: { oldPassword: form.oldPassword, newPassword: form.newPassword } })
    emit('complete')
    clearSession()
  } catch (failure) {
    error.value = failure.message
  } finally {
    busy.value = false
  }
}
</script>

<template>
  <form class="login-card" @submit.prevent="save">
    <p v-if="required">首次使用或密码已重置。修改密码后请重新登录。</p>
    <label>当前密码<input v-model="form.oldPassword" type="password" required maxlength="20" autocomplete="current-password"></label>
    <label>新密码<input v-model="form.newPassword" type="password" required minlength="8" maxlength="20" autocomplete="new-password"></label>
    <label>确认新密码<input v-model="form.confirmation" type="password" required minlength="8" maxlength="20" autocomplete="new-password"></label>
    <p v-if="error" class="editor-error" role="alert">{{ error }}</p>
    <div class="actions"><button class="button" :disabled="busy">保存并重新登录</button><button v-if="!required" class="button outline" type="button" :disabled="busy" @click="emit('cancel')">取消</button></div>
  </form>
</template>
