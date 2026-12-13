<template>
  <div class="login">
    <div class="login__card">
      <div class="login__brand">
        <h1>日迹</h1>
        <p>DayTrace · 记录每一天</p>
      </div>

      <div class="login__tabs">
        <button type="button" :class="{ active: mode === 'login' }" @click="switchMode('login')">登录</button>
        <button type="button" :class="{ active: mode === 'register' }" @click="switchMode('register')">注册</button>
      </div>

      <form v-if="mode === 'login'" class="login__form" @submit.prevent="doLogin">
        <label>
          <span>用户名</span>
          <input v-model.trim="loginForm.username" type="text" autocomplete="username" placeholder="请输入用户名" required />
        </label>
        <label>
          <span>密码</span>
          <input v-model="loginForm.password" type="password" autocomplete="current-password" placeholder="请输入密码" required />
        </label>
        <p v-if="error" class="login__error">{{ error }}</p>
        <button class="login__submit" type="submit" :disabled="submitting">
          {{ submitting ? '登录中…' : '登录' }}
        </button>
      </form>

      <form v-else class="login__form" @submit.prevent="doRegister">
        <label>
          <span>用户名</span>
          <input v-model.trim="registerForm.username" type="text" placeholder="3-20 位，字母开头" required />
          <small v-if="usernameTip" :class="{ ok: usernameTip === '可用' }">{{ usernameTip }}</small>
        </label>
        <label>
          <span>邮箱（选填）</span>
          <input v-model.trim="registerForm.email" type="email" placeholder="用于找回账号" />
        </label>
        <label>
          <span>密码</span>
          <input v-model="registerForm.password" type="password" placeholder="8-20 位，含字母和数字" required />
        </label>
        <label>
          <span>昵称（选填）</span>
          <input v-model.trim="registerForm.nickname" type="text" placeholder="默认使用用户名" />
        </label>
        <p v-if="error" class="login__error">{{ error }}</p>
        <button class="login__submit" type="submit" :disabled="submitting">
          {{ submitting ? '注册中…' : '注册' }}
        </button>
      </form>

      <div class="login__demo">
        <p>演示账号（一键填入）</p>
        <div class="login__demo-buttons">
          <button type="button" @click="fillDemo('admin', 'Admin@123')">管理员</button>
          <button type="button" @click="fillDemo('reviewer', 'Review@123')">审核员</button>
          <button type="button" @click="fillDemo('operator', 'Operator@123')">运营</button>
          <button type="button" @click="fillDemo('alice', 'User@123')">普通用户</button>
        </div>
      </div>
    </div>
  </div>
</template>

<script setup>
import { ref, watch } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import { useAuthStore } from '@/stores/auth'
import { checkUsername } from '@/api/auth'

const route = useRoute()
const router = useRouter()
const auth = useAuthStore()

const mode = ref('login')
const submitting = ref(false)
const error = ref('')
const loginForm = ref({ username: '', password: '' })
const registerForm = ref({ username: '', email: '', password: '', nickname: '' })
const usernameTip = ref('')

function switchMode(next) {
  mode.value = next
  error.value = ''
}

function fillDemo(username, password) {
  loginForm.value.username = username
  loginForm.value.password = password
  mode.value = 'login'
  error.value = ''
}

async function doLogin() {
  submitting.value = true
  error.value = ''
  try {
    await auth.doLogin({ ...loginForm.value })
    const redirect = route.query.redirect || '/diaries'
    router.replace(redirect)
  } catch (e) {
    error.value = e.message || '登录失败，请检查用户名和密码'
  } finally {
    submitting.value = false
  }
}

async function doRegister() {
  submitting.value = true
  error.value = ''
  try {
    // 注册成功后直接用同一套账号密码登录
    await auth.doRegister(registerForm.value)
    await auth.doLogin({
      username: registerForm.value.username,
      password: registerForm.value.password
    })
    router.replace('/diaries')
  } catch (e) {
    error.value = e.message || '注册失败，请稍后重试'
  } finally {
    submitting.value = false
  }
}

// 用户名实时查重，减少来回改表单的挫败感
watch(
  () => registerForm.value.username,
  async (value) => {
    usernameTip.value = ''
    if (!value || value.length < 3) return
    try {
      const available = await checkUsername(value)
      usernameTip.value = available ? '可用' : '该用户名已被占用'
    } catch {
      usernameTip.value = ''
    }
  }
)
</script>

<style scoped>
.login { min-height: 100vh; display: flex; align-items: center; justify-content: center; background: #f5f7f6; }
.login__card { width: 400px; padding: 36px 40px; border: 1px solid #e5e9e7; border-radius: 12px; background: #fff; box-shadow: 0 8px 32px rgba(0,0,0,.04); }
.login__brand { text-align: center; margin-bottom: 28px; }
.login__brand h1 { font-size: 28px; color: #2c7a5b; letter-spacing: 4px; }
.login__brand p { margin-top: 6px; color: #999; font-size: 13px; }
.login__tabs { display: flex; margin-bottom: 24px; border-bottom: 1px solid #eee; }
.login__tabs button { flex: 1; padding: 10px; color: #888; font-size: 14px; }
.login__tabs button.active { color: #2c7a5b; font-weight: 600; border-bottom: 2px solid #2c7a5b; }
.login__form { display: flex; flex-direction: column; gap: 16px; }
.login__form label { display: flex; flex-direction: column; gap: 6px; }
.login__form label span { color: #555; font-size: 13px; }
.login__form input { padding: 10px 12px; border: 1px solid #ddd; border-radius: 6px; font-size: 14px; outline: none; }
.login__form input:focus { border-color: #2c7a5b; }
.login__form small { color: #c0392b; font-size: 12px; }
.login__form small.ok { color: #2c7a5b; }
.login__error { padding: 8px 10px; border-radius: 6px; color: #c0392b; background: #fdf0ee; font-size: 13px; }
.login__submit { padding: 12px; border-radius: 6px; color: #fff; background: #2c7a5b; font-size: 15px; }
.login__submit:disabled { opacity: .6; cursor: not-allowed; }
.login__demo { margin-top: 28px; padding-top: 20px; border-top: 1px dashed #eee; }
.login__demo p { color: #aaa; font-size: 12px; text-align: center; }
.login__demo-buttons { display: flex; gap: 8px; margin-top: 12px; }
.login__demo-buttons button { flex: 1; padding: 7px 4px; border: 1px solid #e0e0e0; border-radius: 5px; color: #666; font-size: 12px; }
.login__demo-buttons button:hover { border-color: #2c7a5b; color: #2c7a5b; }
</style>
