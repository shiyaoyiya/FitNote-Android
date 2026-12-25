<!--
 * ============================================================
 * 页面：机审词表管理（TermList）
 * 路由：/moderation/terms（「模板广场」目录下的「机审词表」菜单，权限标识 share:term）
 * 职责：维护机审词条（硬拦截 block / 转人工 warn），支持搜索、新增、编辑、启停、删除。
 *       手机号、URL、微信/QQ 号等正则类规则为服务端内置，不在此表维护。
 * 数据流：
 *   GET    /admin/moderation/term/page    词表分页（keyword / level / page / size）
 *   POST   /admin/moderation/term/save    新增 / 编辑词条
 *   DELETE /admin/moderation/term/{id}    删除词条
 * ============================================================
 -->
<template>
  <div class="page-wrap">
    <div class="toolbar">
      <div class="seg">
        <button
          v-for="opt in levelOptions"
          :key="opt.value"
          type="button"
          class="seg-btn"
          :class="{ on: activeLevel === opt.value }"
          @click="handleLevelChange(opt.value)"
        >{{ opt.label }}</button>
      </div>
      <el-input
        v-model="query.keyword"
        placeholder="搜索词条 / 分类"
        clearable
        class="search-input"
        @keyup.enter="handleSearch"
        @clear="handleSearch"
      />
      <el-button @click="handleSearch" class="glass-btn">搜索</el-button>
      <span class="spacer"></span>
      <el-button type="primary" v-hasPerm="'share:term'" @click="openEdit(null)" class="glass-btn">新增词条</el-button>
    </div>

    <el-card shadow="never" class="list-card">
      <div class="list-head">
        <div>词条</div>
        <div>级别</div>
        <div>分类</div>
        <div>状态</div>
        <div>更新时间</div>
        <div></div>
      </div>

      <div v-loading="loading" class="list-body">
        <div v-if="!tableData.length && !loading" class="empty">没有匹配的词条</div>

        <div v-for="row in tableData" :key="row.id" class="row">
          <div class="word">{{ row.word }}</div>
          <div>
            <el-tag size="small" :type="row.level === 'block' ? 'danger' : 'warning'" effect="light">
              {{ row.level === 'block' ? '硬拦截' : '转人工' }}
            </el-tag>
          </div>
          <div class="meta">{{ row.category || '通用' }}</div>
          <div>
            <span class="dot" :class="row.enabled === 0 ? '' : 'ok'">
              <i></i>{{ row.enabled === 0 ? '已停用' : '启用中' }}
            </span>
          </div>
          <div class="meta num">{{ formatTime(row.updateTime || row.createTime) }}</div>
          <div class="ops">
            <el-button link type="primary" v-hasPerm="'share:term'" @click="toggleEnabled(row)">
              {{ row.enabled === 0 ? '启用' : '停用' }}
            </el-button>
            <el-button link type="primary" v-hasPerm="'share:term'" @click="openEdit(row)">编辑</el-button>
            <el-button link type="danger" v-hasPerm="'share:term'" @click="handleDelete(row)">删除</el-button>
          </div>
        </div>
      </div>

      <div class="pager">
        <el-pagination
          v-model:current-page="query.page"
          v-model:page-size="query.size"
          :total="total"
          :page-sizes="[10, 20, 50, 100]"
          layout="total, sizes, prev, pager, next, jumper"
          @size-change="handleSearch"
          @current-change="fetchList"
        />
      </div>
    </el-card>

    <!-- 新增 / 编辑弹窗 -->
    <el-dialog v-model="editVisible" :title="form.id ? '编辑词条' : '新增词条'" width="460px" class="glass-dialog">
      <el-form ref="formRef" :model="form" :rules="rules" label-position="top">
        <el-form-item label="词条" prop="word">
          <el-input v-model="form.word" maxlength="64" show-word-limit placeholder="命中即触发，建议 2~8 字" class="glass-input" />
        </el-form-item>
        <el-form-item label="级别" prop="level">
          <el-radio-group v-model="form.level">
            <el-radio value="block">硬拦截（提交当场 400 拒绝）</el-radio>
            <el-radio value="warn">转人工（留待审核队列）</el-radio>
          </el-radio-group>
        </el-form-item>
        <el-form-item label="分类" prop="category">
          <el-input v-model="form.category" maxlength="32" placeholder="如：引流 / 违禁 / 疑似营销" class="glass-input" />
        </el-form-item>
        <el-form-item label="状态">
          <el-switch v-model="form.enabledBool" active-text="启用" inactive-text="停用" />
        </el-form-item>
      </el-form>
      <template #footer>
        <el-button @click="editVisible = false" class="glass-btn">取消</el-button>
        <el-button type="primary" :loading="submitting" @click="submitForm" class="glass-btn">保存</el-button>
      </template>
    </el-dialog>
  </div>
</template>

<script setup>
import { ref, reactive, onMounted } from 'vue'
import { getModerationTermPage, saveModerationTerm, deleteModerationTerm } from '@/api/moderation'

const loading = ref(false)
const tableData = ref([])
const total = ref(0)
const activeLevel = ref('all')

const query = reactive({
  keyword: undefined,
  level: undefined,
  page: 1,
  size: 10
})

