<script setup lang="ts">
withDefaults(
  defineProps<{
    title: string
    description?: string
    variant?: 'page' | 'compact'
  }>(),
  { description: '', variant: 'page' },
)
</script>

<template>
  <div :class="['app-empty', variant === 'compact' ? 'app-empty-compact' : 'app-empty-page']">
    <div v-if="$slots.icon" class="app-empty-icon" aria-hidden="true">
      <slot name="icon" />
    </div>
    <strong class="app-empty-title">{{ title }}</strong>
    <span v-if="description" class="app-empty-desc">{{ description }}</span>
    <div v-if="$slots.default" class="app-empty-actions">
      <slot />
    </div>
  </div>
</template>

<style scoped>
.app-empty {
  display: flex;
  flex-direction: column;
  align-items: center;
  justify-content: center;
  text-align: center;
  border-radius: 12px;
}

.app-empty-page {
  gap: 8px;
  padding: 36px 20px;
  border: 1px dashed rgba(20, 23, 31, 0.13);
  background: #fafbfc;
}

.app-empty-compact {
  gap: 4px;
  padding: 20px 14px;
  border: 1px dashed rgba(20, 23, 31, 0.1);
  background: #fafbfc;
}

.app-empty-icon {
  width: 36px;
  height: 36px;
  border-radius: 10px;
  background: #ffffff;
  border: 1px solid #e5e7eb;
  color: #7d8592;
  display: grid;
  place-items: center;
  margin-bottom: 4px;
}

.app-empty-title {
  font-size: 14.5px;
  font-weight: 600;
  color: #3f4550;
  line-height: 1.45;
}

.app-empty-compact .app-empty-title {
  font-size: 13px;
  font-weight: 500;
  color: #6b7280;
}

.app-empty-desc {
  font-size: 13px;
  color: #8c939d;
  line-height: 1.55;
}

.app-empty-compact .app-empty-desc {
  font-size: 12px;
}

.app-empty-actions {
  margin-top: 8px;
  display: inline-flex;
  align-items: center;
  gap: 8px;
}

.app-empty-compact .app-empty-actions {
  margin-top: 6px;
}
</style>
