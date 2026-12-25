<template>
  <template v-for="m in list" :key="m.id">
    <!-- 目录（type=1）：不再渲染成可折叠的 el-sub-menu，而是渲染成静态分组标题，
         子菜单平铺在下面，和旧版侧边栏一致（概览 / 内容 / 系统 三段） -->
    <template v-if="m.type === 1 && m.children && m.children.length">
      <div class="menu-group">{{ m.title }}</div>
      <MenuTree :list="m.children" />
    </template>

    <!-- 页面（type=2）：一级菜单项 -->
    <el-menu-item v-else-if="m.type === 2" :index="m.path">
      <el-icon v-if="m.icon"><component :is="m.icon" /></el-icon>
      <template #title>{{ m.title }}</template>
    </el-menu-item>
  </template>
</template>

<script setup>
defineProps({
  list: { type: Array, required: true }
})
</script>
