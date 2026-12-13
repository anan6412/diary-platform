<template>
  <div class="report">
    <header class="report__head">
      <div>
        <h1>我的举报</h1>
        <p class="report__sub">查看你提交的举报及处理结果</p>
      </div>
      <button v-if="auth.hasPermission('report:create')" class="btn" type="button" @click="openCreate">举报日记</button>
    </header>

    <div class="report__filters">
      <select v-model="filters.status" @change="reload">
        <option value="">全部状态</option>
        <option value="PENDING">待处理</option>
        <option value="ACCEPTED">已成立</option>
        <option value="REJECTED">不成立</option>
      </select>
      <button class="btn btn--ghost" type="button" @click="reload">查询</button>
    </div>

    <p v-if="loading" class="report__state">加载中…</p>
    <p v-else-if="error" class="report__state report__state--error">{{ error }}</p>
    <p v-else-if="items.length === 0" class="report__state">暂无举报记录</p>

    <ul v-else class="report__items">
      <li v-for="item in items" :key="item.id" class="report-card">
        <div class="report-card__top">
          <span class="badge" :class="statusClass(item.status)">{{ item.statusLabel || item.status }}</span>
          <span class="report-card__target">《{{ item.diaryTitle }}》</span>
          <time class="report-card__time">{{ formatTime(item.createdAt) }}</time>
        </div>
        <p class="report-card__reason">举报理由：{{ item.reason }}</p>
        <p v-if="item.handleRemark" class="report-card__result">处理说明：{{ item.handleRemark }}（{{ item.handlerName || '系统' }}）</p>
      </li>
    </ul>

    <footer v-if="pageResult.totalPages > 1" class="report__pager">
      <button class="btn btn--ghost" type="button" :disabled="page <= 1" @click="load(page - 1)">上一页</button>
      <span>第 {{ page }} / {{ pageResult.totalPages }} 页</span>
      <button class="btn btn--ghost" type="button" :disabled="page >= pageResult.totalPages" @click="load(page + 1)">下一页</button>
    </footer>

    <!-- 提交举报弹窗 -->
    <div v-if="createOpen" class="modal" @click.self="createOpen = false">
      <div class="modal__body modal__body--small">
        <button class="modal__close" type="button" @click="createOpen = false">×</button>
        <h2>举报日记</h2>
        <label class="modal__field">
          <span>日记 ID</span>
          <input v-model="createForm.diaryId" type="number" min="1" placeholder="输入要举报的日记 ID" />
        </label>
        <label class="modal__field">
          <span>举报理由（2-200 字）</span>
          <textarea v-model="createForm.reason" rows="4" maxlength="200" placeholder="请说明举报原因"></textarea>
        </label>
        <p v-if="createError" class="modal__error">{{ createError }}</p>
        <div class="modal__actions">
          <button class="btn btn--ghost" type="button" @click="createOpen = false">取消</button>
          <button class="btn" type="button" :disabled="submitting" @click="doSubmit">提交</button>
        </div>
      </div>
    </div>
  </div>
</template>

<script setup>
import { onMounted, reactive, ref } from 'vue'
import { useAuthStore } from '@/stores/auth'
import { listMyReports, submitReport } from '@/api/report'

const auth = useAuthStore()
const items = ref([])
const page = ref(1)
const pageResult = ref({ totalPages: 0 })
const filters = reactive({ status: '' })
const loading = ref(false)
const error = ref('')

const createOpen = ref(false)
const submitting = ref(false)
const createError = ref('')
const createForm = reactive({ diaryId: '', reason: '' })

async function load(target = 1) {
  loading.value = true
  error.value = ''
  try {
    const params = { page: target, size: 10 }
    if (filters.status) params.status = filters.status
    const data = await listMyReports(params)
    items.value = data.records || []
    page.value = data.page || target
    pageResult.value = data
  } catch (e) {
    error.value = e.message || '举报列表加载失败'
  } finally {
    loading.value = false
  }
}

