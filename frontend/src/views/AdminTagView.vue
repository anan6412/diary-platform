<template>
  <div class="tag-admin">
    <header class="tag-admin__head">
      <div>
        <h1>标签库管理</h1>
        <p class="tag-admin__hint">标签全站共用，改名后已引用它的日记会自动跟随；删除会一并清除日记关联。</p>
      </div>
      <button class="btn" type="button" @click="openCreate">新建标签</button>
    </header>

    <p v-if="loading" class="tag-admin__state">加载中…</p>
    <p v-else-if="error" class="tag-admin__state tag-admin__state--error">{{ error }}</p>
    <p v-else-if="items.length === 0" class="tag-admin__state">标签库为空，先新建一个吧</p>

    <table v-else class="tag-admin__table">
      <thead>
        <tr>
          <th style="width: 80px">ID</th>
          <th>预览</th>
          <th>名称</th>
          <th>色值</th>
          <th style="width: 140px">操作</th>
        </tr>
      </thead>
      <tbody>
        <tr v-for="item in items" :key="item.id">
          <td class="tag-admin__id">#{{ item.id }}</td>
          <td><span class="tag-chip" :style="{ background: item.color }">{{ item.name }}</span></td>
          <td>{{ item.name }}</td>
          <td><code class="tag-admin__color">{{ item.color }}</code></td>
          <td class="tag-admin__ops">
            <button type="button" @click="openEdit(item)">编辑</button>
            <button class="op--danger" type="button" @click="remove(item)">删除</button>
          </td>
        </tr>
      </tbody>
    </table>

    <div v-if="dialog" class="tag-admin__mask" @click.self="dialog = false">
      <form class="tag-admin__dialog" @submit.prevent="submit">
        <h2>{{ editingId ? '修改标签' : '新建标签' }}</h2>
        <label>
          名称
          <input v-model="form.name" type="text" maxlength="30" placeholder="最多 30 个字" required />
          <small class="tag-admin__field-hint">{{ form.name.length }} / 30</small>
        </label>
        <label>
          色值
          <span class="tag-admin__color-row">
            <input v-model="form.color" type="text" maxlength="7" placeholder="#RRGGBB" required />
            <input v-model="form.color" type="color" class="tag-admin__picker" title="取色器" />
          </span>
          <small class="tag-admin__field-hint">格式 #RRGGBB，例如 #378ADD</small>
        </label>
        <div class="tag-admin__preview">
          预览：<span class="tag-chip" :style="previewStyle">{{ form.name || '标签名' }}</span>
        </div>
        <p v-if="formError" class="tag-admin__form-error">{{ formError }}</p>
        <div class="tag-admin__dialog-actions">
          <button class="btn btn--ghost" type="button" @click="dialog = false">取消</button>
          <button class="btn" type="submit" :disabled="submitting">{{ submitting ? '保存中…' : '保存' }}</button>
        </div>
      </form>
    </div>
  </div>
</template>

<script setup>
import { computed, onMounted, reactive, ref } from 'vue'
import {
  listAdminTags, createAdminTag, updateAdminTag, deleteAdminTag
} from '@/api/admin'

const items = ref([])
const loading = ref(false)
const error = ref('')

const dialog = ref(false)
const editingId = ref(null)
const form = reactive({ name: '', color: '#378ADD' })
const formError = ref('')
const submitting = ref(false)

const previewStyle = computed(() => ({ background: isValidColor(form.color) ? form.color : '#ccc' }))

function isValidColor(value) {
  return /^#[0-9a-fA-F]{6}$/.test(value || '')
}

async function load() {
  loading.value = true
  error.value = ''
  try {
    items.value = await listAdminTags()
  } catch (e) {
    error.value = e.message || '标签库加载失败'
  } finally {
    loading.value = false
  }
}

function openCreate() {
  editingId.value = null
  form.name = ''
  form.color = '#378ADD'
  formError.value = ''
  dialog.value = true
}

function openEdit(item) {
  editingId.value = item.id
  form.name = item.name
  form.color = item.color
  formError.value = ''
  dialog.value = true
}

