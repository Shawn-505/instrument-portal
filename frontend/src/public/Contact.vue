<script setup>
import { computed, onBeforeUnmount, reactive, ref, watch } from 'vue'
import { useRoute } from 'vue-router'
import { publicApi } from '../api'
import Modal from '../components/Modal.vue'
import PageBanner from './PageBanner.vue'

const route = useRoute()
const productId = computed(() => typeof route.query.productId === 'string' && /^[1-9]\d{0,18}$/.test(route.query.productId) ? route.query.productId : undefined)
const form = reactive({ guestName: '', phone: '', company: '', productName: '', content: '', captchaCode: '', privacyAccepted: false })
const errors = ref({})
const challenge = ref()
const captchaLoading = ref(false)
const captchaError = ref('')
const status = ref('')
const failure = ref('')
const busy = ref(false)
const privacyOpen = ref(false)
let expires
let currentChallenge
let consentVersion

watch(() => route.query.productName, (value) => {
  form.productName = typeof value === 'string' ? value.slice(0, 100) : ''
}, { immediate: true })
onBeforeUnmount(() => {
  clearTimeout(expires)
  currentChallenge?.abort()
})

async function refreshCaptcha() {
  if (captchaLoading.value) return
  const controller = new AbortController()
  currentChallenge = controller
  clearTimeout(expires)
  captchaLoading.value = true
  captchaError.value = ''
  challenge.value = undefined
  form.captchaCode = ''
  try {
    challenge.value = (await publicApi('/messages/captcha', { signal: controller.signal })).data
    if (consentVersion && consentVersion !== challenge.value.privacyVersion) form.privacyAccepted = false
    consentVersion = challenge.value.privacyVersion
    errors.value = { ...errors.value, captchaCode: undefined }
    expires = setTimeout(() => {
      challenge.value = undefined
      form.captchaCode = ''
      captchaError.value = '验证码已过期，请重新获取。'
    }, challenge.value.expiresIn * 1000)
  } catch (error) {
    if (!controller.signal.aborted) captchaError.value = error.status === 429 ? '获取验证码过于频繁，请稍后重试。' : '暂时无法获取验证码，请重试。'
  } finally {
    captchaLoading.value = false
  }
}

const fields = [
  { key: 'guestName', label: '姓名', max: 20, required: true },
  { key: 'phone', label: '联系电话', max: 20, required: true, type: 'tel', placeholder: '手机号或座机' },
  { key: 'company', label: '公司名称', max: 50 },
  { key: 'productName', label: '咨询产品', max: 100 },
]

async function submit() {
  if (busy.value) return
  const body = Object.fromEntries(Object.entries(form).map(([key, value]) => [key, typeof value === 'string' ? value.trim() : value]))
  const issues = {}
  if (body.guestName.length < 2) issues.guestName = '姓名至少填写 2 个字符。'
  const phone = body.phone.normalize('NFKC').replace(/[\s()-]/g, '').replace(/^\+86/, '')
  if (!/^(?:1[3-9]\d{9}|0[1-9]\d{1,2}[1-9]\d{6,7})$/.test(phone)) issues.phone = '请填写有效的手机号或座机号。'
  if (body.content.length < 10 || !/[\p{L}\p{N}]/u.test(body.content)) issues.content = '请填写至少 10 个字符的有效留言。'
  if (!challenge.value || !body.captchaCode) issues.captchaCode = '请获取并填写验证码。'
  if (!body.privacyAccepted) issues.privacyAccepted = '请阅读并确认隐私说明。'
  errors.value = issues
  status.value = ''
  failure.value = ''
  if (Object.keys(issues).length) return
  busy.value = true
  try {
    await publicApi('/messages', {
      method: 'POST',
      body: { ...body, productId: productId.value, captchaId: challenge.value.captchaId, privacyVersion: challenge.value.privacyVersion },
    })
    Object.assign(form, { guestName: '', phone: '', company: '', content: '', captchaCode: '', privacyAccepted: false })
    form.productName = typeof route.query.productName === 'string' ? route.query.productName.slice(0, 100) : ''
    clearTimeout(expires)
    challenge.value = undefined
    status.value = '留言已提交。'
  } catch (error) {
    if (error.reason === 'PRIVACY_VERSION_CHANGED') form.privacyAccepted = false
    const wait = error.data?.retryAfter
    failure.value = error.status >= 500 ? '留言服务暂时不可用，请稍后重试。'
      : error.message + (wait ? ' 请在 ' + wait + ' 秒后再试。' : '')
    if (error.data?.fields) errors.value = error.data.fields
    if (error.reason === 'CONTENT_REJECTED') errors.value.content = error.message
    if (error.status !== 429 && error.reason !== 'DUPLICATE_MESSAGE') await refreshCaptcha()
    else {
      clearTimeout(expires)
      challenge.value = undefined
      form.captchaCode = ''
    }
  } finally {
    busy.value = false
  }
}
</script>

