<template>
  <div>
    <h1>用户与权限</h1>
    <p class="hint">RBAC 管理占位 —— 等设计稿到位后按图实现。</p>
  </div>
</template>

<script setup>
// 待实现：
// 1. 角色列表 / 用户列表 / 权限矩阵三个页签
// 2. 权限矩阵：22 个权限码 × 4 个角色，保存后立即生效
// 3. ADMIN 的核心权限为内置锁定，不可取消（后端同样校验）
// 4. 所有写操作记入审计日志
</script>

<style scoped>
.hint {
  color: #999;
  font-size: 13px;
}
</style>
