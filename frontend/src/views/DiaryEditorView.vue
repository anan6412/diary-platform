<template>
  <div>
    <h1>写日记</h1>
    <p class="hint">编辑器占位 —— 等设计稿到位后按图实现。</p>
  </div>
</template>

<script setup>
// 待实现：
// 1. 标题 / 正文 / 标签 / 可见性
// 2. 自动保存草稿（节流 + 提交前 flush，避免"显示已保存其实没存"）
// 3. 提交审核：DRAFT → PENDING，非法状态跳转由后端返回 409
// 4. 右侧 AI 面板：摘要 / 情绪 / 推荐标签，失败要能降级且不阻塞保存
</script>

<style scoped>
.hint {
  color: #999;
  font-size: 13px;
}
</style>
