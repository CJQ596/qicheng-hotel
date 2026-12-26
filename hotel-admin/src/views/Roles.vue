<script setup lang="ts">
import { computed, ref, onMounted } from 'vue'
import { ElCheckboxGroup, ElCheckbox, ElMessage, ElMessageBox } from 'element-plus'
import { api } from '@/api/http'

type Role = { id:number,roleName:string, managed:boolean }
type Perm = { id:number,permName:string,permKey:string }
const roles = ref<Role[]>([])
const permissions = ref<Perm[]>([])
const roleId = ref<number>()
const managed = computed(()=>roles.value.find(r=>r.id===roleId.value)?.managed)
const selected = ref<number[]>([])
const loading = ref(false)
async function select(id:number) {
  loading.value = true
  try {
    const grants = await api.get<Perm[]>('/admin/role/perms/'+id)
    selected.value = grants.map(p => p.id)
    roleId.value = id
  } finally { loading.value = false }
}
async function load() {
  roles.value = await api.get('/admin/role/list')
  permissions.value = await api.get('/admin/perm/list')
  if (roles.value.length) await select(roles.value[0].id)
}
onMounted(load)
async function create() {
  const answer = await ElMessageBox.prompt('填写角色名称', '新增角色',{ inputPattern:/\S/, inputErrorMessage:'请输入名称' }).catch(() => null)
  if (answer) {
    const role = await api.post<Role>('/admin/role/create',undefined,{roleName:answer.value})
    await load()
    await select(role.id)
  }
}
async function save() {
  if (!await ElMessageBox.confirm('将影响拥有该角色的所有员工。确认调整权限？','保存权限').catch(() => false)) return
  await api.post('/admin/role/assignPerm',undefined,{ roleId:roleId.value, permIds:selected.value })
  ElMessage.success('已更新角色权限')
}
</script>

<template>
  <div class="actions">
    <el-button v-for="r in roles" :key="r.id" :disabled="loading" :type="roleId===r.id ? 'primary':'default'" @click="select(r.id)">{{ r.roleName }}</el-button>
    <el-button @click="create">＋ 新增角色</el-button>
  </div>
  <section v-loading="loading" class="panel">
    <h3>可访问功能</h3>
    <el-checkbox-group v-model="selected" :disabled="managed">
      <el-checkbox v-for="p in permissions" :key="p.id" :value="p.id" :disabled="p.permKey==='clean:task:my'">{{ p.permName }} · {{ p.permKey }}</el-checkbox>
    </el-checkbox-group>
    <p class="muted">超级管理员及保洁人员角色只读。保洁资格请在保洁人员页办理。</p>
    <el-button type="primary" :disabled="managed || !roleId || loading" @click="save">保存权限</el-button>
  </section>
</template>

<style scoped>
.el-checkbox-group { display:grid; grid-template-columns:repeat(auto-fill,minmax(300px,1fr)); gap:10px }
</style>
