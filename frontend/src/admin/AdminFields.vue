<script setup>
const model = defineModel({ type: Object, required: true })
defineProps({ fields: { type: Array, required: true } })

function toggleBranch(key, option, checked) {
  const selected = new Set(model.value[key] || [])
  for (const id of [option.value, ...option.descendants]) {
    if (checked) selected.add(id)
    else selected.delete(id)
  }
  model.value[key] = [...selected]
}
</script>

<template>
  <template v-for="[key, label, type, options = {}] in fields" :key="key">
    <fieldset v-if="type === 'tree-checks'" class="checks form-wide">
      <legend>{{ label }}</legend>
      <label v-for="option in options.options" :key="option.value" class="check" :style="{ paddingInlineStart: option.depth * 14 + 'px' }">
        <input type="checkbox" :checked="model[key]?.includes(option.value)" :disabled="option.disabled"
          @change="toggleBranch(key, option, $event.target.checked)"> {{ option.label }}
      </label>
    </fieldset>
    <fieldset v-else-if="type === 'checks'" class="checks form-wide">
      <legend>{{ label }}</legend>
      <label v-for="option in options.options" :key="option.value" class="check">
        <input v-model="model[key]" type="checkbox" :value="option.value" :disabled="option.disabled && !model[key]?.includes(option.value)"> {{ option.label }}
      </label>
    </fieldset>
    <label v-else :class="{ 'form-wide': type === 'textarea' }">{{ label }}
      <select v-if="type === 'select'" v-model="model[key]" :required="options.required" :disabled="options.disabled">
        <option v-if="model[key] == null || model[key] === ''" value="" disabled>请选择</option>
        <option v-for="option in options.options" :key="option.value" :value="option.value" :disabled="option.disabled && option.value !== model[key]">{{ option.label }}</option>
      </select>
      <textarea v-else-if="type === 'textarea'" v-model.trim="model[key]" :maxlength="options.max" :required="options.required" />
      <input v-else v-model="model[key]" :type="type" :min="type === 'number' ? options.min : undefined" :max="type === 'number' ? options.max : undefined"
        :minlength="type !== 'number' ? options.min : undefined" :maxlength="type !== 'number' ? options.max : undefined"
        :required="options.required" :disabled="options.disabled" :pattern="options.pattern" :autocomplete="type === 'password' ? 'new-password' : undefined">
    </label>
  </template>
</template>
