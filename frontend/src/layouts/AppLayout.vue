<template>
  <div class="layout">
    <!-- 侧栏结构先占位，样式与菜单项等设计稿确定后填充 -->
    <aside class="layout__nav">
      <slot name="nav">
        <nav class="layout__nav-inner">
          <p class="layout__tip">侧栏占位 · 等设计稿</p>
        </nav>
      </slot>
    </aside>

    <main class="layout__main">
      <router-view />
    </main>
  </div>
</template>

<script setup>
// 布局壳：只负责骨架与滚动容器，不含任何视觉样式。
// 需要的组件（侧栏、用户卡、面包屑）后续按设计稿补进来。
</script>

<style scoped>
.layout {
  display: grid;
  grid-template-columns: 248px minmax(0, 1fr);
  min-height: 100vh;
}

.layout__nav {
  border-right: 1px solid #e5e5e5;
  padding: 24px 16px;
}

.layout__tip {
  font-size: 12px;
  color: #999;
}

.layout__main {
  min-width: 0;
  padding: 32px 40px 48px;
}
</style>
