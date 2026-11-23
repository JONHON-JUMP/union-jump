<template>
  <el-dialog :title="title" :visible.sync="dialogVisible" width="480px" append-to-body @open="onOpen">
    <el-form v-loading="treeLoading" label-width="90px">
      <el-form-item label="系统叶子" required>
        <el-cascader
          v-model="path"
          :options="options"
          filterable
          clearable
          placeholder="请选择到系统叶子"
          style="width: 100%"
          @change="onChange"
        />
        <div v-if="treeEmpty" class="leaf-export-tip is-empty">
          当前角色没有可管的业务系统，无可导出数据。如需导出请联系管理员授权可管系统。
        </div>
        <div v-else class="leaf-export-tip">有车间的系统必须选到具体车间叶子，不能只选父系统。导出只包含这一片叶子的数据。</div>
      </el-form-item>
    </el-form>
    <div slot="footer" class="dialog-footer">
      <el-button type="primary" :loading="loading" :disabled="!selected" @click="confirm">导 出</el-button>
      <el-button @click="dialogVisible = false">取 消</el-button>
    </div>
  </el-dialog>
</template>

<script>
import { getHangableExternalTree } from '@/api/system/subSystemWorkshop'

export default {
  name: 'LeafExportDialog',
  props: {
    visible: {
      type: Boolean,
      default: false
    },
    title: {
      type: String,
      default: '导出'
    },
    loading: {
      type: Boolean,
      default: false
    },
    presetSubSystemId: {
      type: [Number, String],
      default: null
    },
    presetWorkshopCode: {
      type: String,
      default: ''
    }
  },
  data() {
    return {
      treeLoading: false,
      treeLoaded: false,
      tree: [],
      path: [],
      selected: null
    }
  },
  computed: {
    dialogVisible: {
      get() {
        return this.visible
      },
      set(value) {
        this.$emit('update:visible', value)
      }
    },
    /** 树拉完仍为空：受限角色没有可管系统，给出明确空态而不是空级联 */
    treeEmpty() {
      return this.treeLoaded && !this.treeLoading && !(this.tree || []).length
    },
    options() {
      return (this.tree || []).map(node => {
        if (node.nodeType === 'group') {
          const children = (node.children || []).map(child => ({
            value: this.leafKey(child),
            label: child.label,
            leafMeta: child
          }))
          if (!children.length) {
            return null
          }
          return {
            value: 'g-' + node.subSystemId,
            label: node.label,
            children
          }
        }
        return {
          value: this.leafKey(node),
          label: node.label,
          leafMeta: node
        }
      }).filter(Boolean)
    }
  },
  methods: {
    leafKey(node) {
      return (node.subSystemId || '') + '|' + (node.workshopCode || '')
    },
    onOpen() {
      this.path = []
      this.selected = null
      this.treeLoaded = false
      this.treeLoading = true
      getHangableExternalTree().then(res => {
        this.tree = res.data || []
        this.applyPreset()
      }).catch(() => {
        this.tree = []
      }).finally(() => {
        this.treeLoading = false
        this.treeLoaded = true
      })
    },
    applyPreset() {
      const sid = this.presetSubSystemId
      if (sid == null || sid === '') {
        return
      }
      const code = this.presetWorkshopCode == null ? '' : String(this.presetWorkshopCode)
      for (const node of this.tree || []) {
        if (node.nodeType === 'group' && String(node.subSystemId) === String(sid)) {
          const child = (node.children || []).find(item => String(item.workshopCode || '') === code && code)
          if (!child) {
            return
          }
          this.path = ['g-' + node.subSystemId, this.leafKey(child)]
          this.selected = child
          return
        }
        if (node.nodeType !== 'group' && String(node.subSystemId) === String(sid) && !code) {
          this.path = [this.leafKey(node)]
          this.selected = node
          return
        }
      }
    },
    onChange(path) {
      this.selected = this.findMeta(path)
    },
    findMeta(path) {
      if (!path || !path.length) {
        return null
      }
      const last = path[path.length - 1]
      for (const option of this.options) {
        if (option.value === last && option.leafMeta) {
          return option.leafMeta
        }
        for (const child of option.children || []) {
          if (child.value === last && child.leafMeta) {
            return child.leafMeta
          }
        }
      }
      return null
    },
    confirm() {
      if (!this.selected || this.selected.subSystemId == null) {
        this.$modal.msgWarning('请选择到系统叶子')
        return
      }
      this.$emit('confirm', {
        subSystemId: this.selected.subSystemId,
        workshopCode: this.selected.workshopCode || '',
        label: this.selected.label || ''
      })
    }
  }
}
</script>

<style scoped>
.leaf-export-tip {
  margin-top: 6px;
  color: #909399;
  font-size: 12px;
  line-height: 1.5;
}
.leaf-export-tip.is-empty {
  color: #e6a23c;
}
</style>
