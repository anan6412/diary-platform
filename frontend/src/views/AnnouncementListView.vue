<template>
  <div class="ann-list">
    <header class="ann-list__head">
      <div>
        <h1>公告</h1>
        <p class="ann-list__sub">平台通知与内容规范，置顶公告优先展示</p>
      </div>
      <button v-if="canManage" class="btn" type="button" @click="goAdmin">管理公告</button>
    </header>

    <p v-if="loading" class="ann-list__state">加载中…</p>
    <p v-else-if="error" class="ann-list__state ann-list__state--error">{{ error }}</p>
    <p v-else-if="items.length === 0" class="ann-list__state">暂无公告</p>

    <ul v-else class="ann-list__items">
      <li v-for="item in items" :key="item.id" class="ann-card">
        <div class="ann-card__top">
          <span v-if="item.pinned" class="badge badge--pin">置顶</span>
          <h2 class="ann-card__title">{{ item.title }}</h2>
          <time class="ann-card__time">{{ formatTime(item.createdAt) }}</time>
        </div>
        <p class="ann-card__content">{{ item.content }}</p>
        <p class="ann-card__meta">发布人：{{ item.publisherName || '未知发布人' }}</p>
      </li>
    </ul>

    <footer v-if="pageResult.totalPages > 1" class="ann-list__pager">
      <button class="btn btn--ghost" type="button" :disabled="page <= 1" @click="load(page - 1)">上一页</button>
      <span>第 {{ page }} / {{ pageResult.totalPages }} 页 · 共 {{ pageResult.total }} 条</span>
      <button class="btn btn--ghost" type="button" :disabled="page >= pageResult.totalPages" @click="load(page + 1)">下一页</button>
    </footer>
  </div>
</template>

<script setup>
import { computed, onMounted, ref } from 'vue'
import { useRouter } from 'vue-router'
import { useAuthStore } from '@/stores/auth'
import { listAnnouncements } from '@/api/announcement'

const router = useRouter()
const auth = useAuthStore()
const canManage = computed(() => auth.hasPermission('announcement:manage'))

const items = ref([])
const page = ref(1)
const pageResult = ref({ totalPages: 0, total: 0 })
const loading = ref(false)
const error = ref('')

async function load(target = 1) {
  loading.value = true
  error.value = ''
  try {
    const data = await listAnnouncements({ page: target, size: 10 })
    items.value = data.records || []
    page.value = data.page || target
    pageResult.value = data
  } catch (e) {
    error.value = e.message || '公告加载失败'
  } finally {
    loading.value = false
  }
}

function goAdmin() {
  router.push({ name: 'announcement-admin' })
}

function formatTime(value) {
  if (!value) return ''
  return String(value).replace('T', ' ').slice(0, 16)
}

onMounted(() => load(1))
</script>

<style scoped>
.ann-list { max-width: 860px; }
.ann-list__head { display: flex; align-items: center; justify-content: space-between; margin-bottom: 24px; }
.ann-list__sub { margin-top: 4px; color: #888; font-size: 13px; }
.ann-list__state { padding: 40px 0; color: #999; text-align: center; }
.ann-list__state--error { color: #c0392b; }
.ann-list__items { display: flex; flex-direction: column; gap: 16px; }
.ann-card { padding: 20px 24px; border: 1px solid #e8e8e8; border-radius: 8px; background: #fff; }
.ann-card__top { display: flex; align-items: center; gap: 10px; }
.ann-card__title { flex: 1; font-size: 16px; font-weight: 600; }
.ann-card__time { color: #999; font-size: 12px; white-space: nowrap; }
.ann-card__content { margin-top: 12px; color: #444; white-space: pre-wrap; line-height: 1.8; }
.ann-card__meta { margin-top: 14px; color: #aaa; font-size: 12px; }
.badge { padding: 2px 8px; border-radius: 10px; font-size: 12px; }
.badge--pin { color: #b8860b; background: #fdf3d8; }
.ann-list__pager { display: flex; align-items: center; justify-content: center; gap: 16px; margin-top: 24px; color: #888; font-size: 13px; }
.btn { padding: 8px 16px; border-radius: 6px; color: #fff; background: #2c7a5b; font-size: 13px; }
.btn--ghost { color: #555; background: #f4f4f4; }
.btn:disabled { opacity: .5; cursor: not-allowed; }
</style>
