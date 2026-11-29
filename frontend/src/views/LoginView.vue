<template>
  <div class="login">
    <h1>登录</h1>
    <p class="hint">页面占位 —— 等设计稿（design-ref）到位后按图实现。</p>
  </div>
</template>

<script setup>
// 待实现：
// 1. 表单：账号 / 密码 + 前端基础校验（密码强度以后端为准，前端只做提示）
// 2. 提交调用 authStore.doLogin()，成功后跳 query.redirect 或 /diaries
// 3. 演示账号一键填入
import { useAuthStore } from '@/stores/auth'

const auth = useAuthStore()
void auth
</script>

<style scoped>
.login {
  padding: 80px;
}
.hint {
  color: #999;
  font-size: 13px;
}
</style>
