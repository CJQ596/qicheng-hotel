import type { sidebarIcons } from './sidebarIcons'
import { staffRouter, type StaffPage } from '@/staff'

const catalog = () => import('./views/Catalog.vue')
const operations = () => import('./views/Operations.vue')

export const sections: { title:string, icon:keyof typeof sidebarIcons, links:StaffPage[] }[] = [
  { title:'经营概览', icon:'overview', links:[
    { path:'/overview', label:'经营概览', permission:'order:manage', component:() => import('./views/Overview.vue') },
  ] },
  { title:'客房管理', icon:'rooms', links:[
    { path:'/rooms', label:'实时房态', permission:'room:manage', component:catalog },
    { path:'/types', label:'房型管理', permission:'room:type:manage', component:catalog },
    { path:'/inventory', label:'房量日历', permission:'room:type:manage', component:() => import('./views/Inventory.vue') },
  ] },
  { title:'订单管理', icon:'orders', links:[
    { path:'/orders', label:'前台订单', permission:'order:manage', component:() => import('./views/AdminOrdersView.vue') },
  ] },
  { title:'保洁管理', icon:'cleaning', links:[
    { path:'/cleaners', label:'保洁人员', permission:'clean:staff:manage', component:() => import('./views/CleanerStaff.vue') },
    { path:'/cleaning', label:'保洁调度', permission:'clean:task:manage', component:() => import('./views/Dispatch.vue') },
  ] },
  { title:'会员管理', icon:'members', links:[
    { path:'/members', label:'会员积分', permission:'system:points:manage', component:operations },
    { path:'/reviews', label:'住客评价', permission:'comment:manage', component:operations },
  ] },
  { title:'系统管理', icon:'system', links:[
    { path:'/accounts', label:'账号管理', permission:'system:user:manage', component:operations },
    { path:'/roles', label:'角色权限', permission:'system:role:manage', component:() => import('./views/Roles.vue') },
    { path:'/logs', label:'操作日志', permission:'system:log:manage', component:operations },
  ] },
]
export const pages = sections.flatMap(section => section.links)
export default staffRouter('酒店运营工作台', pages)
