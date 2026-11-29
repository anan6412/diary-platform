<template>
  <div>
    <h1>审核台</h1>
    <p class="hint">审核队列占位 —— 等设计稿到位后按图实现。</p>
  </div>
</template>

<script setup>
// 待实现：
// 1. 待审核队列（仅 diary:audit 权限可见）
// 2. 详情预览 + 通过 / 驳回（驳回必须选理由），操作写 diary_audit_record
// 3. 状态机非法跳转后端返回 409，前端要给出明确提示而不是白屏
// 4. 审核结果通过 WebSocket 推送给作者
</script>

<style scoped>
.hint {
  color: #999;
  font-size: 13px;
}
</style>
