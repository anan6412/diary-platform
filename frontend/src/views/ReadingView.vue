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
          <button class="reading-card__title" type="button" @click="openDetail(item.id)">{{ item.title }}</button>
          <time class="reading-card__date">{{ item.diaryDate }}</time>
        </div>
        <p class="reading-card__excerpt">{{ item.excerpt }}</p>
        <div class="reading-card__tags">
          <span v-for="tag in item.tags || []" :key="tag.id" :style="{ color: tag.color }">#{{ tag.name }}</span>
          <span v-if="item.mood" class="reading-card__mood">情绪：{{ item.mood }}</span>
        </div>
        <div class="reading-card__actions">
          <button class="btn" type="button" @click="openDetail(item.id)">查看全文</button>
        </div>
      </li>
    </ul>

    <footer v-if="pageResult.totalPages > 1" class="reading__pager">
      <button class="btn btn--ghost" type="button" :disabled="page <= 1" @click="load(page - 1)">上一页</button>
      <span>第 {{ page }} / {{ pageResult.totalPages }} 页 · 共 {{ pageResult.total }} 条</span>
      <button class="btn btn--ghost" type="button" :disabled="page >= pageResult.totalPages" @click="load(page + 1)">下一页</button>
    </footer>

    <!-- 全文弹窗：公开已发布日记对任何登录用户放行，复用详情接口 -->
    <div v-if="detail" class="modal" @click.self="closeDetail">
      <div class="modal__body">
        <button class="modal__close" type="button" @click="closeDetail">×</button>
        <h2>{{ detail.title }}</h2>
        <p class="modal__meta">{{ detail.diaryDate }} · {{ detail.wordCount }} 字 · 用户 #{{ detail.authorId }}</p>
        <div class="modal__tags">
          <span v-for="tag in detail.tags || []" :key="tag.id" :style="{ color: tag.color }">#{{ tag.name }}</span>
        </div>
        <pre class="modal__content">{{ detail.content }}</pre>
        <div v-if="detail.summary" class="modal__summary"><b>AI 摘要：</b>{{ detail.summary }}（情绪：{{ detail.mood || '未知' }}）</div>

        <!-- AI 辅助：仅作者本人可见可调用（后端有归属校验） -->
        <section v-if="isOwnDiary" class="ai-box">
          <div class="ai-box__head">
            <h3 class="ai-box__title">AI 辅助写作</h3>
            <span class="ai-box__hint">仅能分析自己的日记</span>
          </div>
          <div class="ai-box__actions">
            <button class="ai-box__btn" type="button" :disabled="aiLoading" @click="runAi('summary')">
              {{ aiLoading && aiScene === 'summary' ? '生成中…' : '生成摘要' }}
            </button>
            <button class="ai-box__btn" type="button" :disabled="aiLoading" @click="runAi('tags')">
              {{ aiLoading && aiScene === 'tags' ? '分析中…' : '推荐标签' }}
            </button>
            <button class="ai-box__btn" type="button" :disabled="aiLoading" @click="runAi('mood')">
              {{ aiLoading && aiScene === 'mood' ? '分析中…' : '情绪分析' }}
            </button>
          </div>
          <div v-if="aiResult" class="ai-box__result">
            <div class="ai-box__result-label">AI 结果 · {{ aiSceneLabel }}</div>
            <div class="ai-box__result-content">{{ aiResult.content }}</div>
            <div v-if="aiResult.tags && aiResult.tags.length" class="ai-box__result-tags">
              <span v-for="t in aiResult.tags" :key="t">#{{ t }}</span>
            </div>
            <div class="ai-box__result-meta">
              {{ aiResult.provider }} / {{ aiResult.model }} · {{ aiResult.promptTokens }}+{{ aiResult.outputTokens }} tokens · {{ aiResult.costMs }} ms
            </div>
          </div>
          <p v-if="aiError" class="ai-box__error">{{ aiError }}</p>
        </section>

        <!-- 点赞 / 收藏 -->
        <div class="interaction">
          <button class="interaction__btn" :class="{ 'is-active': stats.liked }" type="button" :disabled="interacting" @click="toggle('LIKE')">
            {{ stats.liked ? '♥' : '♡' }} 点赞 {{ stats.likeCount }}
          </button>
          <button class="interaction__btn" :class="{ 'is-active': stats.favorited }" type="button" :disabled="interacting" @click="toggle('FAVORITE')">
            {{ stats.favorited ? '★' : '☆' }} 收藏 {{ stats.favoriteCount }}
          </button>
        </div>

        <!-- 评论区 -->
        <section class="comments">
          <h3 class="comments__title">评论 <span v-if="commentTotal">({{ commentTotal }})</span></h3>
          <p v-if="commentLoading" class="comments__state">评论加载中…</p>
          <p v-else-if="comments.length === 0" class="comments__state">还没有评论，来说点什么吧</p>
          <ul v-else class="comments__list">
            <li v-for="c in comments" :key="c.id" class="comment">
              <div class="comment__head">
                <b>{{ c.authorName }}</b>
                <button v-if="c.canDelete" class="comment__del" type="button" @click="removeComment(c.id)">删除</button>
              </div>
              <p class="comment__content">{{ c.content }}</p>
            </li>
          </ul>
          <div class="comments__form">
            <textarea v-model="commentContent" rows="2" maxlength="500" placeholder="写下你的评论（1~500 字）"></textarea>
            <button class="btn" type="button" :disabled="commentSubmitting" @click="submitComment">
              {{ commentSubmitting ? '提交中…' : '发表评论' }}
            </button>
          </div>
          <p v-if="commentError" class="modal__error">{{ commentError }}</p>
        </section>

        <div v-if="reportError" class="modal__error">{{ reportError }}</div>
        <div v-if="reported" class="modal__done">已提交举报，等待管理员处理</div>
        <div v-if="!reported" class="modal__footer">
          <button v-if="!reporting" class="btn btn--ghost" type="button" @click="reporting = true">举报</button>
          <template v-else>
            <label class="modal__field">
              <span>举报理由（2~200 字）</span>
              <textarea v-model="reportReason" rows="3" maxlength="200" placeholder="请说明举报原因"></textarea>
            </label>
            <div class="modal__actions">
              <button class="btn btn--ghost" type="button" @click="reporting = false; reportReason = ''; reportError = ''">取消</button>
              <button class="btn btn--danger" type="button" :disabled="submittingReport" @click="submitReportFor(detail.id)">
                {{ submittingReport ? '提交中…' : '确认举报' }}
              </button>
            </div>
          </template>
        </div>
      </div>
    </div>
  </div>
