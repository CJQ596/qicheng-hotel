<script setup lang="ts">
import { onMounted, ref } from 'vue'
import { useRoute } from 'vue-router'
import { ElTable, ElTableColumn, ElMessage, ElMessageBox, ElPagination, ElDialog } from 'element-plus'
import { api } from '@/api/http'
import { useAuthStore } from '@/stores/auth'
import type { PageResult } from '@/types'

type Row = { id:number, username?:string }
type View = { url:string, columns:Record<string,string>, hint?:string }
const views:Record<string,View> = {
  members:{url:'/admin/operations/members',columns:{username:'会员',levelName:'等级',points:'可用积分',totalPoints:'累计积分',coupons:'有效券数'},hint:'最近更新的 200 名会员'},
  accounts:{url:'/admin/operations/accounts',columns:{id:'编号',username:'昵称',phone:'手机号',roles:'当前角色'},hint:'展示最近 100 个匹配账号，按昵称或完整手机号搜索'},
  logs:{url:'/admin/log/page',columns:{username:'操作人',operation:'操作',executionTime:'耗时（毫秒）',ip:'来源',createTime:'时间'}},
  reviews:{url:'/admin/comment/page',columns:{orderNo:'订单号',username:'住客',score:'评分',content:'评价',createTime:'时间'}}
}
const path = useRoute().path.slice(1)
const view = views[path]
const auth = useAuthStore()
const rows = ref<Row[]>([])
const search = ref('')
const page = ref(1)
const total = ref(0)
const roles = ref<{id:number,roleName:string}[]>([])
const target = ref<Row>()
const selection = ref<number[]>([])
async function load() {
  if (view.url.endsWith('/page')) {
    const data = await api.get<PageResult<Row>>(view.url,{ pageNum:page.value, pageSize:15 })
    rows.value = data.records
    total.value = data.total
  } else rows.value = await api.get(view.url, { search:search.value })
}
onMounted(load)
async function update(url:string, body?:unknown) {
  await api.post(url,undefined,body)
  target.value = undefined
  ElMessage.success('操作成功')
  await load()
}
async function reply(id:number) {
  const answer = await ElMessageBox.prompt('填写公开回复内容','回复住客',{ inputPattern:/\S/, inputErrorMessage:'请输入内容' }).catch(() => null)
  if (answer) await update('/admin/comment/reply',{commentId:id,content:answer.value})
}
async function edit(row:Row) {
  roles.value = await api.get('/admin/role/list')
  selection.value = (await api.get<{roleIds:number[]}>('/admin/userRole/'+row.id)).roleIds
  target.value = row
}
</script>

<template>
  <p v-if="view.hint" class="muted">{{ view.hint }}</p>
  <div class="actions">
    <el-input v-if="path==='accounts'" v-model="search" placeholder="昵称或完整手机号" style="width:260px" clearable @keyup.enter="load"/>
    <el-button @click="load">{{ path==='accounts' ? '搜索':'刷新' }}</el-button>
  </div>
  <el-table :data="rows" empty-text="暂无记录">
    <el-table-column v-for="(label,key) in view.columns" :key="key" :prop="String(key)" :label="label" :min-width="['orderNo','createTime','content'].includes(String(key)) ? 185:110"/>
    <el-table-column v-if="path==='reviews'" label="操作" width="100">
      <template #default="{row}"><el-button link type="primary" @click="reply(row.id)">回复</el-button></template>
    </el-table-column>
    <el-table-column v-if="path==='accounts' && auth.user?.permissions.includes('system:role:manage')" label="操作">
      <template #default="{row}"><el-button link type="primary" :disabled="row.id===auth.user?.id" @click="edit(row as Row)">分配角色</el-button></template>
    </el-table-column>
    <el-table-column v-if="path==='members'" label="操作" width="140">
      <template #default="{row}"><el-button link type="primary" @click="update('/admin/points/checkUpgrade/'+row.id)">重新核算等级</el-button></template>
    </el-table-column>
  </el-table>
  <el-pagination v-if="total>15" v-model:current-page="page" :page-size="15" :total="total" layout="prev,pager,next" @current-change="load"/>
  <el-dialog :model-value="!!target" :title="'分配角色 · '+target?.username" width="min(440px,92vw)" @close="target=undefined">
    <el-select v-model="selection" multiple placeholder="不选择角色即普通用户">
      <el-option v-for="r in roles" :key="r.id" :value="r.id" :label="r.roleName" :disabled="r.roleName==='保洁人员'"/>
    </el-select>
    <p>保洁角色由保洁人员页管理。其他角色保存后请员工刷新权限。</p>
    <template #footer><el-button v-if="target" type="primary" @click="update('/admin/userRole/assign',{ userId:target.id,roleIds:selection })">确认分配</el-button></template>
  </el-dialog>
</template>
