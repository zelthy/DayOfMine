<script setup lang="ts">
import type { Component } from 'vue'
import { Delete, View } from '@element-plus/icons-vue'
import PencilIcon from './PencilIcon.vue'

type ActionKind = 'detail' | 'edit' | 'delete'

const props = withDefaults(defineProps<{ kind: ActionKind; compact?: boolean }>(), { compact: false })
const emit = defineEmits<{ click: [event: MouseEvent] }>()

const labels: Record<ActionKind, string> = { detail: '详情', edit: '编辑', delete: '删除' }
const icons: Record<ActionKind, Component> = { detail: View, edit: PencilIcon, delete: Delete }
</script>

<template>
  <button
    type="button"
    :class="['action-button', `action-button--${props.kind}`, { 'action-button--icon': props.compact }]"
    :aria-label="labels[props.kind]"
    @click.stop="emit('click', $event)"
  >
    <el-icon :size="14" aria-hidden="true"><component :is="icons[props.kind]" /></el-icon>
    <span v-if="!props.compact">{{ labels[props.kind] }}</span>
  </button>
</template>