</template>

<script setup>
import { computed, onMounted, reactive, ref } from 'vue'
import { listPublicDiaries, getDiary } from '@/api/diary'
import { listTags } from '@/api/tag'
import { submitReport } from '@/api/report'
import { listComments, createComment, deleteComment } from '@/api/comment'
import { getReactionStats, toggleReaction } from '@/api/reaction'
import { aiSummary, aiTags, aiMood } from '@/api/ai'
import { useAuthStore } from '@/stores/auth'

const auth = useAuthStore()

const items = ref([])
const tags = ref([])
const page = ref(1)
const pageResult = ref({ totalPages: 0, total: 0 })
const filters = reactive({ keyword: '', tagId: '' })
const loading = ref(false)
const error = ref('')

const detail = ref(null)
const reporting = ref(false)
const reportReason = ref('')
const reportError = ref('')
const reported = ref(false)
const submittingReport = ref(false)

// AI 辅助（仅作者本人可见）
const aiLoading = ref(false)
const aiScene = ref('')
const aiResult = ref(null)
const aiError = ref('')
const aiSceneLabel = computed(() => ({ summary: '日记摘要', tags: '标签推荐', mood: '情绪分析' })[aiScene.value] || '')
const isOwnDiary = computed(() => Boolean(detail.value && auth.user && detail.value.authorId === auth.user.id))

// 点赞 / 收藏
const stats = ref({ likeCount: 0, favoriteCount: 0, liked: false, favorited: false })
const interacting = ref(false)

// 评论
const comments = ref([])
const commentTotal = ref(0)
const commentContent = ref('')
const commentLoading = ref(false)
const commentSubmitting = ref(false)
const commentError = ref('')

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

async function openDetail(id) {
  reporting.value = false
  reportReason.value = ''
  reportError.value = ''
  reported.value = false
  commentContent.value = ''
  commentError.value = ''
  aiResult.value = null
  aiError.value = ''
  aiScene.value = ''
  try {
    detail.value = await getDiary(id)
    // 当前用户可能还没加载 profile，补一次以保证 isOwnDiary 判断准确
    if (!auth.user) {
      try { await auth.loadProfile() } catch { /* 忽略，isOwnDiary 会退化为不显示 */ }
    }
    await Promise.all([loadStats(id), loadComments(id)])
  } catch (e) {
    window.alert(e.message || '日记详情加载失败')
  }
}

