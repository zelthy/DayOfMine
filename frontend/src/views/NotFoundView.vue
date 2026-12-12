<template>
  <main class="not-found-page">
    <section class="not-found-card">
      <div class="not-found-code">404</div>
      <h1>这条成长路径还不存在</h1>
      <p>页面地址可能已变更，返回仪表盘继续今天的计划。</p>
      <el-button type="primary" @click="$router.push('/dashboard')">返回仪表盘</el-button>
    </section>
  </main>
</template>

<style scoped>
.not-found-page {
  min-height: 100dvh;
  display: grid;
  place-items: center;
  padding: 24px;
  background: #f3f5f8;
  color: #111318;
}
.not-found-card {
  width: min(420px, 100%);
  padding: 40px 32px;
  border-radius: 18px;
  border: 1px solid rgba(15, 23, 42, 0.08);
  background: #ffffff;
  box-shadow: 0 12px 32px -8px rgba(15, 23, 42, 0.08);
  text-align: center;
}
.not-found-code {
  font-size: 64px;
  font-weight: 800;
  line-height: 1;
  letter-spacing: -0.04em;
  color: #14171f;
  margin-bottom: 14px;
}
.not-found-card h1 {
  margin: 0 0 8px;
  font-size: 20px;
  font-weight: 650;
  color: #111318;
}
.not-found-card p {
  margin: 0 0 24px;
  font-size: 13.5px;
  line-height: 1.6;
  color: #6b7280;
}
</style>
