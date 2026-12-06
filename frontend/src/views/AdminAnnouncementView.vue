<template>
  <div class="admin-ann">
    <header class="admin-ann__head">
      <h1>公告管理</h1>
      <button class="btn" type="button" @click="openCreate">发布公告</button>
    </header>

    <div class="admin-ann__filters">
      <select v-model="filters.status" @change="load(1)">
        <option value="">全部状态</option>
        <option value="PUBLISHED">已发布</option>
        <option value="OFFLINE">已下线</option>
      </select>
      <label class="admin-ann__check">
        <input v-model="filters.pinnedOnly" type="checkbox" @change="load(1)" /> 只看置顶
      </label>
      <input v-model="filters.keyword" class="admin-ann__search" type="search" placeholder="搜索标题" @keyup.enter="load(1)" />
      <button class="btn btn--ghost" type="button" @click="load(1)">查询</button>
    </div>

    <p v-if="loading" class="admin-ann__state">加载中…</p>
    <p v-else-if="error" class="admin-ann__state admin-ann__state--error">{{ error }}</p>
    <p v-else-if="items.length === 0" class="admin-ann__state">没有符合条件的公告</p>

    <table v-else class="admin-ann__table">
      <thead>
        <tr>
          <th>标题</th>
          <th>状态</th>
          <th>置顶</th>
          <th>发布人</th>
          <th>发布时间</th>
          <th>操作</th>
        </tr>
      </thead>
      <tbody>
        <tr v-for="item in items" :key="item.id">
          <td class="admin-ann__title">{{ item.title }}</td>
          <td><span class="badge" :class="item.status === 'PUBLISHED' ? 'badge--on' : 'badge--off'">{{ item.statusLabel }}</span></td>
          <td>{{ item.pinned ? '是' : '否' }}</td>
          <td>{{ item.publisherName || '未知发布人' }}</td>
          <td>{{ formatTime(item.createdAt) }}</td>
          <td class="admin-ann__ops">
            <button type="button" @click="openEdit(item)">编辑</button>
            <button v-if="!item.pinned" type="button" :disabled="item.status !== 'PUBLISHED'" @click="act(item, 'pin', '置顶')">置顶</button>
            <button v-else type="button" @click="act(item, 'unpin', '取消置顶')">取消置顶</button>
            <button v-if="item.status === 'PUBLISHED'" type="button" @click="act(item, 'offline', '下线')">下线</button>
            <button v-else type="button" @click="act(item, 'republish', '重新发布')">重新发布</button>
            <button class="op--danger" type="button" @click="act(item, 'delete', '删除')">删除</button>
          </td>
        </tr>
      </tbody>
    </table>

    <footer v-if="pageResult.totalPages > 1" class="admin-ann__pager">
      <button class="btn btn--ghost" type="button" :disabled="page <= 1" @click="load(page - 1)">上一页</button>
      <span>第 {{ page }} / {{ pageResult.totalPages }} 页 · 共 {{ pageResult.total }} 条</span>
      <button class="btn btn--ghost" type="button" :disabled="page >= pageResult.totalPages" @click="load(page + 1)">下一页</button>
    </footer>

    <div v-if="dialog" class="admin-ann__mask" @click.self="dialog = false">
      <form class="admin-ann__dialog" @submit.prevent="submit">
        <h2>{{ editingId ? '修改公告' : '发布公告' }}</h2>
        <label>
          标题
          <input v-model="form.title" type="text" maxlength="100" required />
        </label>
        <label>
          正文
          <textarea v-model="form.content" rows="10" maxlength="20000" required></textarea>
        </label>
        <p v-if="formError" class="admin-ann__form-error">{{ formError }}</p>
        <div class="admin-ann__dialog-actions">
          <button class="btn btn--ghost" type="button" @click="dialog = false">取消</button>
          <button class="btn" type="submit" :disabled="submitting">{{ submitting ? '保存中…' : '保存' }}</button>
        </div>
      </form>
    </div>
  </div>
</template>

<script setup>
import { onMounted, reactive, ref } from 'vue'
import {
  adminListAnnouncements,
  createAnnouncement,
  updateAnnouncement,
  pinAnnouncement,
  unpinAnnouncement,
  offlineAnnouncement,
  republishAnnouncement,
  deleteAnnouncement
} from '@/api/announcement'

const items = ref([])
const page = ref(1)
const pageResult = ref({ totalPages: 0, total: 0 })
const filters = reactive({ status: '', pinnedOnly: false, keyword: '' })
const loading = ref(false)
const error = ref('')

const dialog = ref(false)
const editingId = ref(null)
const form = reactive({ title: '', content: '' })
const formError = ref('')
const submitting = ref(false)

