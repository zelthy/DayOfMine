<script setup lang="ts">
import { reactive, ref } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import { useAuthStore } from '../stores/auth'
const form = reactive({ identity: '', password: '' })
const loading = ref(false)
const auth = useAuthStore()
const router = useRouter()
const route = useRoute()
async function submit() {
  if (loading.value) return
  loading.value = true
  try {
    await auth.login(form.identity, form.password)
    const redirect = String(route.query.redirect || '/dashboard')
    if (redirect.startsWith('/homepage/') && !redirect.startsWith('//')) window.location.assign(redirect)
    else await router.push(redirect.startsWith('/') && !redirect.startsWith('//') ? redirect : '/dashboard')
  } finally { loading.value = false }
}
</script>
<template>
  <div class="login-page">
    <section class="login-brand"><img class="brand-mark" src="/assets/DayOfMine-icon.svg" alt="DayOfMine 项目图标" /><p class="eyebrow">个人成长空间</p><h1>DayOfMine</h1><p>记录学习、求职与生活。</p></section>
    <section class="login-panel">
      <el-form class="login-card" :model="form" @submit.prevent="submit">
        <h2>登录工作台</h2>
        <el-form-item prop="identity" :rules="[{ required: true, message: '请输入用户名或邮箱' }]" hide-label><el-input v-model="form.identity" size="large" placeholder="用户名或邮箱" autocomplete="username" /></el-form-item>
        <el-form-item prop="password" :rules="[{ required: true, message: '请输入密码' }]" hide-label><el-input v-model="form.password" size="large" type="password" show-password placeholder="密码" autocomplete="current-password" @keyup.enter="submit" /></el-form-item>
        <el-button type="primary" size="large" :loading="loading" @click="submit">登录</el-button>
      </el-form>
    </section>
  </div>
</template>
