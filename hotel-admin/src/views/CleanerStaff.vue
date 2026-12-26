<script lang="ts">
let previous: {owner?: number, filter: Filter} | undefined
</script>

<script setup lang="ts">
import { computed, onMounted, ref } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import { ElDrawer, ElMessage, ElMessageBox, ElPagination, ElTable, ElTableColumn } from 'element-plus'
import { useAuthStore } from '@/stores/auth'
import { ApiError } from '@/api/http'
import { refreshPermissions } from '@/api/permissions'
import { cleaners, type Filter, type Match, type Staff } from '../api/cleaners'

const router = useRouter()
const route = useRoute()
const auth = useAuthStore()
const canDispatch = computed(() => auth.user?.permissions.includes('clean:task:manage'))
const defaults = ():Filter => ({name:'',phone:'',cleanerNo:'',status:1,pageNum:1,pageSize:10})
const filter = ref(route.query.staffId && previous && previous.owner === auth.user?.id ? previous.filter : defaults())
const rows = ref<Staff[]>([])
const total = ref(0)
const loading = ref(false)
const busy = ref(false)
const failed = ref(false)
const drawer = ref(false)
const mode = ref<'新增并入职'|'人员详情'|'编辑档案'>('人员详情')
const current = ref<Staff>()
const match = ref<Match>()
const phone = ref('')
const name = ref('')
const remark = ref('')
const warning = ref('')
let listSeq = 0
let detailSeq = 0

async function load(reset = false):Promise<void> {
  if (reset) filter.value.pageNum = 1
  const seq = ++listSeq
  loading.value = true
  failed.value = false
  try {
    const page = await cleaners.page({...filter.value})
    if (seq !== listSeq) return
    if (!page.records.length && page.total && filter.value.pageNum>1) return load(true)
    rows.value = page.records
    total.value = page.total
  } catch (e) {
    if (seq !== listSeq) return
    rows.value = []
    total.value = 0
    failed.value = true
    if (e instanceof ApiError && e.code===403) await denied()
  } finally { if (seq === listSeq) loading.value = false }
}

async function denied() {
  drawer.value = false
  rows.value = []
  await refreshPermissions()
  if (!auth.user?.permissions.includes('clean:staff:manage')) await router.replace('/overview')
}

function create() {
  ++detailSeq
  mode.value = '新增并入职'
  phone.value = name.value = remark.value = warning.value = ''
  current.value = match.value = undefined
  drawer.value = true
}

async function open(id:number, edit=false) {
  const seq = ++detailSeq
  let row:Staff
  try { row = await cleaners.detail(id) }
  catch (e) {
    if (e instanceof ApiError && e.code===403) await denied()
    return false
  }
  if (seq !== detailSeq) return
  current.value = row
  name.value = row.name
  remark.value = row.remark || ''
  mode.value = edit && row.status ? '编辑档案' : '人员详情'
  warning.value = ''
  drawer.value = true
  return true
}

async function lookup() {
  if (busy.value || !/^1[3-9]\d{9}$/.test(phone.value)) return ElMessage.warning('请输入完整手机号')
  busy.value = true
  match.value = undefined
  try { match.value = await cleaners.lookup(phone.value) }
  finally { busy.value = false }
}

async function write(action:()=>Promise<Staff>, success:string) {
  if (busy.value) return
  busy.value = true
  try {
    const result = await action()
    current.value = result
    mode.value = '人员详情'
    warning.value = ''
    drawer.value = true
    ElMessage.success(success)
    await load()
  } catch (e) {
    if (e instanceof ApiError && e.code===403) return denied()
    warning.value = '请先重新核对档案或查找账号，确认结果后再操作。'
    if (current.value) current.value = await cleaners.detail(current.value.staffId)
    match.value = undefined
    await load()
  } finally { busy.value = false }
}

async function save() {
  if (!name.value.trim() || busy.value) return ElMessage.warning('请填写工作姓名')
  const item = current.value
  if (item) return write(()=>cleaners.edit(item,name.value.trim(),remark.value.trim()),'已更新档案')
  const result = match.value
  if (result?.match!=='AVAILABLE') return
  if (!await ElMessageBox.confirm('已核对账号和工作姓名？入职后将获得保洁工作权限。','确认入职').catch(()=>false)) return
  await write(()=>cleaners.hire(result.userId,phone.value,name.value.trim(),remark.value.trim()),'已入职，可参与派工')
}