const actions = {
  pin: pinAnnouncement,
  unpin: unpinAnnouncement,
  offline: offlineAnnouncement,
  republish: republishAnnouncement,
  delete: deleteAnnouncement
}

async function load(target = 1) {
  loading.value = true
  error.value = ''
  try {
    const params = { page: target, size: 10 }
    if (filters.status) params.status = filters.status
    if (filters.pinnedOnly) params.pinnedOnly = true
    if (filters.keyword.trim()) params.keyword = filters.keyword.trim()
    const data = await adminListAnnouncements(params)
    items.value = data.records || []
    page.value = data.page || target
    pageResult.value = data
  } catch (e) {
    error.value = e.message || '公告加载失败'
  } finally {
    loading.value = false
  }
}

function openCreate() {
  editingId.value = null
  form.title = ''
  form.content = ''
  formError.value = ''
  dialog.value = true
}

function openEdit(item) {
  editingId.value = item.id
  form.title = item.title
  form.content = item.content
  formError.value = ''
  dialog.value = true
}

async function submit() {
  formError.value = ''
  submitting.value = true
  try {
    const payload = { title: form.title.trim(), content: form.content.trim() }
    if (editingId.value) {
      await updateAnnouncement(editingId.value, payload)
    } else {
      await createAnnouncement(payload)
    }
    dialog.value = false
    await load(editingId.value ? page.value : 1)
  } catch (e) {
    formError.value = e.message || '保存失败'
  } finally {
    submitting.value = false
  }
}

async function act(item, key, label) {
  if (key === 'delete' && !window.confirm(`确认删除公告「${item.title}」？删除后不可见。`)) return
  if (key !== 'delete' && !window.confirm(`确认${label}公告「${item.title}」？`)) return
  error.value = ''
  try {
    await actions[key](item.id)
    await load(page.value)
  } catch (e) {
    error.value = e.message || `${label}失败`
  }
}

function formatTime(value) {
  if (!value) return ''
  return String(value).replace('T', ' ').slice(0, 16)
}

onMounted(() => load(1))
</script>

<style scoped>
.admin-ann { max-width: 1100px; }
.admin-ann__head { display: flex; align-items: center; justify-content: space-between; margin-bottom: 20px; }
.admin-ann__filters { display: flex; align-items: center; gap: 12px; margin-bottom: 20px; }
.admin-ann__filters select, .admin-ann__search { padding: 7px 10px; border: 1px solid #ddd; border-radius: 6px; font-size: 13px; }
.admin-ann__check { color: #666; font-size: 13px; }
.admin-ann__state { padding: 40px 0; color: #999; text-align: center; }
.admin-ann__state--error { color: #c0392b; }
.admin-ann__table { width: 100%; border-collapse: collapse; font-size: 13px; }
.admin-ann__table th, .admin-ann__table td { padding: 12px 10px; border-bottom: 1px solid #eee; text-align: left; }
.admin-ann__table th { color: #888; font-weight: 500; }
.admin-ann__title { max-width: 240px; overflow: hidden; text-overflow: ellipsis; white-space: nowrap; }
.admin-ann__ops { white-space: nowrap; }
.admin-ann__ops button { margin-right: 8px; padding: 0; color: #2c7a5b; font-size: 13px; }
.admin-ann__ops button:disabled { color: #bbb; cursor: not-allowed; }
.admin-ann__ops .op--danger { color: #c0392b; }
.badge { padding: 2px 8px; border-radius: 10px; font-size: 12px; }
.badge--on { color: #2c7a5b; background: #e7f4ee; }
.badge--off { color: #999; background: #f0f0f0; }
.admin-ann__pager { display: flex; align-items: center; justify-content: center; gap: 16px; margin-top: 24px; color: #888; font-size: 13px; }
.admin-ann__mask { position: fixed; inset: 0; display: flex; align-items: center; justify-content: center; background: rgba(0,0,0,.35); }
.admin-ann__dialog { display: flex; flex-direction: column; gap: 14px; width: 560px; padding: 24px; border-radius: 10px; background: #fff; }
.admin-ann__dialog h2 { font-size: 17px; }
.admin-ann__dialog label { display: flex; flex-direction: column; gap: 6px; color: #666; font-size: 13px; }
.admin-ann__dialog input, .admin-ann__dialog textarea { padding: 9px 10px; border: 1px solid #ddd; border-radius: 6px; resize: vertical; }
.admin-ann__dialog-actions { display: flex; justify-content: flex-end; gap: 10px; }
.admin-ann__form-error { color: #c0392b; font-size: 13px; }
.btn { padding: 8px 16px; border-radius: 6px; color: #fff; background: #2c7a5b; font-size: 13px; }
.btn--ghost { color: #555; background: #f4f4f4; }
.btn:disabled { opacity: .5; cursor: not-allowed; }
</style>
