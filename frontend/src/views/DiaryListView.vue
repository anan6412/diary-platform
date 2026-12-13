<template>
  <div class="diary-list">
    <header class="diary-list__head">
      <div>
        <h1>我的日记</h1>
        <p class="diary-list__sub">只有你自己的日记会出现在这里，越权访问会被后端拦截</p>
      </div>
      <button v-if="auth.hasPermission('diary:create')" class="btn" type="button" @click="goNew">写日记</button>
    </header>

    <div class="diary-list__filters">
      <input v-model.trim="filters.keyword" type="search" placeholder="搜索标题或正文" @keyup.enter="reload" />
      <select v-model="filters.status" @change="reload">
        <option value="">全部状态</option>
        <option value="DRAFT">草稿</option>
        <option value="PENDING">待审核</option>
        <option value="PUBLISHED">已发布</option>
        <option value="REJECTED">已驳回</option>
        <option value="TAKEN_DOWN">已下架</option>
        <option value="PRIVATE">私密</option>
      </select>
      <select v-model="filters.tagId" @change="reload">
        <option value="">全部标签</option>
        <option v-for="tag in tags" :key="tag.id" :value="tag.id">{{ tag.name }}</option>
      </select>
      <button class="btn btn--ghost" type="button" @click="reload">查询</button>
    </div>

    <p v-if="loading" class="diary-list__state">加载中…</p>
    <p v-else-if="error" class="diary-list__state diary-list__state--error">{{ error }}</p>
    <p v-else-if="items.length === 0" class="diary-list__state">还没有日记，点「写日记」开始记录吧</p>

    <ul v-else class="diary-list__items">
      <li v-for="item in items" :key="item.id" class="diary-card">
        <div class="diary-card__top">
          <span class="badge" :class="statusClass(item.status)">{{ item.statusLabel || item.status }}</span>
          <span v-if="item.publicVisible" class="badge badge--public">公开</span>
          <router-link class="diary-card__title" :to="`/diaries/${item.id}/edit`">{{ item.title }}</router-link>
          <time class="diary-card__date">{{ item.diaryDate }}</time>
        </div>
        <p class="diary-card__excerpt">{{ item.excerpt }}</p>
        <div class="diary-card__tags">
          <span v-for="tag in item.tags || []" :key="tag.id" class="tag" :style="{ color: tag.color }">#{{ tag.name }}</span>
        </div>
        <div class="diary-card__actions">
          <router-link v-if="item.status !== 'PENDING'" :to="`/diaries/${item.id}/edit`">编辑</router-link>
          <button v-if="item.status === 'DRAFT' || item.status === 'REJECTED' || item.status === 'PRIVATE'" type="button" @click="act('submit', item)">提交审核</button>
          <button v-if="item.status === 'PENDING'" type="button" @click="act('withdraw', item)">撤回</button>
          <button v-if="item.status === 'PUBLISHED'" type="button" @click="act('unpublish', item)">转为私密</button>
          <button class="danger" type="button" @click="act('delete', item)">删除</button>
        </div>
      </li>
    </ul>

    <footer v-if="pageResult.totalPages > 1" class="diary-list__pager">
      <button class="btn btn--ghost" type="button" :disabled="page <= 1" @click="load(page - 1)">上一页</button>
      <span>第 {{ page }} / {{ pageResult.totalPages }} 页 · 共 {{ pageResult.total }} 条</span>
      <button class="btn btn--ghost" type="button" :disabled="page >= pageResult.totalPages" @click="load(page + 1)">下一页</button>
    </footer>
  </div>
</template>

<script setup>
import { onMounted, reactive, ref } from 'vue'
import { useRouter } from 'vue-router'
import { useAuthStore } from '@/stores/auth'
import { listMyDiaries, submitDiary, withdrawDiary, unpublishDiary, deleteDiary } from '@/api/diary'
import { listTags } from '@/api/tag'

const router = useRouter()
const auth = useAuthStore()

const items = ref([])
const tags = ref([])
const page = ref(1)
const pageResult = ref({ totalPages: 0, total: 0 })
const filters = reactive({ keyword: '', status: '', tagId: '' })
const loading = ref(false)
const error = ref('')

