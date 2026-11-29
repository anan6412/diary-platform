<template>
  <div class="reading">
    <h1>阅读页</h1>
    <p class="hint">公开阅读页占位 —— 等设计稿到位后按图实现。</p>
  </div>
</template>

<script setup>
// 待实现：
// 1. 仅展示 PUBLISHED 状态的公开日记，其余状态一律 404（不要提示"无权限"，避免探测）
// 2. 未登录也可访问
// 3. 阅读进度、喜欢 / 收藏（需要登录，未登录点击时引导去登录页）
</script>

<style scoped>
.reading {
  padding: 80px;
}
.hint {
  color: #999;
  font-size: 13px;
}
</style>
