<script setup lang="ts">
import { onMounted, ref } from 'vue'
import { ElMessage, ElPagination, ElTable, ElTableColumn } from 'element-plus'
import { useRoute, useRouter } from 'vue-router'
import { ElMessageBox } from 'element-plus'
import { useAuthStore } from '@/stores/auth'
import { refreshPermissions } from '@/api/permissions'
import { api, ApiError } from '@/api/http'
import type { PageResult } from '@/types'
import { statuses, type Task } from '@/types/clean'

type Option = { id:number, label:string }
const options = ref<{rooms:Option[], staff:Option[]}>({rooms:[],staff:[]})
const room = ref<number>()
const selected = ref<Record<number,number>>({})
const data = ref<PageResult<Task>>()
const route = useRoute()
const router = useRouter()
const auth = useAuthStore()
const status = ref(Number(route.query.status)||0)
const owner = ref<number|undefined>(Number(route.query.cleanerId)||undefined)
const unfinished = ref(route.query.unfinished==='1')
const page = ref(1)
const busy = ref(false)
let seq = 0
async function load() {
  const id = ++seq
  try {
    const [choices,result] = await Promise.all([
      api.get<typeof options.value>('/admin/operations/dispatch'),
      api.get<PageResult<Task>>('/admin/clean/task/page',{status:status.value||undefined,
        cleanerId:owner.value,unfinished:unfinished.value,pageNum:page.value})
    ])
    if (id!==seq) return
    options.value = choices
    data.value = result
    selected.value = {}
    if (page.value>1 && !result.records.length) { page.value=1; await load() }
  } catch (e) {
    if (id !== seq) return
    data.value = undefined
    if (e instanceof ApiError && e.code===403) {
      await refreshPermissions()
      await router.replace('/overview')
    }
  }
}
onMounted(load)
async function submit(task?:Task) {
  if (busy.value) return
  busy.value=true
  try {
    let action='create'
    let body:unknown = {roomId:room.value}
    if (task) {
      const target=selected.value[task.id]
      const transfer=task.status===2 || task.status===3
      action=transfer ? 'transfer' : task.status===5 ? 'reassign' : 'assign'
      const label=options.value.staff.find(s=>s.id===target)?.label
      if (!label) return
      const details=task.status===3 ? '请确认原负责人已在现场停工。接收人须重新开始。' :
        task.status===5 ? '请先核实异常情况。' : ''
      const source=task.cleanerName ? '，原负责人 '+task.cleanerName : ''
      if (!await ElMessageBox.confirm(details+task.roomNum+' 房'+source+'，交给 '+label+'？',
          transfer?'任务交接':'确认派工',{confirmButtonText:task.status===3?'已停工，确认交接':'确认',cancelButtonText:'返回'}).catch(()=>false)) return
      body=transfer ? {taskId:task.id,fromUserId:task.cleanerId,toUserId:target,expectedStatus:task.status,
        version:task.version,stopConfirmed:task.status===3} :
        {taskId:task.id,cleanerId:target,version:task.version,fromUserId:task.cleanerId,handover:unfinished.value}
    }
    await api.post('/admin/clean/task/'+action,undefined,body)
    room.value=undefined
    ElMessage.success(action==='transfer'?'交接成功':task?'派工成功':'已创建任务')
  } catch (e) {
    if (!(e instanceof ApiError)) ElMessage.warning('结果待确认，请核对任务后再操作')
  } finally {
    await load()
    busy.value=false
  }
}
function candidates(task:Task) {
  return options.value.staff.filter(s=>s.id!==task.cleanerId || (task.status===5 && !unfinished.value))
}
</script>

<template>
  <div class="actions">
    <el-button v-if="route.query.staffId && auth.user?.permissions.includes('clean:staff:manage')"
      @click="router.push({path:'/cleaners',query:{staffId:route.query.staffId}})">返回人员档案</el-button>
    <el-select v-model="owner" clearable filterable placeholder="全部负责人" style="width:188px" @change="page=1;load()">
      <el-option v-if="owner&&!options.staff.some(s=>s.id===owner)" :value="owner" :label="'原负责人 #'+owner"/>
      <el-option v-for="s in options.staff" :key="s.id" :value="s.id" :label="s.label"/>
    </el-select>
    <el-button :type="unfinished?'primary':'default'" @click="unfinished=!unfinished;status=0;page=1;load()">仅未完成</el-button>
    <el-select v-model="status" style="width:136px" @change="page=1; load()">
      <el-option v-for="(label,i) in statuses" :key="i" :value="i" :label="label" :disabled="unfinished&&[1,4].includes(i)"/>
    </el-select>
    <el-button @click="load">刷新</el-button>
    <el-select v-model="room" filterable style="width:260px" placeholder="手动补单 · 选择房间">
      <el-option v-for="r in options.rooms" :key="r.id" :value="r.id" :label="r.label"/>
    </el-select>
    <el-button type="primary" :disabled="!room || busy" @click="submit()">新增任务</el-button>
  </div>
  <p class="muted">退房自动生成任务。进行中交接前须确认现场停工，接收人重新开始后才能完成清扫。</p>
  <el-table :data="data?.records || []" empty-text="暂无保洁任务">
    <el-table-column prop="id" label="任务号" width="86"/>
    <el-table-column prop="floor" label="楼层" width="80"/>
    <el-table-column prop="roomNum" label="房号" width="86"/>
    <el-table-column prop="statusDesc" label="状态" width="94"/>
    <el-table-column label="负责人" min-width="120"><template #default="{row}">{{row.cleanerName || (row.status===1?'待分配':'历史负责人未知')}}<br/>{{row.cleanerNo}}</template></el-table-column>
    <el-table-column prop="errorDesc" label="异常记录" min-width="132"/>
    <el-table-column prop="createTime" label="创建时间" width="178"/>
    <el-table-column label="调度" width="275" fixed="right">
      <template #default="{row}">
        <template v-if="[1,2,3,5].includes(row.status)">
          <el-select v-model="selected[row.id]" filterable style="width:160px" :placeholder="candidates(row as Task).length?'选择保洁员':'暂无可用接收人'">
            <el-option v-for="s in candidates(row as Task)" :key="s.id" :value="s.id" :label="s.label"/>
          </el-select>
          <el-button type="primary" link :disabled="!selected[row.id] || busy" @click="submit(row as Task)">{{ row.status===5 ? '重新派工':row.status===1?'派工':'交接' }}</el-button>
        </template>
        <span v-else>{{ row.finishTime || row.assignTime }}</span>
      </template>
    </el-table-column>
  </el-table>
  <el-pagination v-model:current-page="page" :total="data?.total || 0" layout="total,prev,pager,next" @current-change="load"/>
</template>