async function runAi(scene) {
  if (!detail.value || aiLoading.value) return
  aiLoading.value = true
  aiScene.value = scene
  aiError.value = ''
  aiResult.value = null
  try {
    const api = { summary: aiSummary, tags: aiTags, mood: aiMood }[scene]
    aiResult.value = await api(detail.value.id)
  } catch (e) {
    // 503 = AI 不可用（如未配 Key），如实展示，不伪造结果
    aiError.value = e.message || 'AI 调用失败，请稍后重试'
  } finally {
    aiLoading.value = false
  }
}

async function loadStats(diaryId) {
  try {
    stats.value = await getReactionStats(diaryId)
  } catch {
    stats.value = { likeCount: 0, favoriteCount: 0, liked: false, favorited: false }
  }
}

async function toggle(type) {
  if (!detail.value || interacting.value) return
  interacting.value = true
  try {
    const result = await toggleReaction(detail.value.id, type)
    stats.value = result.stats
  } catch (e) {
    window.alert(e.message || '操作失败')
  } finally {
    interacting.value = false
  }
}

async function loadComments(diaryId) {
  commentLoading.value = true
  commentError.value = ''
  try {
    const data = await listComments(diaryId, { page: 1, size: 50 })
    comments.value = data.records || []
    commentTotal.value = data.total || 0
  } catch (e) {
    commentError.value = e.message || '评论加载失败'
    comments.value = []
  } finally {
    commentLoading.value = false
  }
}

async function submitComment() {
  const content = commentContent.value.trim()
  if (!content) {
    commentError.value = '评论内容不能为空'
    return
  }
  if (!detail.value) return
  commentSubmitting.value = true
  commentError.value = ''
  try {
    await createComment({ diaryId: detail.value.id, content })
    commentContent.value = ''
    await loadComments(detail.value.id)
  } catch (e) {
    commentError.value = e.message || '评论发表失败'
  } finally {
    commentSubmitting.value = false
  }
}

async function removeComment(id) {
  if (!window.confirm('确定删除这条评论吗？')) return
  try {
    await deleteComment(id)
    if (detail.value) await loadComments(detail.value.id)
  } catch (e) {
    window.alert(e.message || '删除失败')
  }
}

function closeDetail() {
  detail.value = null
}

