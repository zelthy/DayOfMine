<script setup lang="ts">
import { computed, type Component } from 'vue'
import { Delete, View } from '@element-plus/icons-vue'
import PencilIcon from './PencilIcon.vue'

type ActionKind = 'detail' | 'edit' | 'delete'

const props = withDefaults(
  defineProps<{ kind: ActionKind; compact?: boolean; label?: string }>(),
  { compact: false, label: '' },
)
const emit = defineEmits<{ click: [event: MouseEvent] }>()

const defaultLabels: Record<ActionKind, string> = { detail: '详情', edit: '编辑', delete: '删除' }
const icons: Record<ActionKind, Component> = { detail: View, edit: PencilIcon, delete: Delete }
const resolvedLabel = computed(() => props.label || defaultLabels[props.kind])
</script>

<template>
  <button
    type="button"
    :class="['action-button', `action-button--${props.kind}`, { 'action-button--icon': props.compact }]"
    :aria-label="resolvedLabel"
    :title="props.compact ? resolvedLabel : undefined"
    @click.stop="emit('click', $event)"
  >
    <el-icon :size="14" aria-hidden="true"><component :is="icons[props.kind]" /></el-icon>
    <span v-if="!props.compact">{{ resolvedLabel }}</span>
  </button>
</template>
