<script setup lang="ts">
import type { OrderVO } from '@/types'

defineProps<{ row:OrderVO, actingId:number | null }>()
const emit = defineEmits<{
  sync:[order:OrderVO]
  refund:[order:OrderVO]
  review:[order:OrderVO]
  detail:[order:OrderVO]
  pay:[order:OrderVO]
  cancel:[order:OrderVO]
}>()
</script>

<template>
  <el-button v-if="row.payStatus === 3" link type="primary" :loading="actingId === row.id" @click="emit('sync', row)">查询退款</el-button>
  <el-button v-else-if="[2,3].includes(row.orderStatus)" link type="danger" :loading="actingId === row.id" @click="emit('refund', row)">退款</el-button>
  <el-button v-if="row.orderStatus === 5" link type="primary" @click="emit('review', row)">评价</el-button>
  <el-button link type="primary" @click="emit('detail', row)">详情</el-button>
  <el-button
    v-if="row.orderStatus === 1"
    link
    type="success"
    :loading="actingId === row.id"
    @click="emit('pay', row)"
  >
    支付
  </el-button>
  <el-button
    v-if="row.orderStatus === 1"
    link
    type="danger"
    :loading="actingId === row.id"
    @click="emit('cancel', row)"
  >
    取消
  </el-button>
</template>