async function submitReportFor(diaryId) {
  if (reportReason.value.trim().length < 2) {
    reportError.value = '举报理由至少 2 个字'
    return
  }
  submittingReport.value = true
  reportError.value = ''
  try {
    await submitReport({ diaryId, reason: reportReason.value.trim() })
    reported.value = true
    reporting.value = false
  } catch (e) {
    reportError.value = e.message || '举报提交失败'
  } finally {
    submittingReport.value = false
  }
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
.reading-card__title { padding: 0; color: #2c7a5b; background: none; font-size: 16px; font-weight: 600; cursor: pointer; }
.reading-card__title:hover { text-decoration: underline; }
.reading-card__date { color: #aaa; font-size: 12px; }
.reading-card__excerpt { margin-top: 12px; color: #555; font-size: 13px; line-height: 1.9; white-space: pre-wrap; }
.reading-card__tags { margin-top: 12px; display: flex; gap: 12px; font-size: 12px; }
.reading-card__mood { color: #999; }
.reading-card__actions { margin-top: 12px; }
.reading__pager { display: flex; align-items: center; justify-content: center; gap: 16px; margin-top: 24px; color: #888; font-size: 13px; }
.btn { padding: 8px 16px; border-radius: 6px; color: #fff; background: #2c7a5b; font-size: 13px; }
.btn--ghost { color: #555; background: #f4f4f4; }
.btn--danger { background: #c0392b; }
.btn:disabled { opacity: .5; cursor: not-allowed; }
.modal { position: fixed; inset: 0; display: flex; align-items: center; justify-content: center; padding: 24px; background: rgba(0,0,0,.45); z-index: 100; }
.modal__body { position: relative; width: 720px; max-height: 86vh; overflow-y: auto; padding: 28px 32px; border-radius: 10px; background: #fff; }
.modal__close { position: absolute; right: 16px; top: 12px; color: #999; font-size: 24px; }
.modal__body h2 { font-size: 18px; }
.modal__meta { margin-top: 6px; color: #999; font-size: 12px; }
.modal__tags { display: flex; gap: 10px; margin-top: 10px; font-size: 12px; }
.modal__content { margin-top: 16px; padding: 14px; border-radius: 6px; background: #f8f9f8; font-family: inherit; font-size: 13px; line-height: 1.9; white-space: pre-wrap; }
.modal__summary { margin-top: 12px; color: #666; font-size: 13px; }
.modal__footer { margin-top: 18px; padding-top: 14px; border-top: 1px solid #eee; }
.modal__field { display: flex; flex-direction: column; gap: 6px; }
.modal__field span { color: #555; font-size: 13px; }
.modal__field textarea { padding: 10px; border: 1px solid #ddd; border-radius: 6px; font-family: inherit; font-size: 13px; outline: none; }
.modal__actions { display: flex; justify-content: flex-end; gap: 10px; margin-top: 12px; }
.modal__error { margin-top: 10px; color: #c0392b; font-size: 12px; }
.modal__done { margin-top: 14px; color: #2c7a5b; font-size: 13px; }
.interaction { display: flex; gap: 10px; margin-top: 16px; padding-top: 14px; border-top: 1px solid #eee; }
.interaction__btn { padding: 6px 14px; border: 1px solid #ddd; border-radius: 16px; background: #fafafa; color: #666; font-size: 13px; cursor: pointer; }
.interaction__btn.is-active { border-color: #2c7a5b; color: #2c7a5b; background: #eef7f2; }
.interaction__btn:disabled { opacity: .5; cursor: not-allowed; }
.comments { margin-top: 20px; padding-top: 14px; border-top: 1px solid #eee; }
.comments__title { font-size: 14px; color: #333; }
.comments__title span { color: #999; font-weight: normal; }
.comments__state { padding: 14px 0; color: #999; font-size: 12px; }
.comments__list { list-style: none; margin: 12px 0; padding: 0; display: flex; flex-direction: column; gap: 10px; max-height: 220px; overflow-y: auto; }
.comment { padding: 10px 12px; border-radius: 6px; background: #f8f9f8; }
.comment__head { display: flex; align-items: center; justify-content: space-between; font-size: 12px; color: #555; }
.comment__del { border: none; background: none; color: #c0392b; font-size: 12px; cursor: pointer; }
.comment__content { margin-top: 6px; font-size: 13px; line-height: 1.7; white-space: pre-wrap; }
.comments__form { display: flex; align-items: flex-end; gap: 10px; }
.comments__form textarea { flex: 1; padding: 8px 10px; border: 1px solid #ddd; border-radius: 6px; font-family: inherit; font-size: 13px; outline: none; }
.ai-box { margin-top: 16px; padding: 14px 16px; border: 1px solid #d9e8df; border-radius: 8px; background: #f6fbf8; }
.ai-box__head { display: flex; align-items: baseline; justify-content: space-between; }
.ai-box__title { font-size: 14px; color: #2c7a5b; }
.ai-box__hint { color: #999; font-size: 11px; }
.ai-box__actions { display: flex; flex-wrap: wrap; gap: 8px; margin-top: 10px; }
.ai-box__btn { padding: 6px 14px; border: 1px solid #2c7a5b; border-radius: 16px; background: #fff; color: #2c7a5b; font-size: 12px; cursor: pointer; }
.ai-box__btn:hover { background: #eef7f2; }
.ai-box__btn:disabled { opacity: .5; cursor: not-allowed; }
.ai-box__result { margin-top: 12px; padding: 12px; border-radius: 6px; background: #fff; }
.ai-box__result-label { color: #2c7a5b; font-size: 12px; font-weight: 600; }
.ai-box__result-content { margin-top: 6px; color: #333; font-size: 13px; line-height: 1.8; white-space: pre-wrap; }
.ai-box__result-tags { display: flex; flex-wrap: wrap; gap: 8px; margin-top: 8px; color: #2c7a5b; font-size: 12px; }
.ai-box__result-meta { margin-top: 8px; color: #aaa; font-size: 11px; }
.ai-box__error { margin-top: 10px; color: #c0392b; font-size: 12px; line-height: 1.6; }
</style>
