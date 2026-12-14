<template>
  <div class="page" style="display: flex; align-items: center; justify-content: center; min-height: 70vh">
    <div class="card card-pad" style="text-align: center; max-width: 440px">
      <div style="font-size: 64px; font-weight: 800; color: #2563eb">404</div>
      <h2 style="margin: 8px 0">页面不存在</h2>
      <p class="muted">你访问的页面可能已被移除，或地址输入有误。</p>
      <el-button type="primary" @click="$router.push('/dashboard')">返回工作台</el-button>
    </div>
  </div>
</template>
