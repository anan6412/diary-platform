<template>
  <div v-if="visible" class="pwd-mask" @click.self="close">
    <form class="pwd-dialog" @submit.prevent="submit">
      <h2>修改密码</h2>
      <p class="pwd-dialog__tips">修改成功后当前登录会立即失效，需要用新密码重新登录。</p>

      <label>
        当前密码
        <input v-model="form.oldPassword" type="password" autocomplete="current-password" required />
      </label>
      <label>
        新密码
        <input v-model="form.newPassword" type="password" autocomplete="new-password" placeholder="8-20 位，含字母和数字" required />
      </label>
      <label>
        确认新密码
        <input v-model="form.confirmPassword" type="password" autocomplete="new-password" required />
      </label>

      <p v-if="error" class="pwd-dialog__error">{{ error }}</p>

      <div class="pwd-dialog__actions">
        <button class="btn btn--ghost" type="button" @click="close">取消</button>
        <button class="btn" type="submit" :disabled="submitting">
          {{ submitting ? '提交中…' : '确认修改' }}
        </button>
      </div>
    </form>
  </div>
</template>

<script setup>
import { reactive, ref } from 'vue'
import { useRouter } from 'vue-router'
import { useAuthStore } from '@/stores/auth'
import { changePassword } from '@/api/auth'

defineProps({ visible: Boolean })
const emit = defineEmits(['close'])

const router = useRouter()
const auth = useAuthStore()

const form = reactive({ oldPassword: '', newPassword: '', confirmPassword: '' })
const error = ref('')
const submitting = ref(false)

function close() {
  if (submitting.value) return
  form.oldPassword = ''
  form.newPassword = ''
  form.confirmPassword = ''
  error.value = ''
  emit('close')
}

async function submit() {
  error.value = ''
  const { oldPassword, newPassword, confirmPassword } = form

  if (!oldPassword || !newPassword) {
    error.value = '请填写当前密码和新密码'
    return
  }
  if (newPassword !== confirmPassword) {
    error.value = '两次输入的新密码不一致'
    return
  }
  if (newPassword === oldPassword) {
    error.value = '新密码不能与原密码相同'
    return
  }
  if (!/^(?=.*[A-Za-z])(?=.*\d).{8,20}$/.test(newPassword)) {
    error.value = '新密码需 8-20 位，且同时包含字母和数字'
    return
  }

  submitting.value = true
  try {
    await changePassword({ oldPassword, newPassword })
    // 关键：改密成功后后端已拉黑当前 jti 并递增 tokenVersion，
    // 旧令牌立刻失效。必须马上清掉本地态并回登录页，否则后续请求会连环 401。
    auth.clear()
    close()
    router.replace('/login')
  } catch (e) {
    // 40005 原密码错 / 40001 新密码空 / VALIDATION_ERROR 由后端 message 透出
    error.value = e.message || '修改失败，请稍后重试'
  } finally {
    submitting.value = false
  }
}
</script>

<style scoped>
.pwd-mask { position: fixed; inset: 0; display: flex; align-items: center; justify-content: center; background: rgba(0,0,0,.35); z-index: 50; }
.pwd-dialog { display: flex; flex-direction: column; gap: 14px; width: 420px; padding: 24px; border-radius: 10px; background: #fff; }
.pwd-dialog h2 { font-size: 17px; }
.pwd-dialog__tips { margin-top: -6px; color: #999; font-size: 12px; line-height: 1.6; }
.pwd-dialog label { display: flex; flex-direction: column; gap: 6px; color: #666; font-size: 13px; }
.pwd-dialog input { padding: 9px 10px; border: 1px solid #ddd; border-radius: 6px; }
.pwd-dialog__error { color: #c0392b; font-size: 13px; }
.pwd-dialog__actions { display: flex; justify-content: flex-end; gap: 10px; margin-top: 4px; }
.btn { padding: 8px 16px; border-radius: 6px; color: #fff; background: #2c7a5b; font-size: 13px; }
.btn--ghost { color: #555; background: #f4f4f4; }
.btn:disabled { opacity: .5; cursor: not-allowed; }
</style>