const levelOptions = [
  { label: '全部', value: 'all' },
  { label: '硬拦截', value: 'block' },
  { label: '转人工', value: 'warn' }
]

const editVisible = ref(false)
const submitting = ref(false)
const formRef = ref(null)
const form = reactive({ id: null, word: '', level: 'block', category: '', enabledBool: true })

const rules = {
  word: [{ required: true, whitespace: true, message: '词条必填', trigger: 'blur' }],
  level: [{ required: true, message: '级别必填', trigger: 'change' }]
}

function formatTime(t) {
  return t?.replace('T', ' ').slice(0, 16) || '-'
}

function handleLevelChange(name) {
  activeLevel.value = name
  query.level = name === 'all' ? undefined : name
  query.page = 1
  fetchList()
}

function handleSearch() {
  query.page = 1
  fetchList()
}

async function fetchList() {
  loading.value = true
  try {
    const res = await getModerationTermPage({ ...query })
    tableData.value = res?.records || []
    total.value = res?.total || 0
  } catch (e) {
    // 错误已在 request 拦截器中提示
  } finally {
    loading.value = false
  }
}

function openEdit(row) {
  if (row) {
    form.id = row.id
    form.word = row.word
    form.level = row.level
    form.category = row.category || ''
    form.enabledBool = row.enabled !== 0
  } else {
    form.id = null
    form.word = ''
    form.level = 'block'
    form.category = ''
    form.enabledBool = true
  }
  editVisible.value = true
}

async function submitForm() {
  await formRef.value.validate()
  submitting.value = true
  try {
    await saveModerationTerm({
      id: form.id,
      word: form.word.trim(),
      level: form.level,
      category: form.category.trim(),
      enabled: form.enabledBool ? 1 : 0
    })
    ElMessage.success('已保存')
    editVisible.value = false
    fetchList()
  } catch (e) {
    // ignore（拦截器已提示）
  } finally {
    submitting.value = false
  }
}

async function toggleEnabled(row) {
  try {
    await saveModerationTerm({
      id: row.id,
      word: row.word,
      level: row.level,
      category: row.category,
      enabled: row.enabled === 0 ? 1 : 0
    })
    ElMessage.success(row.enabled === 0 ? '已启用' : '已停用')
    fetchList()
  } catch (e) {
    // ignore
  }
}

async function handleDelete(row) {
  try {
    await ElMessageBox.confirm(`确定删除词条「${row.word}」吗？`, '删除词条', { type: 'warning' })
    await deleteModerationTerm(row.id)
    ElMessage.success('已删除')
    fetchList()
  } catch (e) {
    if (e === 'cancel' || e?.toString?.().includes('cancel')) return
  }
}

onMounted(fetchList)
</script>

<style scoped>
.toolbar {
  display: flex;
  align-items: center;
  gap: 10px;
  position: sticky;
  top: 0;
  z-index: 5;
  padding: 2px 0 12px;
}
.spacer { flex: 1; }
.search-input { width: 220px; }

.seg {
  display: inline-flex;
  padding: 2px;
  background: rgba(16, 24, 40, .05);
  border-radius: var(--radius-sm);
}
.seg-btn {
  height: 30px;
  padding: 0 12px;
  border: none;
  background: transparent;
  border-radius: 4px;
  color: var(--text-2);
  font-size: 13px;
  cursor: pointer;
  transition: background .15s, color .15s;
}
.seg-btn:hover { color: var(--text); }
.seg-btn.on {
  background: var(--surface-solid);
  color: var(--text);
  font-weight: 600;
  box-shadow: 0 1px 2px rgba(16, 24, 40, .08);
}

.list-card { overflow: hidden; }
.list-card :deep(.el-card__body) { padding: 0; }
.list-head,
.row {
  display: grid;
  grid-template-columns: minmax(160px, 1.6fr) 110px 140px 110px 160px 200px;
  align-items: center;
  gap: 16px;
  padding: 0 18px;
}
.list-head {
  height: 38px;
  font-size: 12px;
  font-weight: 600;
  letter-spacing: .3px;
  color: var(--text-3);
  border-bottom: 1px solid var(--line-solid);
}
.row {
  min-height: 54px;
  padding-top: 8px;
  padding-bottom: 8px;
  border-bottom: 1px solid rgba(16, 24, 40, .05);
}
.row:last-child { border-bottom: none; }
.row:hover { background: var(--accent-soft); }

.word { font-weight: 600; color: var(--text); word-break: break-all; }
.meta { font-size: 13px; color: var(--text-2); white-space: nowrap; overflow: hidden; text-overflow: ellipsis; }
.num { font-variant-numeric: tabular-nums; }

.dot { display: inline-flex; align-items: center; gap: 7px; font-size: 13px; color: var(--text-2); }
.dot i { width: 6px; height: 6px; border-radius: 50%; background: var(--text-3); flex: none; }
.dot.ok i { background: var(--ok); }

.ops { display: flex; justify-content: flex-end; gap: 2px; }

.empty { padding: 48px 0; text-align: center; color: var(--text-3); font-size: 13px; }
.pager {
  display: flex; justify-content: flex-end; align-items: center;
  padding: 12px 18px; border-top: 1px solid var(--line-solid);
}
</style>