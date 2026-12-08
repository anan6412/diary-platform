<template>
  <div class="reading">
    <header class="reading__head">
      <div>
        <h1>公开日记</h1>
        <p class="reading__sub">已发布且作者未收回的日记，按日记日期倒序</p>
      </div>
      <router-link class="reading__back" to="/diaries">返回我的日记</router-link>
    </header>

    <div class="reading__filters">
      <input v-model.trim="filters.keyword" type="search" placeholder="搜索标题或正文" @keyup.enter="reload" />
      <select v-model="filters.tagId" @change="reload">
        <option value="">全部标签</option>
        <option v-for="tag in tags" :key="tag.id" :value="tag.id">{{ tag.name }}</option>
      </select>
      <button class="btn btn--ghost" type="button" @click="reload">查询</button>
    </div>

    <p v-if="loading" class="reading__state">加载中…</p>
    <p v-else-if="error" class="reading__state reading__state--error">{{ error }}</p>
    <p v-else-if="items.length === 0" class="reading__state">暂无公开日记</p>

    <ul v-else class="reading__items">
      <li v-for="item in items" :key="item.id" class="reading-card">
        <div class="reading-card__top">
          <h2 class="reading-card__title">{{ item.title }}</h2>
          <time class="reading-card__date">{{ item.diaryDate }}</time>
        </div>
        <p class="reading-card__excerpt">{{ item.excerpt }}</p>
        <div class="reading-card__tags">
          <span v-for="tag in item.tags || []" :key="tag.id" :style="{ color: tag.color }">#{{ tag.name }}</span>
          <span v-if="item.mood" class="reading-card__mood">情绪：{{ item.mood }}</span>
        </div>
      </li>
    </ul>

    <footer v-if="pageResult.totalPages > 1" class="reading__pager">
      <button class="btn btn--ghost" type="button" :disabled="page <= 1" @click="load(page - 1)">上一页</button>
      <span>第 {{ page }} / {{ pageResult.totalPages }} 页 · 共 {{ pageResult.total }} 条</span>
      <button class="btn btn--ghost" type="button" :disabled="page >= pageResult.totalPages" @click="load(page + 1)">下一页</button>
    </footer>
  </div>
</template>

<script setup>
import { onMounted, reactive, ref } from 'vue'
import { listPublicDiaries } from '@/api/diary'
import { listTags } from '@/api/tag'

const items = ref([])
const tags = ref([])
const page = ref(1)
const pageResult = ref({ totalPages: 0, total: 0 })
const filters = reactive({ keyword: '', tagId: '' })
const loading = ref(false)
const error = ref('')

async function load(target = 1) {
  loading.value = true
  error.value = ''
  try {
    const params = { page: target, size: 10 }
    if (filters.keyword) params.keyword = filters.keyword
    if (filters.tagId) params.tagId = filters.tagId
    const data = await listPublicDiaries(params)
    items.value = data.records || []
    page.value = data.page || target
    pageResult.value = data
  } catch (e) {
    error.value = e.message || '公开日记加载失败'
  } finally {
    loading.value = false
  }
}

function reload() {
  load(1)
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
.reading { max-width: 860px; }
.reading__head { display: flex; align-items: center; justify-content: space-between; margin-bottom: 20px; }
.reading__sub { margin-top: 4px; color: #888; font-size: 13px; }
.reading__back { color: #2c7a5b; font-size: 13px; text-decoration: none; }
.reading__filters { display: flex; gap: 10px; margin-bottom: 20px; }
.reading__filters input { flex: 1; }
.reading__filters input, .reading__filters select { padding: 8px 10px; border: 1px solid #ddd; border-radius: 6px; font-size: 13px; outline: none; }
.reading__state { padding: 40px 0; color: #999; text-align: center; }
.reading__state--error { color: #c0392b; }
.reading__items { display: flex; flex-direction: column; gap: 14px; }
.reading-card { padding: 20px 24px; border: 1px solid #e8e8e8; border-radius: 8px; background: #fff; }
.reading-card__top { display: flex; align-items: center; justify-content: space-between; }
.reading-card__title { font-size: 16px; font-weight: 600; }
.reading-card__date { color: #aaa; font-size: 12px; }
.reading-card__excerpt { margin-top: 12px; color: #555; font-size: 13px; line-height: 1.9; white-space: pre-wrap; }
.reading-card__tags { margin-top: 12px; display: flex; gap: 12px; font-size: 12px; }
.reading-card__mood { color: #999; }
.reading__pager { display: flex; align-items: center; justify-content: center; gap: 16px; margin-top: 24px; color: #888; font-size: 13px; }
.btn { padding: 8px 16px; border-radius: 6px; color: #fff; background: #2c7a5b; font-size: 13px; }
.btn--ghost { color: #555; background: #f4f4f4; }
.btn:disabled { opacity: .5; cursor: not-allowed; }
</style>
