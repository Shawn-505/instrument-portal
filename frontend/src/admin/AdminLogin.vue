<script setup>
import { onMounted, reactive, ref } from 'vue'
import { anonymousAdmin, login } from './session'
const form = reactive({ username: '', password: '', code: '' })
const captcha = ref()
const error = ref('')
const captchaError = ref('')
const busy = ref(false)
const loading = ref(false)

async function refresh() {
  loading.value = true
  captchaError.value = ''
  captcha.value = undefined
  form.code = ''
  try {
    captcha.value = (await anonymousAdmin('/captchaImage')).data
  } catch (failure) {
    captchaError.value = failure.message
  } finally {
    loading.value = false
  }
}
onMounted(refresh)

async function submit() {
  if (busy.value || loading.value || !captcha.value) return
  busy.value = true
  error.value = ''
  try {
    await login({ username: form.username, password: form.password, ...(captcha.value.captchaEnabled ? { uuid: captcha.value.uuid, code: form.code } : {}) })
  } catch (failure) {
    error.value = failure.message
    form.password = ''
    if (captcha.value?.captchaEnabled) await refresh()
  } finally {
    busy.value = false
  }
}
</script>

<template>
  <div class="login">
    <div class="login-scene"><div class="brand"><span class="brand-mark">仪</span><strong>仪表门户</strong></div><h2>内容与业务管理</h2></div>
    <main class="login-main">
      <form class="login-card" @submit.prevent="submit">
        <h1>管理后台登录</h1>
        <label>账号<input v-model.trim="form.username" required minlength="4" maxlength="30" pattern="[A-Za-z0-9_]+" autocomplete="username"></label>
        <label>密码<input v-model="form.password" required maxlength="20" type="password" autocomplete="current-password"></label>
        <div v-if="captcha?.captchaEnabled" class="captcha-row">
          <label>验证码<input v-model.trim="form.code" required maxlength="16" autocomplete="off"></label>
          <button type="button" class="button outline" aria-label="刷新验证码" :disabled="busy" @click="refresh">
            <img class="captcha-image" :src="'data:image/jpeg;base64,' + captcha.img" alt="登录验证码">
          </button>
        </div>
        <p v-if="captchaError" role="alert" class="editor-error">{{ captchaError }} <button type="button" class="text-button" @click="refresh">重试</button></p>
        <p v-if="error" role="alert" class="editor-error">{{ error }}</p>
        <button class="button" :disabled="busy || loading || !captcha">{{ busy ? '正在登录…' : '登录' }}</button>
        <RouterLink class="text-link" to="/">返回官网</RouterLink>
      </form>
    </main>
  </div>
</template>