async function load(target = 1) {
  loading.value = true
  error.value = ''
  try {
    const params = { page: target, size: 10 }
    if (filters.keyword) params.keyword = filters.keyword
    if (filters.status) params.status = filters.status
    if (filters.tagId) params.tagId = filters.tagId
    const data = await listMyDiaries(params)
    items.value = data.records || []
    page.value = data.page || target
    pageResult.value = data
  } catch (e) {
    error.value = e.message || '日记加载失败'
  } finally {
    loading.value = false
  }
}

function reload() {
  load(1)
}

function goNew() {
  router.push({ name: 'diary-new' })
}

async function act(action, item) {
  const labels = { submit: '提交审核', withdraw: '撤回', unpublish: '转为私密', delete: '删除' }
  if (!window.confirm(`确定要「${labels[action]}」《${item.title}》吗？`)) return
  try {
    if (action === 'submit') await submitDiary(item.id)
    else if (action === 'withdraw') await withdrawDiary(item.id)
    else if (action === 'unpublish') await unpublishDiary(item.id)
    else await deleteDiary(item.id)
    await load(page.value)
  } catch (e) {
    window.alert(e.message || '操作失败')
  }
}

function statusClass(status) {
  return {
    DRAFT: 'badge--draft', PENDING: 'badge--pending', PUBLISHED: 'badge--published',
    REJECTED: 'badge--rejected', TAKEN_DOWN: 'badge--down', PRIVATE: 'badge--private'
  }[status] || ''
}

onMounted(async () => {
  await load(1)
  try {
    tags.value = await listTags()
  } catch {
    tags.value = []
  }
})
</script>

<style scoped>
.diary-list { max-width: 960px; }
.diary-list__head { display: flex; align-items: center; justify-content: space-between; margin-bottom: 20px; }
.diary-list__sub { margin-top: 4px; color: #888; font-size: 13px; }
.diary-list__filters { display: flex; gap: 10px; margin-bottom: 20px; }
.diary-list__filters input, .diary-list__filters select { padding: 8px 10px; border: 1px solid #ddd; border-radius: 6px; font-size: 13px; outline: none; }
.diary-list__filters input { flex: 1; }
.diary-list__state { padding: 40px 0; color: #999; text-align: center; }
.diary-list__state--error { color: #c0392b; }
.diary-list__items { display: flex; flex-direction: column; gap: 12px; }
.diary-card { padding: 16px 20px; border: 1px solid #e8e8e8; border-radius: 8px; background: #fff; }
.diary-card__top { display: flex; align-items: center; gap: 8px; }
.diary-card__title { flex: 1; color: #2c3e50; font-size: 15px; font-weight: 600; text-decoration: none; }
.diary-card__title:hover { color: #2c7a5b; }
.diary-card__date { color: #aaa; font-size: 12px; }
.diary-card__excerpt { margin-top: 10px; color: #666; font-size: 13px; line-height: 1.7; }
.diary-card__tags { margin-top: 8px; display: flex; gap: 8px; }
.tag { font-size: 12px; }
.diary-card__actions { margin-top: 12px; display: flex; gap: 14px; }
.diary-card__actions a, .diary-card__actions button { color: #2c7a5b; font-size: 12px; background: none; }
.diary-card__actions .danger { color: #c0392b; }
.badge { padding: 2px 8px; border-radius: 10px; font-size: 12px; background: #f0f0f0; color: #666; }
.badge--draft { background: #eef1f4; color: #607d8b; }
.badge--pending { background: #fdf3d8; color: #b8860b; }
.badge--published { background: #e8f5ec; color: #2c7a5b; }
.badge--rejected { background: #fdecea; color: #c0392b; }
.badge--down { background: #f4e8ec; color: #a04060; }
.badge--private { background: #eceef5; color: #5c6bc0; }
.badge--public { background: #eef6f1; color: #2c7a5b; }
.diary-list__pager { display: flex; align-items: center; justify-content: center; gap: 16px; margin-top: 24px; color: #888; font-size: 13px; }
.btn { padding: 8px 16px; border-radius: 6px; color: #fff; background: #2c7a5b; font-size: 13px; }
.btn--ghost { color: #555; background: #f4f4f4; }
.btn:disabled { opacity: .5; cursor: not-allowed; }
</style>
