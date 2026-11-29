<template>
  <component :is="layoutComponent">
    <router-view />
  </component>
</template>

<script setup>
import { computed } from 'vue'
import { useRoute } from 'vue-router'
import AppLayout from '@/layouts/AppLayout.vue'

const route = useRoute()

// meta.layout === 'blank' 的页面（登录、公开阅读）不套侧栏
const layoutComponent = computed(() =>
  route.meta.layout === 'blank' ? 'div' : AppLayout
)
</script>