<template>
  <PageBanner title="联系我们" description="获取选型支持、询价与到访信息。" />
  <section class="wrap section contact-layout">
    <div>
      <h2>联系方式</h2>
      <dl><div v-for="label in ['服务热线', '销售邮箱', '公司地址', '工作时间']" :key="label"><dt>{{ label }}</dt><dd>—</dd></div></dl>
      <h3>到访与交通</h3>
    </div>
    <div class="map empty-map" aria-label="公司地图"></div>
  </section>
  <section id="message" class="section tint anchor-section">
    <div class="wrap message-shell">
      <h2>在线留言</h2><p>说明产品及工况需求，方便销售团队跟进。</p>
      <form class="message-form" novalidate @submit.prevent="submit">
        <div v-for="field in fields" :key="field.key" class="field">
          <label :for="field.key">{{ field.label }} <span v-if="field.required" class="required">*</span></label>
          <input :id="field.key" v-model="form[field.key]" :type="field.type || 'text'" :placeholder="field.placeholder"
            :maxlength="field.max" :required="field.required" :aria-invalid="!!errors[field.key]" :aria-describedby="'error-' + field.key">
          <span :id="'error-' + field.key" class="field-error">{{ errors[field.key] }}</span>
        </div>
        <div class="field full">
          <label for="content">留言内容 <span class="required">*</span></label>
          <textarea id="content" v-model="form.content" required maxlength="500" :aria-invalid="!!errors.content" aria-describedby="content-error" />
          <span class="hint">{{ form.content.length }} / 500</span><span id="content-error" class="field-error">{{ errors.content }}</span>
        </div>
        <div class="field full">
          <label for="captchaCode">图形验证码 <span class="required">*</span></label>
          <div class="captcha-row">
            <input id="captchaCode" v-model="form.captchaCode" required maxlength="16" autocomplete="off"
              :aria-invalid="!!errors.captchaCode" aria-describedby="captcha-error">
            <button class="button outline" type="button" :disabled="busy || captchaLoading" :aria-label="challenge ? '刷新验证码' : '获取验证码'" @click="refreshCaptcha">
              <img v-if="challenge" class="captcha-image" :src="challenge.imageDataUrl" alt="验证码图片"><span v-else>{{ captchaLoading ? '正在获取…' : '获取验证码' }}</span>
            </button>
          </div>
          <span id="captcha-error" class="field-error">{{ errors.captchaCode || captchaError }}</span>
        </div>
        <div class="full">
          <label><input v-model="form.privacyAccepted" type="checkbox" required aria-describedby="privacy-error"> 我已阅读并同意</label>
          <button type="button" class="text-button" @click="privacyOpen = true">隐私说明</button>
          <div id="privacy-error" class="field-error">{{ errors.privacyAccepted }}</div>
        </div>
        <div class="full">
          <button class="button" :disabled="busy || captchaLoading">{{ busy ? '正在提交…' : '提交留言' }}</button>
          <p v-if="status" role="status" class="message-status">{{ status }}</p>
          <p v-if="failure" role="alert" class="field-error">{{ failure }}</p>
        </div>
      </form>
    </div>
  </section>
  <Modal :open="privacyOpen" title="隐私说明" @close="privacyOpen = false"><p>联系方式仅用于本次业务联系。</p></Modal>
</template>
