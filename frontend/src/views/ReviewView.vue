<template>
  <div class="review">
    <header class="review__head">
      <div>
        <h1>审核台</h1>
        <p class="review__sub">待审核日记队列，通过 / 驳回会写审核记录并推送给作者；切换到「已发布」可强制下架</p>
      </div>
      <span class="review__count">{{ filters.status === 'PENDING' ? '待审' : '已发布' }} {{ pageResult.total }} 篇</span>
    </header>

    <div class="review__filters">
      <select v-model="filters.status" @change="reload">
        <option value="PENDING">待审核</option>
        <option value="PUBLISHED">已发布</option>
      </select>
      <input v-model.trim="filters.keyword" type="search" placeholder="搜索标题或正文" @keyup.enter="reload" />
      <button class="btn btn--ghost" type="button" @click="reload">查询</button>
    </div>

    <p v-if="loading" class="review__state">加载中…</p>
    <p v-else-if="error" class="review__state review__state--error">{{ error }}</p>
    <p v-else-if="items.length === 0" class="review__state">{{ filters.status === 'PENDING' ? '暂无待审核日记' : '暂无已发布日记' }}</p>

    <ul v-else class="review__items">
      <li v-for="item in items" :key="item.id" class="review-card">
        <div class="review-card__top">
          <h2 class="review-card__title">{{ item.title }}</h2>
          <time class="review-card__time">{{ item.diaryDate }}</time>
        </div>
        <p class="review-card__excerpt">{{ item.excerpt }}</p>
        <div class="review-card__actions">
          <button class="btn" type="button" @click="openDetail(item.id)">查看详情</button>
          <template v-if="filters.status === 'PENDING'">
            <button class="btn btn--approve" type="button" @click="openDecision(item, 'approve')">通过</button>
            <button class="btn btn--reject" type="button" @click="openDecision(item, 'reject')">驳回</button>
          </template>
        </div>
      </li>
    </ul>

    <footer v-if="pageResult.totalPages > 1" class="review__pager">
      <button class="btn btn--ghost" type="button" :disabled="page <= 1" @click="load(page - 1)">上一页</button>
      <span>第 {{ page }} / {{ pageResult.totalPages }} 页</span>
      <button class="btn btn--ghost" type="button" :disabled="page >= pageResult.totalPages" @click="load(page + 1)">下一页</button>
    </footer>

    <!-- 详情弹窗 -->
    <div v-if="detail" class="modal" @click.self="detail = null">
      <div class="modal__body">
        <button class="modal__close" type="button" @click="detail = null">×</button>
        <h2>{{ detail.title }}</h2>
        <p class="modal__meta">{{ detail.diaryDate }} · {{ detail.wordCount }} 字 · {{ detail.statusLabel }}</p>
        <div class="modal__tags">
          <span v-for="tag in detail.tags || []" :key="tag.id" :style="{ color: tag.color }">#{{ tag.name }}</span>
        </div>
        <pre class="modal__content">{{ detail.content }}</pre>
        <div v-if="detail.summary" class="modal__summary"><b>AI 摘要：</b>{{ detail.summary }}（情绪：{{ detail.mood || '未知' }}）</div>
        <div v-if="detail.allowedActions?.includes('TAKEDOWN')" class="modal__danger-zone">
          <button class="btn btn--reject" type="button" @click="doTakedown(detail)">强制下架这篇日记</button>
        </div>
        <h3>审核记录</h3>
        <ul v-if="records.length" class="modal__records">
          <li v-for="r in records" :key="r.id">
            {{ r.actionLabel }} · {{ r.fromStatus }} → {{ r.toStatus }} · {{ r.createdAt?.replace('T', ' ').slice(0, 16) }}
            <span v-if="r.remark">— {{ r.remark }}</span>
          </li>
        </ul>
        <p v-else class="modal__muted">暂无审核记录</p>
      </div>
    </div>

    <!-- 审核决定弹窗 -->
    <div v-if="decision" class="modal" @click.self="decision = null">
      <div class="modal__body modal__body--small">
        <button class="modal__close" type="button" @click="decision = null">×</button>
        <h2>{{ decision.action === 'approve' ? '通过审核' : '驳回申请' }}</h2>
        <p class="modal__meta">{{ decision.item.title }}</p>
        <label class="modal__field">
          <span>审核意见{{ decision.action === 'reject' ? '（驳回必填）' : '（选填）' }}</span>
          <textarea v-model="decision.remark" rows="4" maxlength="500" placeholder="填写审核意见或驳回理由"></textarea>
        </label>
        <p v-if="decisionError" class="modal__error">{{ decisionError }}</p>
        <div class="modal__actions">
          <button class="btn btn--ghost" type="button" @click="decision = null">取消</button>
          <button class="btn" type="button" :disabled="submitting" @click="commitDecision">
            {{ submitting ? '处理中…' : '确认' }}
          </button>
        </div>
      </div>
    </div>
  </div>
</template>

<script setup>
import { onMounted, reactive, ref } from 'vue'
import {
  pendingDiaries, listPublicDiaries, getDiaryForAudit, approveDiary, rejectDiary,
  takedownDiary, diaryAuditRecords
} from '@/api/diary'

const items = ref([])
const page = ref(1)
const pageResult = ref({ total: 0, totalPages: 0 })
const filters = reactive({ status: 'PENDING', keyword: '' })
const loading = ref(false)
const error = ref('')
const detail = ref(null)
const records = ref([])
const decision = ref(null)
const decisionError = ref('')
const submitting = ref(false)

