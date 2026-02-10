<template>
  <section class="glow-card" :class="variantClass">
    <header v-if="title || $slots.header" class="glow-card-header">
      <h3 v-if="title" class="glow-card-title">{{ title }}</h3>
      <slot name="header" />
    </header>
    <div class="glow-card-body">
      <slot />
    </div>
  </section>
</template>

<script setup>
import { computed } from 'vue';

const props = defineProps({
  title: {
    type: String,
    default: ''
  },
  variant: {
    type: String,
    default: 'default'
  }
});

const variantClass = computed(() => `glow-card--${props.variant}`);
</script>
