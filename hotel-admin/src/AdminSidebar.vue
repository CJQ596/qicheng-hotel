<script setup lang="ts">
import { computed, ref, watch } from 'vue'
import { useRoute } from 'vue-router'
import { useAuthStore } from '@/stores/auth'
import { sidebarIcons } from './sidebarIcons'
import { sections } from './router'

const auth = useAuthStore()
const route = useRoute()
const menu = computed(() => sections.map(section => ({
  ...section,
  links: section.links.filter(link => auth.user?.permissions.includes(link.permission))
})).filter(section => section.links.length))

const activeGroup = computed(() => menu.value.find(section =>
  section.links.length > 1 && section.links.some(link => link.path === route.path)
)?.title)
const openGroup = ref<string>()
const compact = ref(localStorage.getItem('admin.sidebar.compact') === '1')
const mobileOpen = ref(false)

watch(activeGroup, title => { openGroup.value = title }, { immediate: true })
watch(() => route.path, () => { mobileOpen.value = false })
watch(compact, value => localStorage.setItem('admin.sidebar.compact', value ? '1' : '0'))

function toggleGroup(title: string) {
  const fromRail = compact.value && !mobileOpen.value
  openGroup.value = openGroup.value === title && !fromRail ? undefined : title
  if (fromRail) compact.value = false
}
</script>

<template>
  <aside :class="{ compact, 'mobile-open': mobileOpen }" @keydown.esc="mobileOpen = false">
    <div class="brand-row">
      <strong>栖程酒店</strong>
      <button class="toggle desktop" :aria-label="compact ? '展开侧栏' : '收起侧栏'"
              :title="compact ? '展开侧栏' : '收起侧栏'" @click="compact = !compact">
        <svg viewBox="0 0 24 24" aria-hidden="true">
          <rect x="2.5" y="4" width="19" height="16" rx="3"/>
          <path d="M9 4v16" />
          <path :d="compact ? 'M14 9l3 3-3 3' : 'M17 9l-3 3 3 3'" />
        </svg>
      </button>
      <button class="toggle mobile" :aria-expanded="mobileOpen" aria-controls="admin-menu"
              :aria-label="mobileOpen ? '收起菜单' : '展开菜单'" @click="mobileOpen = !mobileOpen">
        <svg viewBox="0 0 24 24" aria-hidden="true">
          <path :d="mobileOpen ? 'M5 5l14 14M5 19L19 5' : 'M3 6h18M3 12h18M3 18h18'" />
        </svg>
      </button>
    </div>
    <nav id="admin-menu" aria-label="酒店运营">
      <template v-for="section in menu" :key="section.title">
        <router-link v-if="section.links.length === 1" :to="section.links[0].path"
                     class="item" :title="compact ? section.links[0].label : undefined"
                     :aria-label="section.links[0].label" @click="mobileOpen = false">
          <svg viewBox="0 0 24 24" aria-hidden="true"><path :d="sidebarIcons[section.icon]"/></svg>
          <span>{{ section.links[0].label }}</span>
        </router-link>
        <div v-else>
          <button class="item" :class="{ current: activeGroup === section.title }"
                  :aria-label="section.title" :title="compact ? section.title : undefined"
                  :aria-expanded="openGroup === section.title && (!compact || mobileOpen)"
                  :aria-controls="'group-' + section.title" @click="toggleGroup(section.title)">
            <svg viewBox="0 0 24 24" aria-hidden="true"><path :d="sidebarIcons[section.icon]"/></svg>
            <span>{{ section.title }}</span>
            <svg class="chevron" viewBox="0 0 24 24" aria-hidden="true"><path d="m9 6 6 6-6 6"/></svg>
          </button>
          <div v-show="openGroup === section.title" :id="'group-' + section.title" class="children">
            <router-link v-for="link in section.links" :key="link.path" :to="link.path"
                         @click="mobileOpen = false">{{ link.label }}</router-link>
          </div>
        </div>
      </template>
    </nav>
  </aside>
</template>

<style scoped>
aside {
  position:sticky; top:0; width:212px; height:100vh; overflow:auto;
  padding:0 12px 20px; color:#e1eee8; background:#143e37;
}
.brand-row { display:flex; align-items:center; justify-content:space-between; height:76px; padding:0 4px 0 14px }
strong { font:700 22px var(--display); letter-spacing:2px; color:#fff9eb }
svg { width:19px; height:19px; flex:none; fill:none; stroke:currentColor; stroke-width:1.7; stroke-linecap:round; stroke-linejoin:round }
button,a { color:inherit; cursor:pointer; text-decoration:none; border-radius:8px; font:inherit }
button { border:0; background:transparent; padding:0 }
.toggle { display:grid; place-items:center; width:36px; height:36px; color:#c1d9cf }
.mobile { display:none }
nav { display:grid; gap:5px; padding-top:16px; border-top:1px solid #ffffff21 }
.item { display:flex; align-items:center; gap:12px; width:100%; height:44px; padding:0 14px; font-size:15px }
.item svg { color:#b2d2c5 }
.item .chevron { margin-left:auto; width:15px; transition:transform .16s ease }
[aria-expanded=true] .chevron { transform:rotate(90deg) }
.children { margin:3px 0 5px 23px; border-left:1px solid #ffffff30; padding-left:9px }
.children a { display:flex; align-items:center; height:38px; padding-left:13px; color:#c9ded5; font-size:14px }
.children a + a { margin-top:3px }
button:hover, a:hover { background:#28554d }
button:focus-visible, a:focus-visible { outline:2px solid #f4dfb4; outline-offset:2px }
.current, .current svg { color:#f4dfb4 }
.current[aria-expanded=false] { background:#28554d }
nav a.router-link-active { background:#f4dfb4; color:#163f35; font-weight:600 }
.router-link-active svg { color:inherit }
@media(min-width:851px) {
  aside.compact { width:72px }
  .compact .brand-row, .compact .item { padding:0; justify-content:center }
  .compact strong, .compact span, .compact .chevron, .compact .children { display:none }
}
@media(max-width:850px) {
  aside { position:static; height:auto; width:100%; max-height:80dvh; padding-bottom:0 }
  .brand-row { height:56px; padding-left:8px }
  strong { font-size:19px }
  .desktop, aside:not(.mobile-open) nav { display:none }
  .mobile { display:grid }
  nav { padding:8px 0 12px }
}
@media(prefers-reduced-motion:reduce) { .chevron { transition:none } }
</style>