async function change(id:number) {
  if (busy.value) return
  if (!await open(id)) return
  const row = current.value
  if (!row || row.staffId !== id || row.unfinishedCount) return
  const action = row.status ? '离职' : '复职'
  const effect = row.status ? '将撤销保洁工作权限，保留住客身份及其他角色。' : '沿用原工号和账号，恢复保洁权限及派工资格。'
  if (!await ElMessageBox.confirm(row.name+' · '+row.cleanerNo+'。'+effect,'办理'+action,{
    confirmButtonText:'确认'+action, cancelButtonText:'返回'
  }).catch(()=>false)) return
  await write(()=>cleaners.change(row),'已办理'+action)
}

async function history(page:number) {
  const row = current.value
  if (row) row.history = await cleaners.history(row.staffId,page)
}

function tasks(row:Staff, status?:number) {
  previous = {owner:auth.user?.id,filter:{...filter.value,phone:''}}
  router.push({path:'/cleaning',query:{cleanerId:row.userId,staffId:row.staffId,
    ...(status ? {status} : {unfinished:1})}})
}

onMounted(async()=>{
  previous = undefined
  if (!await refreshPermissions().catch(()=>false)) { failed.value = true; return }
  if (!auth.user?.permissions.includes('clean:staff:manage')) return router.replace('/overview')
  await load()
  if (route.query.staffId) await open(Number(route.query.staffId))
})
</script>