async function load(target = 1) {
  loading.value = true
  error.value = ''
  try {
    const params = { page: target, size: 10 }
    if (filters.keyword) params.keyword = filters.keyword
    // 后端仅提供 /admin/diaries/pending 按状态查；已发布列表复用公开流接口。
    const data = filters.status === 'PENDING'
      ? await pendingDiaries(params)
      : await listPublicDiaries(params)
    items.value = data.records || []
    page.value = data.page || target
    pageResult.value = data
  } catch (e) {
    error.value = e.message || '审核队列加载失败'
  } finally {
    loading.value = false
  }
}

function reload() {
  load(1)
}

async function openDetail(id) {
  try {
    const [d, r] = await Promise.all([getDiaryForAudit(id), diaryAuditRecords(id)])
    detail.value = d
    records.value = r || []
  } catch (e) {
    window.alert(e.message || '详情加载失败')
  }
}

function openDecision(item, action) {
  decision.value = { item, action, remark: '' }
  decisionError.value = ''
}

async function commitDecision() {
  const { item, action, remark } = decision.value
  if (action === 'reject' && !remark.trim()) {
    decisionError.value = '驳回必须填写理由'
    return
  }
  submitting.value = true
  decisionError.value = ''
  try {
    if (action === 'approve') await approveDiary(item.id, { remark })
    else await rejectDiary(item.id, { remark })
    decision.value = null
    await load(page.value)
  } catch (e) {
    decisionError.value = e.message || '审核操作失败'
  } finally {
    submitting.value = false
  }
}

// 已发布日记的下架入口：详情弹窗里根据 allowedActions 动态出现
async function doTakedown(d) {
  if (!window.confirm(`确定下架《${d.title}》吗？`)) return
  try {
    await takedownDiary(d.id, { remark: '管理端下架' })
    detail.value = null
    await load(page.value)
  } catch (e) {
    window.alert(e.message || '下架失败')
  }
}

onMounted(() => load(1))
</script>

<style scoped>
.review { max-width: 960px; }
.review__head { display: flex; align-items: center; justify-content: space-between; margin-bottom: 20px; }
.review__sub { margin-top: 4px; color: #888; font-size: 13px; }
.review__count { color: #b8860b; font-size: 13px; }
.review__filters { display: flex; gap: 10px; margin-bottom: 20px; }
.review__filters select, .review__filters input { padding: 8px 10px; border: 1px solid #ddd; border-radius: 6px; font-size: 13px; outline: none; }
.review__filters input { flex: 1; }
.review__state { padding: 40px 0; color: #999; text-align: center; }
.review__state--error { color: #c0392b; }
.review__items { display: flex; flex-direction: column; gap: 12px; }
.review-card { padding: 16px 20px; border: 1px solid #e8e8e8; border-radius: 8px; background: #fff; }
.review-card__top { display: flex; align-items: center; justify-content: space-between; }
.review-card__title { font-size: 15px; font-weight: 600; }
.review-card__time { color: #aaa; font-size: 12px; }
.review-card__excerpt { margin-top: 10px; color: #666; font-size: 13px; line-height: 1.7; }
.review-card__actions { margin-top: 14px; display: flex; gap: 10px; }
.review__pager { display: flex; align-items: center; justify-content: center; gap: 16px; margin-top: 24px; color: #888; font-size: 13px; }
.btn { padding: 7px 14px; border-radius: 6px; color: #fff; background: #2c7a5b; font-size: 12px; }
.btn--approve { background: #2c7a5b; }
.btn--reject { background: #c0392b; }
.btn--ghost { color: #555; background: #f4f4f4; }
.btn:disabled { opacity: .6; cursor: not-allowed; }
.modal { position: fixed; inset: 0; display: flex; align-items: center; justify-content: center; padding: 24px; background: rgba(0,0,0,.45); z-index: 100; }
.modal__body { position: relative; width: 720px; max-height: 86vh; overflow-y: auto; padding: 28px 32px; border-radius: 10px; background: #fff; }
.modal__body--small { width: 460px; }
.modal__close { position: absolute; right: 16px; top: 12px; color: #999; font-size: 24px; }
.modal__body h2 { font-size: 18px; }
.modal__body h3 { margin-top: 20px; font-size: 14px; }
.modal__meta { margin-top: 6px; color: #999; font-size: 12px; }
.modal__tags { display: flex; gap: 10px; margin-top: 10px; font-size: 12px; }
.modal__content { margin-top: 16px; padding: 14px; border-radius: 6px; background: #f8f9f8; font-family: inherit; font-size: 13px; line-height: 1.9; white-space: pre-wrap; }
.modal__summary { margin-top: 12px; color: #666; font-size: 13px; }
.modal__danger-zone { margin-top: 16px; padding-top: 14px; border-top: 1px solid #f0e0e0; }
.modal__records { margin-top: 8px; color: #666; font-size: 12px; line-height: 1.9; }
.modal__muted { margin-top: 8px; color: #aaa; font-size: 12px; }
.modal__field { display: flex; flex-direction: column; gap: 6px; margin-top: 18px; }
.modal__field span { color: #555; font-size: 13px; }
.modal__field textarea { padding: 10px; border: 1px solid #ddd; border-radius: 6px; font-family: inherit; font-size: 13px; outline: none; }
.modal__error { margin-top: 10px; color: #c0392b; font-size: 12px; }
.modal__actions { display: flex; justify-content: flex-end; gap: 10px; margin-top: 20px; }
</style>
