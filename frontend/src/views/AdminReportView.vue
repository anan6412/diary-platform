<template>
  <div class="admin-report">
    <header class="admin-report__head">
      <div>
        <h1>举报治理</h1>
        <p class="admin-report__sub">受理或驳回举报，受理时可同时强制下架被举报日记</p>
      </div>
    </header>

    <div class="admin-report__filters">
      <select v-model="filters.status" @change="reload">
        <option value="PENDING">待处理</option>
        <option value="">全部状态</option>
        <option value="ACCEPTED">已成立</option>
        <option value="REJECTED">不成立</option>
      </select>
      <button class="btn btn--ghost" type="button" @click="reload">查询</button>
    </div>

    <p v-if="loading" class="admin-report__state">加载中…</p>
    <p v-else-if="error" class="admin-report__state admin-report__state--error">{{ error }}</p>
    <p v-else-if="items.length === 0" class="admin-report__state">该状态下暂无举报</p>

    <ul v-else class="admin-report__items">
      <li v-for="item in items" :key="item.id" class="report-card">
        <div class="report-card__top">
          <span class="badge" :class="statusClass(item.status)">{{ item.statusLabel || item.status }}</span>
          <span class="report-card__target">《{{ item.diaryTitle }}》（{{ diaryStatusLabel(item.diaryStatus) }}）</span>
          <time class="report-card__time">{{ formatTime(item.createdAt) }}</time>
        </div>
        <p class="report-card__reason">举报人：{{ item.reporterName || ('用户#' + item.reporterId) }} · 理由：{{ item.reason }}</p>
        <p v-if="item.handleRemark" class="report-card__result">处理：{{ item.handleRemark }}</p>
        <div v-if="item.status === 'PENDING'" class="report-card__actions">
          <button class="btn btn--accept" type="button" @click="openHandle(item, 'accept')">受理</button>
          <button class="btn btn--reject" type="button" @click="openHandle(item, 'reject')">驳回</button>
        </div>
      </li>
    </ul>

    <footer v-if="pageResult.totalPages > 1" class="admin-report__pager">
      <button class="btn btn--ghost" type="button" :disabled="page <= 1" @click="load(page - 1)">上一页</button>
      <span>第 {{ page }} / {{ pageResult.totalPages }} 页 · 共 {{ pageResult.total }} 条</span>
      <button class="btn btn--ghost" type="button" :disabled="page >= pageResult.totalPages" @click="load(page + 1)">下一页</button>
    </footer>

    <!-- 处理弹窗 -->
    <div v-if="handle" class="modal" @click.self="handle = null">
      <div class="modal__body modal__body--small">
        <button class="modal__close" type="button" @click="handle = null">×</button>
        <h2>{{ handle.action === 'accept' ? '受理举报' : '驳回举报' }}</h2>
        <p class="modal__meta">《{{ handle.item.diaryTitle }}》· 举报理由：{{ handle.item.reason }}</p>
        <label class="modal__field">
          <span>处理说明（必填）</span>
          <textarea v-model="handle.remark" rows="4" maxlength="500" placeholder="填写处理依据"></textarea>
        </label>
        <label v-if="handle.action === 'accept'" class="modal__switch">
          <input v-model="handle.takedown" type="checkbox" />
          <span>同时强制下架被举报日记</span>
        </label>
        <p v-if="handleError" class="modal__error">{{ handleError }}</p>
        <div class="modal__actions">
          <button class="btn btn--ghost" type="button" @click="handle = null">取消</button>
          <button class="btn" type="button" :disabled="submitting" @click="commitHandle">
            {{ submitting ? '处理中…' : '确认' }}
          </button>
        </div>
      </div>
    </div>
  </div>
</template>

<script setup>
import { onMounted, reactive, ref } from 'vue'
import { adminListReports, acceptReport, rejectReport } from '@/api/report'

const items = ref([])
const page = ref(1)
const pageResult = ref({ totalPages: 0, total: 0 })
const filters = reactive({ status: 'PENDING' })
const loading = ref(false)
const error = ref('')

const handle = ref(null)
const handleError = ref('')
const submitting = ref(false)

async function load(target = 1) {
  loading.value = true
  error.value = ''
  try {
    const params = { page: target, size: 10 }
    if (filters.status) params.status = filters.status
    const data = await adminListReports(params)
    items.value = data.records || []
    page.value = data.page || target
    pageResult.value = data
  } catch (e) {
    error.value = e.message || '举报队列加载失败'
  } finally {
    loading.value = false
  }
}

