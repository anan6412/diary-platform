<template>
  <div class="editor">
    <header class="editor__head">
      <div>
        <h1>{{ isEdit ? '编辑日记' : '写日记' }}</h1>
        <p class="editor__sub">{{ isEdit ? `日记 #${id}` : '新建后是草稿，提交审核通过才会公开' }}</p>
      </div>
      <button class="btn btn--ghost" type="button" @click="goBack">返回</button>
    </header>

    <p v-if="loading" class="editor__state">加载中…</p>
    <template v-else>
      <form class="editor__form" @submit.prevent="save">
        <label class="editor__field">
          <span>标题</span>
          <input v-model.trim="form.title" type="text" maxlength="100" placeholder="给今天起个标题" required />
          <small>{{ form.title.length }} / 100</small>
        </label>

        <label class="editor__field">
          <span>日记日期</span>
          <input v-model="form.diaryDate" type="date" />
        </label>

        <label class="editor__field">
          <span>正文</span>
          <textarea v-model="form.content" rows="16" maxlength="20000" placeholder="写下今天的故事…" required></textarea>
          <small>{{ form.content.length }} / 20000</small>
        </label>

        <div class="editor__field">
          <span>标签（最多 5 个）</span>
          <div class="editor__tags">
            <label v-for="tag in tags" :key="tag.id" class="tag-option">
              <input type="checkbox" :value="tag.id" v-model="form.tagIds" :disabled="form.tagIds.length >= 5 && !form.tagIds.includes(tag.id)" />
              <span :style="{ color: tag.color }">#{{ tag.name }}</span>
            </label>
          </div>
        </div>

        <label class="editor__switch">
          <input v-model="form.publicVisible" type="checkbox" />
          <span>希望公开（仍需审核通过）</span>
        </label>

        <p v-if="error" class="editor__error">{{ error }}</p>

        <div class="editor__actions">
          <button class="btn" type="submit" :disabled="submitting">{{ submitting ? '保存中…' : '保存' }}</button>
          <button v-if="isEdit && canSubmit" class="btn btn--accent" type="button" :disabled="submitting" @click="submitForAudit">保存并提交审核</button>
        </div>
      </form>
    </template>
  </div>
</template>

<script setup>
import { computed, onMounted, reactive, ref, watch } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import { createDiary, updateDiary, getDiary, submitDiary } from '@/api/diary'
import { listTags } from '@/api/tag'

const today = () => {
  const d = new Date()
  const p = (n) => String(n).padStart(2, '0')
  return `${d.getFullYear()}-${p(d.getMonth() + 1)}-${p(d.getDate())}`
}

const route = useRoute()
const router = useRouter()
const id = computed(() => route.params.id)
const isEdit = computed(() => Boolean(id.value))

const tags = ref([])
const loading = ref(isEdit.value)
const submitting = ref(false)
const error = ref('')
const currentStatus = ref('')
const canSubmit = computed(() => ['DRAFT', 'REJECTED', 'PRIVATE'].includes(currentStatus.value))

const form = reactive({
  title: '',
  content: '',
  diaryDate: today(),
  publicVisible: false,
  tagIds: []
})

function payload() {
  return {
    title: form.title,
    content: form.content,
    diaryDate: form.diaryDate || null,
    publicVisible: form.publicVisible,
    tagIds: [...form.tagIds]
  }
}

async function save() {
  submitting.value = true
  error.value = ''
  try {
    if (isEdit.value) {
      await updateDiary(id.value, payload())
    } else {
      const created = await createDiary(payload())
      currentStatus.value = created.status || 'DRAFT'
      router.replace({ name: 'diary-edit', params: { id: created.id } })
    }
    window.alert('保存成功')
  } catch (e) {
    error.value = e.message || '保存失败'
  } finally {
    submitting.value = false
  }
}

async function submitForAudit() {
  submitting.value = true
  error.value = ''
  try {
    await updateDiary(id.value, payload())
    await submitDiary(id.value)
    window.alert('已提交审核')
    router.replace({ name: 'diaries' })
  } catch (e) {
    error.value = e.message || '提交审核失败'
  } finally {
    submitting.value = false
  }
}

function goBack() {
  router.push({ name: 'diaries' })
}

async function loadDiary(pid) {
  loading.value = true
  error.value = ''
  try {
    const data = await getDiary(pid)
    form.title = data.title || ''
    form.content = data.content || ''
    form.diaryDate = data.diaryDate || ''
    form.publicVisible = Boolean(data.publicVisible)
    form.tagIds = (data.tags || []).map((t) => t.id)
    currentStatus.value = data.status || ''
  } catch (e) {
    error.value = e.message || '日记加载失败'
  } finally {
    loading.value = false
  }
}

onMounted(async () => {
  try {
    tags.value = await listTags()
  } catch {
    tags.value = []
  }
  if (isEdit.value) await loadDiary(id.value)
  else loading.value = false
})

// 新建保存后 router.replace 到同一路由的另一个 params，组件实例被复用，
// onMounted 不会重跑，这里监听 id 变化兜住详情回填与状态刷新。
watch(() => route.params.id, (v) => {
  if (v) loadDiary(v)
})
</script>

<style scoped>
.editor { max-width: 820px; }
.editor__head { display: flex; align-items: center; justify-content: space-between; margin-bottom: 24px; }
.editor__sub { margin-top: 4px; color: #888; font-size: 13px; }
.editor__state { padding: 40px 0; color: #999; text-align: center; }
.editor__form { display: flex; flex-direction: column; gap: 20px; }
.editor__field { display: flex; flex-direction: column; gap: 8px; }
.editor__field > span { color: #555; font-size: 13px; }
.editor__field input[type="text"], .editor__field input[type="date"], .editor__field textarea { padding: 10px 12px; border: 1px solid #ddd; border-radius: 6px; font-size: 14px; outline: none; font-family: inherit; }
.editor__field input:focus, .editor__field textarea:focus { border-color: #2c7a5b; }
.editor__field textarea { resize: vertical; line-height: 1.8; }
.editor__field small { align-self: flex-end; color: #aaa; font-size: 12px; }
.editor__tags { display: flex; flex-wrap: wrap; gap: 10px; }
.tag-option { display: flex; align-items: center; gap: 4px; padding: 5px 10px; border: 1px solid #e5e5e5; border-radius: 14px; font-size: 13px; cursor: pointer; }
.editor__switch { display: flex; align-items: center; gap: 8px; color: #555; font-size: 13px; }
.editor__error { padding: 8px 10px; border-radius: 6px; color: #c0392b; background: #fdf0ee; font-size: 13px; }
.editor__actions { display: flex; gap: 12px; }
.btn { padding: 9px 18px; border-radius: 6px; color: #fff; background: #2c7a5b; font-size: 13px; }
.btn--accent { background: #b8860b; }
.btn--ghost { color: #555; background: #f4f4f4; }
.btn:disabled { opacity: .6; cursor: not-allowed; }
</style>
