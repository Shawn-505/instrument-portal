import { onScopeDispose, ref, shallowRef, watch } from 'vue'

export function useLoad(source, fetchData) {
  const data = shallowRef()
  const error = shallowRef()
  const pending = ref(false)
  let active

  async function load() {
    active?.abort()
    const controller = new AbortController()
    active = controller
    pending.value = true
    error.value = undefined
    try {
      const result = await fetchData(controller.signal)
      if (!controller.signal.aborted) data.value = result
    } catch (failure) {
      if (!controller.signal.aborted) error.value = failure
    } finally {
      if (!controller.signal.aborted) pending.value = false
    }
  }

  watch(source, () => {
    data.value = undefined
    load()
  }, { immediate: true })
  onScopeDispose(() => active?.abort())
  return { data, error, pending, load }
}
