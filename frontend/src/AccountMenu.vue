<script setup>
import { onMounted, ref } from 'vue'
import Icon from './Icon.vue'
import { api, post } from './api'
import { clearDrafts } from './drafts'
const dialog = ref()
const user = ref('')
const name = ref('')
const password = ref('')
const error = ref('')
const busy = ref(false)
const register = ref(false)
onMounted(async () => {
  try { user.value = (await api('/account')).name }
  catch (e) { error.value = e.message }
})
async function submit() {
  if (busy.value) return
  busy.value = true
  try {
    const action = user.value ? 'logout' : register.value ? 'register' : 'login'
    await post('/account/' + action, user.value ? undefined : { name: name.value, password: password.value })
    clearDrafts()
    location.hash = 'home'
    location.reload()
  } catch (e) {
    error.value = e.message
  } finally { busy.value = false }
}
</script>

<template>
  <button type="button" class="account-link" @click="dialog.showModal()"><span class="avatar"><Icon v-if="!user" name="user" :size="16" /><template v-else>{{ user.slice(0,1).toUpperCase() }}</template></span>
    <span>{{ user || '登录 / 注册' }}</span></button>
  <dialog ref="dialog" aria-labelledby="account-title" @close="password = ''; error = ''">
    <form class="account-form" @submit.prevent="submit">
      <div class="section-heading">
        <h2 id="account-title">{{ user || (register ? '创建本地账户' : '登录练习室') }}</h2>
        <button class="bare" type="button" aria-label="关闭" @click="dialog.close()"><Icon name="close"/></button>
      </div>
      <p class="hint">访客记录留在原浏览器下。登录后按账户保存，退出后可继续访客练习。</p>
      <template v-if="!user">
        <label>用户名<input v-model.trim="name" autocomplete="username" minlength="2" maxlength="24" required /></label>
        <label>密码<input v-model="password" type="password" placeholder="至少 8 位" minlength="8" maxlength="128"
                 :autocomplete="register ? 'new-password' : 'current-password'" required /></label>
      </template>
      <p v-if="error" role="alert">{{ error }}</p>
      <button class="primary" :disabled="busy">{{ user ? '退出登录' : register ? '注册并登录' : '登录' }}</button>
      <button v-if="!user" class="bare text-link" type="button" @click="register = !register; error = ''">{{ register ? '已有账号，去登录' : '创建本地账户' }}</button>
    </form>
  </dialog>
</template>
