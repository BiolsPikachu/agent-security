<template>
  <div class="json-editor">
    <label v-if="label" class="field-label">{{ label }}</label>
    <textarea
      :value="modelValue"
      :rows="rows"
      class="json-textarea"
      @input="$emit('update:modelValue', $event.target.value)"
    />
  </div>
</template>

<script setup>
defineProps({
  modelValue: {
    type: String,
    default: ''
  },
  label: {
    type: String,
    default: ''
  },
  rows: {
    type: Number,
    default: 8
  }
});

defineEmits(['update:modelValue']);
</script>