async function submit() {
  formError.value = ''
  const name = form.name.trim()
  const color = form.color.trim()

  if (!name) {
    formError.value = '名称不能为空'
    return
  }
  if ([...name].length > 30) {
    formError.value = '名称最多 30 个字'
    return
  }
  if (!isValidColor(color)) {
    formError.value = '色值必须是 #RRGGBB 格式，例如 #378ADD'
    return
  }

  submitting.value = true
  try {
    const payload = { name, color: color.toUpperCase() }
    if (editingId.value) {
      await updateAdminTag(editingId.value, payload)
    } else {
      await createAdminTag(payload)
    }
    dialog.value = false
    await load()
  } catch (e) {
    // 重名 40910 / 不存在 40404 等错误由 request.js 拆出 message，这里直接展示
    formError.value = e.message || '保存失败'
  } finally {
    submitting.value = false
  }
}

async function remove(item) {
  if (!window.confirm(`确认删除标签「${item.name}」？已引用它的日记会解除关联。`)) return
  error.value = ''
  try {
    await deleteAdminTag(item.id)
    await load()
  } catch (e) {
    error.value = e.message || '删除失败'
  }
}

onMounted(load)
</script>

<style scoped>
.tag-admin { max-width: 1000px; }
.tag-admin__head { display: flex; align-items: flex-start; justify-content: space-between; gap: 20px; margin-bottom: 20px; }
.tag-admin__head h1 { font-size: 20px; }
.tag-admin__hint { margin-top: 6px; color: #999; font-size: 12px; }
.tag-admin__state { padding: 40px 0; color: #999; text-align: center; }
.tag-admin__state--error { color: #c0392b; }
.tag-admin__table { width: 100%; border-collapse: collapse; font-size: 13px; }
.tag-admin__table th, .tag-admin__table td { padding: 12px 10px; border-bottom: 1px solid #eee; text-align: left; }
.tag-admin__table th { color: #888; font-weight: 500; }
.tag-admin__id { color: #aaa; }
.tag-admin__color { color: #666; font-family: monospace; }
.tag-admin__ops { white-space: nowrap; }
.tag-admin__ops button { margin-right: 12px; padding: 0; color: #2c7a5b; font-size: 13px; }
.tag-admin__ops .op--danger { color: #c0392b; }
.tag-chip { display: inline-block; padding: 3px 10px; border-radius: 12px; color: #fff; font-size: 12px; }
.tag-admin__mask { position: fixed; inset: 0; display: flex; align-items: center; justify-content: center; background: rgba(0,0,0,.35); }
.tag-admin__dialog { display: flex; flex-direction: column; gap: 16px; width: 460px; padding: 24px; border-radius: 10px; background: #fff; }
.tag-admin__dialog h2 { font-size: 17px; }
.tag-admin__dialog label { display: flex; flex-direction: column; gap: 6px; color: #666; font-size: 13px; }
.tag-admin__dialog input[type=text] { padding: 9px 10px; border: 1px solid #ddd; border-radius: 6px; }
.tag-admin__field-hint { color: #aaa; font-size: 11px; }
.tag-admin__color-row { display: flex; align-items: center; gap: 10px; }
.tag-admin__color-row input[type=text] { flex: 1; }
.tag-admin__picker { width: 40px; height: 36px; padding: 2px; border: 1px solid #ddd; border-radius: 6px; background: #fff; }
.tag-admin__preview { color: #888; font-size: 13px; }
.tag-admin__preview .tag-chip { margin-left: 8px; }
.tag-admin__form-error { color: #c0392b; font-size: 13px; }
.tag-admin__dialog-actions { display: flex; justify-content: flex-end; gap: 10px; }
.btn { padding: 8px 16px; border-radius: 6px; color: #fff; background: #2c7a5b; font-size: 13px; }
.btn--ghost { color: #555; background: #f4f4f4; }
.btn:disabled { opacity: .5; cursor: not-allowed; }
</style>
