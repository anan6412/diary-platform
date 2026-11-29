<template>
  <div>
    <h1>我的日记</h1>
    <p class="hint">列表占位 —— 等设计稿到位后按图实现。</p>
  </div>
</template>

<script setup>
// 待实现：
// 1. 分页列表 + 状态筛选（DRAFT / PENDING / PUBLISHED / REJECTED / TAKEN_DOWN）
// 2. 搜索、排序
// 3. 行内操作：编辑、提交审核、撤回、删除（删除前二次确认）
// 4. 只展示 current user 自己的日记，越权由后端兜底
</script>

<style scoped>
.hint {
  color: #999;
  font-size: 13px;
}
</style>