function reload() {
  load(1)
}

function openHandle(item, action) {
  handle.value = { item, action, remark: '', takedown: false }
  handleError.value = ''
}

async function commitHandle() {
  if (!handle.value.remark.trim()) {
    handleError.value = '处理说明不能为空'
    return
  }
  submitting.value = true
  handleError.value = ''
  try {
    const payload = { remark: handle.value.remark }
    if (handle.value.action === 'accept') {
      payload.takedown = handle.value.takedown
      await acceptReport(handle.value.item.id, payload)
    } else {
      await rejectReport(handle.value.item.id, payload)
    }
    handle.value = null
    await load(page.value)
  } catch (e) {
    handleError.value = e.message || '处理失败'
  } finally {
    submitting.value = false
  }
}

function statusClass(status) {
  return { PENDING: 'badge--pending', ACCEPTED: 'badge--accepted', REJECTED: 'badge--rejected' }[status] || ''
}

function diaryStatusLabel(status) {
  return { PUBLISHED: '已发布', TAKEN_DOWN: '已下架', PRIVATE: '已转私密', PENDING: '待审核', REJECTED: '已驳回' }[status] || status || '未知'
}

function formatTime(value) {
  return value ? String(value).replace('T', ' ').slice(0, 16) : ''
}

onMounted(() => load(1))
</script>

<style scoped>
.admin-report { max-width: 960px; }
.admin-report__head { margin-bottom: 20px; }
.admin-report__sub { margin-top: 4px; color: #888; font-size: 13px; }
.admin-report__filters { display: flex; gap: 10px; margin-bottom: 20px; }
.admin-report__filters select { padding: 8px 10px; border: 1px solid #ddd; border-radius: 6px; font-size: 13px; outline: none; }
.admin-report__state { padding: 40px 0; color: #999; text-align: center; }
.admin-report__state--error { color: #c0392b; }
.admin-report__items { display: flex; flex-direction: column; gap: 12px; }
.report-card { padding: 16px 20px; border: 1px solid #e8e8e8; border-radius: 8px; background: #fff; }
.report-card__top { display: flex; align-items: center; gap: 10px; }
.report-card__target { flex: 1; font-size: 14px; font-weight: 600; }
.report-card__time { color: #aaa; font-size: 12px; }
.report-card__reason { margin-top: 10px; color: #666; font-size: 13px; }
.report-card__result { margin-top: 8px; color: #2c7a5b; font-size: 13px; }
.report-card__actions { margin-top: 12px; display: flex; gap: 10px; }
.badge { padding: 2px 8px; border-radius: 10px; font-size: 12px; background: #f0f0f0; color: #666; }
.badge--pending { background: #fdf3d8; color: #b8860b; }
.badge--accepted { background: #fdecea; color: #c0392b; }
.badge--rejected { background: #eef1f4; color: #607d8b; }
.admin-report__pager { display: flex; align-items: center; justify-content: center; gap: 16px; margin-top: 24px; color: #888; font-size: 13px; }
.btn { padding: 7px 14px; border-radius: 6px; color: #fff; background: #2c7a5b; font-size: 12px; }
.btn--accept { background: #2c7a5b; }
.btn--reject { background: #c0392b; }
.btn--ghost { color: #555; background: #f4f4f4; }
.btn:disabled { opacity: .6; cursor: not-allowed; }
.modal { position: fixed; inset: 0; display: flex; align-items: center; justify-content: center; padding: 24px; background: rgba(0,0,0,.45); z-index: 100; }
.modal__body { position: relative; width: 460px; padding: 28px 32px; border-radius: 10px; background: #fff; }
.modal__close { position: absolute; right: 16px; top: 12px; color: #999; font-size: 24px; }
.modal__body h2 { font-size: 18px; }
.modal__meta { margin-top: 6px; color: #999; font-size: 12px; line-height: 1.6; }
.modal__field { display: flex; flex-direction: column; gap: 6px; margin-top: 18px; }
.modal__field span { color: #555; font-size: 13px; }
.modal__field textarea { padding: 10px; border: 1px solid #ddd; border-radius: 6px; font-family: inherit; font-size: 13px; outline: none; }
.modal__switch { display: flex; align-items: center; gap: 8px; margin-top: 14px; color: #555; font-size: 13px; }
.modal__error { margin-top: 10px; color: #c0392b; font-size: 12px; }
.modal__actions { display: flex; justify-content: flex-end; gap: 10px; margin-top: 20px; }
</style>