function reload() {
  load(1)
}

function openCreate() {
  createForm.diaryId = ''
  createForm.reason = ''
  createError.value = ''
  createOpen.value = true
}

async function doSubmit() {
  const diaryId = Number(createForm.diaryId)
  if (!diaryId || diaryId <= 0) {
    createError.value = '请输入有效的日记 ID'
    return
  }
  if (createForm.reason.trim().length < 2) {
    createError.value = '举报理由至少 2 个字'
    return
  }
  submitting.value = true
  createError.value = ''
  try {
    await submitReport({ diaryId, reason: createForm.reason.trim() })
    createOpen.value = false
    await load(1)
  } catch (e) {
    createError.value = e.message || '提交举报失败'
  } finally {
    submitting.value = false
  }
}

function statusClass(status) {
  return { PENDING: 'badge--pending', ACCEPTED: 'badge--accepted', REJECTED: 'badge--rejected' }[status] || ''
}

function formatTime(value) {
  return value ? String(value).replace('T', ' ').slice(0, 16) : ''
}

onMounted(() => load(1))
</script>

<style scoped>
.report { max-width: 960px; }
.report__head { display: flex; align-items: center; justify-content: space-between; margin-bottom: 20px; }
.report__sub { margin-top: 4px; color: #888; font-size: 13px; }
.report__filters { display: flex; gap: 10px; margin-bottom: 20px; }
.report__filters select { padding: 8px 10px; border: 1px solid #ddd; border-radius: 6px; font-size: 13px; outline: none; }
.report__state { padding: 40px 0; color: #999; text-align: center; }
.report__state--error { color: #c0392b; }
.report__items { display: flex; flex-direction: column; gap: 12px; }
.report-card { padding: 16px 20px; border: 1px solid #e8e8e8; border-radius: 8px; background: #fff; }
.report-card__top { display: flex; align-items: center; gap: 10px; }
.report-card__target { flex: 1; font-size: 14px; font-weight: 600; }
.report-card__time { color: #aaa; font-size: 12px; }
.report-card__reason { margin-top: 10px; color: #666; font-size: 13px; }
.report-card__result { margin-top: 8px; color: #2c7a5b; font-size: 13px; }
.badge { padding: 2px 8px; border-radius: 10px; font-size: 12px; background: #f0f0f0; color: #666; }
.badge--pending { background: #fdf3d8; color: #b8860b; }
.badge--accepted { background: #fdecea; color: #c0392b; }
.badge--rejected { background: #eef1f4; color: #607d8b; }
.report__pager { display: flex; align-items: center; justify-content: center; gap: 16px; margin-top: 24px; color: #888; font-size: 13px; }
.btn { padding: 8px 16px; border-radius: 6px; color: #fff; background: #2c7a5b; font-size: 13px; }
.btn--ghost { color: #555; background: #f4f4f4; }
.btn:disabled { opacity: .6; cursor: not-allowed; }
.modal { position: fixed; inset: 0; display: flex; align-items: center; justify-content: center; padding: 24px; background: rgba(0,0,0,.45); z-index: 100; }
.modal__body { position: relative; width: 460px; padding: 28px 32px; border-radius: 10px; background: #fff; }
.modal__close { position: absolute; right: 16px; top: 12px; color: #999; font-size: 24px; }
.modal__body h2 { font-size: 18px; }
.modal__field { display: flex; flex-direction: column; gap: 6px; margin-top: 18px; }
.modal__field span { color: #555; font-size: 13px; }
.modal__field input, .modal__field textarea { padding: 10px; border: 1px solid #ddd; border-radius: 6px; font-family: inherit; font-size: 13px; outline: none; }
.modal__error { margin-top: 10px; color: #c0392b; font-size: 12px; }
.modal__actions { display: flex; justify-content: flex-end; gap: 10px; margin-top: 20px; }
</style>