<template>
  <div class="actions search" @keyup.enter="load(true)">
    <el-input v-model.trim="filter.name" placeholder="工作姓名" clearable maxlength="50"/>
    <el-input v-model.trim="filter.phone" placeholder="完整手机号" clearable maxlength="11"/>
    <el-input v-model.trim="filter.cleanerNo" placeholder="工号" clearable maxlength="24"/>
    <el-select v-model="filter.status" clearable placeholder="全部状态" @change="load(true)">
      <el-option :value="1" label="在职"/><el-option :value="0" label="离职"/>
    </el-select>
    <el-button @click="load(true)">查询</el-button>
    <el-button text @click="filter=defaults();load()">重置</el-button>
    <el-button class="add" type="primary" @click="create">＋ 新增并入职</el-button>
  </div>
  <div v-if="failed" role="alert">人员列表加载失败 <el-button @click="load()">重试</el-button></div>
  <el-table v-else v-loading="loading" :data="rows" :empty-text="filter.name||filter.phone||filter.cleanerNo?'没有匹配的人员':'暂无该状态的保洁人员'">
    <el-table-column label="姓名 / 工号" min-width="136" fixed>
      <template #default="{row}"><strong>{{row.name}}</strong><small>{{row.cleanerNo}}</small></template>
    </el-table-column>
    <el-table-column prop="maskedPhone" label="手机号" width="136"/>
    <el-table-column label="状态" width="112">
      <template #default="{row}"><el-tag :type="row.status?'success':'info'">{{row.status?'在职':'离职'}}</el-tag>
        <small v-if="!row.accountAvailable">账号不可用</small><small v-else-if="row.status&&!row.eligible">资格异常</small>
      </template>
    </el-table-column>
    <el-table-column label="入职日期" min-width="120"><template #default="{row}">{{row.hireDate||'历史日期未知'}}</template></el-table-column>
    <el-table-column prop="completedCount" label="已完成" align="right" width="88"/>
    <el-table-column prop="unfinishedCount" label="未完成" align="right" width="88"/>
    <el-table-column label="其中异常" width="100" align="right">
      <template #default="{row}"><span :class="{alert:row.exceptionCount}">{{row.exceptionCount}}</span></template>
    </el-table-column>
    <el-table-column label="操作" width="184" fixed="right">
      <template #default="{row}">
        <el-button link type="primary" @click="open(row.staffId)">详情</el-button>
        <el-button v-if="row.status" link type="primary" @click="open(row.staffId,true)">编辑</el-button>
        <el-button link :type="row.status?'danger':'primary'" :disabled="busy" @click="change(row.staffId)">{{row.status?'离职':'复职'}}</el-button>
      </template>
    </el-table-column>
  </el-table>
  <el-pagination v-model:current-page="filter.pageNum" v-model:page-size="filter.pageSize" :page-sizes="[10,20,50,100]"
    :total="total" layout="total, sizes, prev, pager, next" @size-change="load(true)" @current-change="load()"/>
  <el-drawer v-model="drawer" :title="mode" size="min(480px,100vw)" :close-on-click-modal="false"
    :close-on-press-escape="!busy" :show-close="!busy" @closed="detailSeq++">
    <p v-if="warning" class="alert">{{warning}}</p>
    <div v-if="mode==='新增并入职'">
      <div class="actions">
        <el-input v-model.trim="phone" placeholder="员工本人手机号" style="flex:1" maxlength="11" :disabled="busy"
          @input="match=undefined;warning=''" @keyup.enter="lookup"/>
        <el-button :loading="busy" @click="lookup">查找账号</el-button>
      </div>
      <p v-if="match?.match==='UNREGISTERED'">请员工先用本人手机号登录注册，再重新查找。</p>
      <p v-else-if="match?.match==='UNAVAILABLE'">账号不可用，请先核对账号状态。</p>
      <p v-else-if="match">{{match.nickname}} · #{{match.userId}} · {{match.maskedPhone}}
        <el-button v-if="match.staffId" link type="primary" @click="open(match.staffId)">{{match.match==='LEFT'?'查看原档案并复职':'已在职，查看档案'}}</el-button>
      </p>
      <p class="muted" v-else>请先与员工核对登录账号。入职时自动生成唯一工号。</p>
    </div>
    <div v-if="current" class="identity">
      <small>{{current.cleanerNo}} · {{current.status?'在职':'离职'}}</small>
      <h2>{{current.name}}</h2>{{current.maskedPhone}} · 账号 #{{current.userId}}
      <p>入职　{{current.hireDate||'历史日期未知'}} <span v-if="current.leaveDate">　离职　{{current.leaveDate}}</span></p>
    </div>
    <el-form v-if="mode==='编辑档案'||(mode==='新增并入职'&&match?.match==='AVAILABLE')" label-position="top">
      <el-form-item label="工作姓名" required><el-input v-model="name" placeholder="请输入工作姓名" maxlength="50" show-word-limit/></el-form-item>
      <el-form-item label="备注"><el-input v-model="remark" type="textarea" :rows="4" maxlength="255" show-word-limit placeholder="请勿录入证件或住客信息"/></el-form-item>
      <p v-if="warning&&current">最新档案备注　{{current.remark||'无'}}</p>
      <el-button type="primary" :loading="busy" @click="save">{{current?'保存修改':'确认入职'}}</el-button>
    </el-form>
    <section v-if="current&&mode==='人员详情'">
      <p class="note">{{current.remark||'暂无备注'}}</p>
      <div class="stats">
        <button v-for="entry in [{label:'已完成',count:current.completedCount,status:4},{label:'未完成',count:current.unfinishedCount,status:0},{label:'其中异常',count:current.exceptionCount,status:5}]"
          :key="entry.label" :disabled="!canDispatch" @click="tasks(current,entry.status)">{{entry.label}}<b>{{entry.count}}</b></button>
      </div>
      <div v-if="current.unfinishedCount" class="blocked">
        <strong>请先完成或交接 {{current.unfinishedCount}} 条任务</strong>
        <p>待开始 {{current.assignedCount}}　进行中 {{current.progressCount}}　异常 {{current.exceptionCount}}</p>
        <el-button v-if="canDispatch" @click="tasks(current)">去交接</el-button><span v-else>请联系调度员办理交接</span>
      </div>
      <el-button v-else :loading="busy" :type="current.status?'default':'primary'" @click="change(current.staffId)">
        {{current.status?'办理离职':'办理复职'}}
      </el-button>
      <h3>任职记录</h3>
      <p class="event" v-for="(item,i) in current.history.records" :key="i">{{item.operation}}<span>{{item.createTime.replace('T',' ').slice(0,19)}}</span></p>
      <el-pagination v-if="current.history.total>10" :total="current.history.total" :current-page="current.history.current"
        layout="prev,pager,next" @current-change="history"/>
    </section>
  </el-drawer>
</template>

<style scoped>
.search .el-input {width:148px}
.search .el-select {width:120px}
.search .el-button {margin-left:0}
.search .add {margin-left:auto}
strong,h2,h3 {color:var(--brand);overflow-wrap:anywhere}
small {display:block;color:var(--muted);margin-top:4px;font-variant-numeric:tabular-nums}
.alert,.blocked strong {color:#9e4b12}
.identity {border-left:4px solid var(--brand);padding-left:16px;line-height:1.6}
.identity h2 {margin:4px 0}
.note {white-space:pre-wrap;overflow-wrap:anywhere;color:var(--muted)}
.stats {display:flex;border-block:1px solid #dbe4df;margin:22px 0}
.stats button {flex:1;border:0;padding:16px 0;background:none;color:var(--brand)}
.stats button:enabled {cursor:pointer}
.stats button:enabled:hover {background:#edf5f1}
.stats b {display:block;font-size:24px;margin-top:6px}
.blocked {background:#fff6e7;padding:16px;border-radius:10px}
.event {display:flex;justify-content:space-between;border-bottom:1px solid #e9eeeb;padding-bottom:12px}
.event span {color:var(--muted);font-size:14px}
h3 {margin-top:32px}
</style>
