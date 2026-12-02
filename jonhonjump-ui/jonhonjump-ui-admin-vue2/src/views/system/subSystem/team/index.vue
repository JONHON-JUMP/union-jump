<template>
  <div class="app-container">
    <el-row :gutter="20">
      <!-- 业务系统列表 -->
      <el-col :span="4" :xs="24">
        <div class="head-container">
          <el-input
            v-model="clientKeyword"
            placeholder="请输入系统名称"
            clearable
            size="small"
            prefix-icon="el-icon-search"
            style="margin-bottom: 20px"
          />
        </div>
        <div class="head-container sub-system-list" v-loading="clientsLoading">
          <div
            v-for="item in filteredClientList"
            :key="item.id"
            class="sub-system-item"
            :class="{ 'is-active': selectedClient && selectedClient.id === item.id }"
            @click="handleClientClick(item)"
          >
            <div class="sub-system-item__name">{{ item.name }}</div>
            <div class="sub-system-item__meta">
              <span>{{ item.clientId }}</span>
              <el-tag size="mini" type="info">{{ item.teamCount || 0 }} 班组</el-tag>
            </div>
          </div>
          <el-empty v-if="!clientsLoading && filteredClientList.length === 0" description="暂无业务系统" :image-size="60" />
        </div>
      </el-col>

      <!-- 班组数据 -->
      <el-col :span="20" :xs="24" v-loading="clientsLoading">
        <el-alert
          v-if="showSubSystemBindHint"
          title="请先在左侧选择已登记的业务系统；关联系统信息后，才可新增该系统下的班组"
          type="warning"
          :closable="false"
          show-icon
          class="mb8"
        />
        <el-form :model="queryParams" ref="queryForm" size="small" :inline="true" v-show="showSearch" label-width="68px">
          <el-form-item label="班组编码" prop="teamCode">
            <el-input v-model="queryParams.teamCode" placeholder="请输入班组编码" clearable style="width: 240px"
                      @keyup.enter.native="handleQuery"/>
          </el-form-item>
          <el-form-item label="班组名称" prop="teamName">
            <el-input v-model="queryParams.teamName" placeholder="请输入班组名称" clearable style="width: 240px"
                      @keyup.enter.native="handleQuery"/>
          </el-form-item>
          <el-form-item>
            <el-button type="primary" icon="el-icon-search" @click="handleQuery">搜索</el-button>
            <el-button icon="el-icon-refresh" @click="resetQuery">重置</el-button>
          </el-form-item>
        </el-form>
        <el-row :gutter="10" class="mb8">
          <el-col :span="1.5">
            <el-button type="primary" plain icon="el-icon-plus" size="mini" @click="handleAdd"
                       v-hasPermi="['sub-system:team:create']">新增</el-button>
          </el-col>
          <el-col :span="1.5">
            <el-button type="warning" plain icon="el-icon-download" size="mini" @click="handleExport" :loading="exportLoading"
                       v-hasPermi="['sub-system:team:list']">导出</el-button>
          </el-col>
          <el-col :span="1.5">
            <el-button
              type="danger"
              plain
              icon="el-icon-delete"
              size="mini"
              :disabled="checkedIds.length === 0"
              @click="handleDeleteBatch"
              v-if="isSuperAdmin"
            >批量删除</el-button>
          </el-col>
          <right-toolbar :showSearch.sync="showSearch" @queryTable="getList" />
        </el-row>
        <el-table v-loading="loading" :data="teamList" @selection-change="handleRowCheckboxChange">
          <el-table-column v-if="isSuperAdmin" type="selection" width="55" fixed="left"/>
          <el-table-column label="班组编码" align="center" prop="teamCode" width="150" :show-overflow-tooltip="true" />
          <el-table-column label="班组名称" align="center" prop="teamName" width="150" :show-overflow-tooltip="true" />
          <el-table-column label="车间编号" align="center" prop="workshopCode" width="110" :show-overflow-tooltip="true" />
          <el-table-column label="班组描述" align="center" prop="description" width="200" :show-overflow-tooltip="true" />
          <el-table-column label="班组长" align="center" prop="teamLeaderName" width="120" :show-overflow-tooltip="true" />
          <el-table-column label="外部关联" align="center" width="100">
            <template v-slot="scope">
              <el-tag :type="scope.row.externalRegistered === '1' ? 'success' : 'info'" size="mini">
                {{ scope.row.externalRegistered === '1' ? '已关联外部' : '未关联' }}
              </el-tag>
            </template>
          </el-table-column>
          <el-table-column label="创建时间" align="center" prop="createTime" width="180">
            <template v-slot="scope">
              <span>{{ parseTime(scope.row.createTime) }}</span>
            </template>
          </el-table-column>
          <el-table-column label="操作" align="center" width="200" fixed="right" class-name="small-padding fixed-width">
            <template v-slot="scope">
              <el-button size="mini" type="text" icon="el-icon-connection" @click="handleBind(scope.row)"
                         v-hasPermi="['sub-system:team:update']">关联外部</el-button>
              <el-button size="mini" type="text" icon="el-icon-edit" @click="handleUpdate(scope.row)"
                         v-hasPermi="['sub-system:team:update']">修改</el-button>
              <el-button size="mini" type="text" icon="el-icon-delete" @click="handleDelete(scope.row)"
                         v-hasPermi="['sub-system:team:delete']">删除</el-button>
            </template>
          </el-table-column>
        </el-table>
        <pagination v-show="total>0" :total="total" :page.sync="queryParams.pageNo" :limit.sync="queryParams.pageSize"
                    @pagination="getList"/>
      </el-col>
    </el-row>

    <el-dialog :title="title" :visible.sync="open" width="520px" append-to-body>
      <el-form ref="form" :model="form" :rules="formRules" label-width="90px">
        <el-form-item label="业务系统">
          <el-input :value="selectedClient ? selectedClient.name + ' (' + selectedClient.clientId + ')' : ''" disabled />
        </el-form-item>
        <el-form-item label="车间编号" prop="workshopCode">
          <el-input
            v-model="form.workshopCode"
            placeholder="请输入车间编号"
            maxlength="50"
            clearable
          />
        </el-form-item>
        <el-form-item v-if="form.id" label="班组编码">
          <el-input v-model="form.teamCode" disabled />
        </el-form-item>
        <el-form-item label="班组名称" prop="teamName">
          <el-input v-model="form.teamName" placeholder="请输入班组名称" />
        </el-form-item>
        <el-form-item label="班组描述" prop="description">
          <el-input v-model="form.description" type="textarea" placeholder="请输入班组描述" :rows="3" />
        </el-form-item>
        <el-form-item label="班组长" prop="teamLeaderId">
          <el-select v-model="form.teamLeaderId" placeholder="请选择班组长" clearable filterable style="width: 100%">
            <el-option
              v-for="item in userOptions"
              :key="item.id"
              :label="leaderOptionLabel(item)"
              :value="item.id"
            />
          </el-select>
        </el-form-item>
        <el-form-item v-if="!form.id" label="同步">
          <el-checkbox v-model="form.syncToExternal">同步新增至业务系统</el-checkbox>
          <div class="sync-hint">默认勾选：同步到业务系统，班组编码由接口返回；未配置班组接口时会报错，可取消勾选只建本地（编码取班组名称）。</div>
        </el-form-item>
        <el-form-item v-else label="同步业务系统">
          <el-checkbox v-model="form.syncToExternal">是否更新数据至业务系统</el-checkbox>
          <div class="sync-hint">勾选后把班组名称、班组长同步到业务系统（需已【关联外部】）；名称和班组长都没改时不调对方接口。修改车间编号会自动解除外部关联，需重新【关联外部】。</div>
        </el-form-item>
      </el-form>
      <div slot="footer" class="dialog-footer">
        <el-button type="primary" :loading="submitting" @click="submitForm">确 定</el-button>
        <el-button @click="cancel">取 消</el-button>
      </div>
    </el-dialog>

    <!-- 关联外部班组：对方系统已有班组时，选中后把对方编码回写本地，人员推送按编码调组 -->
    <el-dialog title="关联外部班组" :visible.sync="bindOpen" width="560px" append-to-body
               :close-on-click-modal="false">
      <el-form :model="bindForm" label-width="100px">
        <el-form-item label="班组名称">
          <el-input :value="bindForm.teamName + (bindForm.bound ? '（已关联 ' + bindForm.boundCode + '）' : '')" disabled />
        </el-form-item>
        <el-form-item label="车间编号" required>
          <el-input
            v-model="bindForm.workshopCode"
            placeholder="按该车间叶子的接口绑定查询外部班组"
            maxlength="50"
            clearable
            :disabled="bindLoading"
          />
        </el-form-item>
        <el-form-item label="外部班组">
          <div style="margin-bottom: 6px">
            <el-button size="mini" type="primary" plain :loading="bindLoading"
                       :disabled="!bindForm.workshopCode"
                       @click="loadExternalTeams">查询外部班组</el-button>
          </div>
          <el-select
            v-model="bindForm.externalTeamCode"
            filterable
            clearable
            :loading="bindLoading"
            :placeholder="bindLoading ? '正在查询外部班组…' : '选择对应的班组（名称 + 编码）'"
            style="width: 100%"
          >
            <el-option
              v-for="item in externalTeams"
              :key="item.teamCode"
              :label="item.teamName + '（' + item.teamCode + '）'"
              :value="item.teamCode"
            />
          </el-select>
          <div v-if="externalTeamTip" class="sync-hint">{{ externalTeamTip }}</div>
          <div class="sync-hint">保存后对方编码回写本地班组编码，人员同步时按编码调组</div>
        </el-form-item>
      </el-form>
      <div slot="footer" class="dialog-footer">
        <el-button v-if="bindForm.bound" type="danger" plain :loading="bindSubmitting" @click="submitBind(true)">解除关联</el-button>
        <el-button type="primary" :loading="bindSubmitting" :disabled="!bindForm.externalTeamCode" @click="submitBind(false)">保存关联</el-button>
        <el-button @click="bindOpen = false">取 消</el-button>
      </div>
    </el-dialog>

    <el-dialog :title="upload.title" :visible.sync="upload.open" width="400px" append-to-body>
      <el-alert
        :title="'当前系统：' + (selectedClient ? (selectedClient.name + ' (' + selectedClient.clientId + ')') : '未选择')"
        type="info"
        :closable="false"
        show-icon
        style="margin-bottom: 12px"
      />
      <el-upload
        ref="upload"
        :limit="1"
        accept=".xlsx, .xls"
        :headers="upload.headers"
        :action="uploadAction"
        :disabled="upload.isUploading"
        :on-progress="handleFileUploadProgress"
        :on-success="handleFileSuccess"
        :auto-upload="false"
        drag
      >
        <i class="el-icon-upload"></i>
        <div class="el-upload__text">将文件拖到此处，或<em>点击上传</em></div>
        <div class="el-upload__tip text-center" slot="tip">
          <div class="el-upload__tip">
            <el-checkbox v-model="upload.updateSupport" /> 是否更新已存在的班组（按班组编码）
          </div>
          <span>仅允许 xls/xlsx。车间编号可在模板中填写；所属部门可选。</span>
          <el-link type="primary" :underline="false" style="font-size:12px;vertical-align: baseline;" @click="importTemplate">下载模板</el-link>
        </div>
      </el-upload>
      <div slot="footer" class="dialog-footer">
        <el-button type="primary" @click="submitFileForm">确 定</el-button>
        <el-button @click="upload.open = false">取 消</el-button>
      </div>
    </el-dialog>

    <leaf-export-dialog
      :visible.sync="exportOpen"
      title="导出业务班组"
      :loading="exportLoading"
      :preset-sub-system-id="selectedClient && selectedClient.id"
      @confirm="submitExport"
    />
  </div>
</template>

<script>
import {
  createSubSystemTeam,
  deleteSubSystemTeam,
  deleteSubSystemTeamList,
  getSubSystemClientSimpleList,
  getSubSystemTeam,
  getSubSystemTeamPage,
  getSubSystemTeamUserSimpleList,
  getExternalTeamList,
  bindExternalTeam,
  importSubSystemTeamTemplate,
  exportSubSystemTeam,
  updateSubSystemTeam
} from '@/api/system/subSystemTeam'
import { getBaseHeader } from '@/utils/request'
import subSystemImportGate from '@/utils/subSystemImportGate'
import { escapeHtml } from '@/utils/escapeHtml'
import LeafExportDialog from '../components/LeafExportDialog.vue'

export default {
  name: 'SubSystemTeam',
  mixins: [subSystemImportGate],
  components: { LeafExportDialog },
  data() {
    return {
      loading: false,
      exportLoading: false,
      exportOpen: false,
      showSearch: true,
      total: 0,
      teamList: [],
      clientList: [],
      clientKeyword: '',
      selectedClient: null,
      userOptions: [],
      title: '',
      open: false,
      // 提交中：防双击重复创建
      submitting: false,
      checkedIds: [],
      upload: {
        open: false,
        title: '',
        isUploading: false,
        updateSupport: false,
        headers: getBaseHeader()
      },
      queryParams: {
        pageNo: 1,
        pageSize: 10,
        teamCode: undefined,
        teamName: undefined
      },
      form: {},
      rules: {
        teamName: [{ required: true, message: '班组名称不能为空', trigger: 'blur' }]
      },
      // 关联外部班组弹窗
      bindOpen: false,
      bindLoading: false,
      bindSubmitting: false,
      externalTeams: [],
      externalTeamTip: '',
      bindForm: {
        id: undefined,
        teamName: '',
        workshopCode: undefined,
        externalTeamCode: undefined,
        bound: false,
        boundCode: ''
      }
    }
  },
  computed: {
    isSuperAdmin() {
      const roles = (this.$store.getters && this.$store.getters.roles) || []
      return roles.includes('super_admin')
    },
    uploadAction() {
      const subSystemId = this.selectedClient && this.selectedClient.id
      const update = this.upload.updateSupport ? 'true' : 'false'
      return process.env.VUE_APP_BASE_API + '/admin-api/system/sub-system-team/import'
        + '?subSystemId=' + (subSystemId || '')
        + '&updateSupport=' + update
    },
    formRules() {
      return {
        workshopCode: [{ required: true, message: '车间编号不能为空', trigger: 'blur' }],
        teamName: [{ required: true, message: '班组名称不能为空', trigger: 'blur' }]
      }
    },
    filteredClientList() {
      const keyword = (this.clientKeyword || '').trim().toLowerCase()
      if (!keyword) {
        return this.clientList
      }
      return this.clientList.filter(item =>
        (item.name && item.name.toLowerCase().includes(keyword)) ||
        (item.clientId && item.clientId.toLowerCase().includes(keyword))
      )
    }
  },
  created() {
    this.loadClientList()
  },
  methods: {
    loadClientList() {
      return this.withClientsLoading(() => {
        return getSubSystemClientSimpleList(true).then(res => {
          this.clientList = res.data || []
          if (this.syncSelectedClientFromList()) {
            return
          }
          if (!this.selectedClient && this.clientList.length > 0) {
            this.handleClientClick(this.clientList[0])
          }
        })
      })
    },
    leaderOptionLabel(item) {
      const name = item && item.nickname ? String(item.nickname).trim() : ''
      const account = item && item.username ? String(item.username).trim() : ''
      if (name && account) {
        return name + '/' + account
      }
      return name || account
    },
    loadUserOptions() {
      if (!this.selectedClient || !this.selectedClient.id) {
        this.userOptions = []
        return
      }
      getSubSystemTeamUserSimpleList(this.selectedClient.id).then(res => {
        this.userOptions = res.data || []
      }).catch(() => {
        this.userOptions = []
      })
    },
    handleClientClick(item) {
      this.selectedClient = item
      this.queryParams.teamCode = undefined
      this.queryParams.teamName = undefined
      this.queryParams.pageNo = 1
      this.getList()
    },
    getList() {
      if (!this.selectedClient) {
        this.teamList = []
        this.total = 0
        return
      }
      const seq = (this._listSeq = (this._listSeq || 0) + 1)
      this.loading = true
      getSubSystemTeamPage({
        ...this.queryParams,
        subSystemId: this.selectedClient.id
      }).then(res => {
        if (seq !== this._listSeq) {
          return
        }
        this.teamList = res.data.list || []
        this.total = res.data.total || 0
      }).catch(() => {
        if (seq === this._listSeq) {
          this.teamList = []
          this.total = 0
        }
        // 加载失败（含切页主动取消）由请求拦截器统一处理
      }).finally(() => {
        if (seq === this._listSeq) {
          this.loading = false
        }
      })
    },
    handleQuery() {
      this.queryParams.pageNo = 1
      this.getList()
    },
    resetQuery() {
      this.resetForm('queryForm')
      this.queryParams.pageNo = 1
      this.getList()
    },
    resetFormData() {
      this.form = {
        id: undefined,
        subSystemId: this.selectedClient ? this.selectedClient.id : undefined,
        workshopCode: undefined,
        teamCode: undefined,
        teamName: undefined,
        description: undefined,
        teamLeaderId: undefined,
        // 默认同步新增至业务系统：先推外部成功、对方编码回写后再落本地；未配置班组接口时取消勾选仅建本地
        syncToExternal: true
      }
      this.resetForm('form')
    },
    cancel() {
      this.open = false
      this.resetFormData()
    },
    handleAdd() {
      this.ensureSubSystemBoundBeforeAction('新增班组', { requireConfirm: false }).then(() => {
        this.loadUserOptions()
        this.resetFormData()
        this.open = true
        this.title = '添加班组'
      }).catch(() => {})
    },
    handleExport() {
      this.exportOpen = true
    },
    submitExport(leaf) {
      const name = (leaf.label || '业务班组').replace(/[\\/:*?"<>|]/g, '_')
      this.exportLoading = true
      exportSubSystemTeam({
        subSystemId: leaf.subSystemId,
        workshopCode: leaf.workshopCode || ''
      }).then(response => {
        this.$download.excel(response, '业务班组-' + name + '.xls')
        this.exportOpen = false
      }).catch(() => {
        // 越权/接口失败由拦截器统一提示；弹窗保留，换叶子或稍后重试
      }).finally(() => {
        this.exportLoading = false
      })
    },
    handleImport() {
      this.ensureSubSystemBoundBeforeAction('导入').then(() => {
        this.upload.title = '导入班组 — ' + (this.selectedClient.name || '')
        this.upload.open = true
        this.upload.headers = getBaseHeader()
      }).catch(() => {})
    },
    importTemplate() {
      importSubSystemTeamTemplate().then(response => {
        this.$download.excel(response, '班组导入模板.xls')
      })
    },
    handleFileUploadProgress() {
      this.upload.isUploading = true
    },
    handleFileSuccess(response) {
      this.upload.open = false
      this.upload.isUploading = false
      if (this.$refs.upload) {
        this.$refs.upload.clearFiles()
      }
      if (response.code !== 0) {
        this.$modal.msgError(response.msg || '导入失败')
        return
      }
      const data = response.data || {}
      let text = '新建：' + ((data.createKeys && data.createKeys.length) || 0)
      ;(data.createKeys || []).forEach(k => { text += '<br />&nbsp;&nbsp;' + escapeHtml(k) })
      text += '<br />更新：' + ((data.updateKeys && data.updateKeys.length) || 0)
      ;(data.updateKeys || []).forEach(k => { text += '<br />&nbsp;&nbsp;' + escapeHtml(k) })
      const failMap = data.failureKeys || {}
      const failKeys = Object.keys(failMap)
      text += '<br />失败：' + failKeys.length
      failKeys.forEach(k => { text += '<br />&nbsp;&nbsp;' + escapeHtml(k) + '：' + escapeHtml(failMap[k]) })
      this.$alert(text, '导入结果', { dangerouslyUseHTMLString: true })
      this.getList()
      this.loadClientList()
    },
    submitFileForm() {
      this.$refs.upload.submit()
    },
    handleUpdate(row) {
      this.loadUserOptions()
      this.resetFormData()
      getSubSystemTeam(row.id).then(res => {
        this.form = {
          id: res.data.id,
          subSystemId: res.data.subSystemId,
          workshopCode: res.data.workshopCode,
          teamCode: res.data.teamCode,
          teamName: res.data.teamName,
          description: res.data.description,
          teamLeaderId: res.data.teamLeaderId,
          syncToExternal: true
        }
        this.open = true
        this.title = '修改班组'
      }).catch(() => {
        this.$modal.msgError('加载班组信息失败，请重试')
      })
    },
    handleBind(row) {
      this.externalTeams = []
      this.externalTeamTip = ''
      this.bindForm = {
        id: row.id,
        teamName: row.teamName,
        workshopCode: row.workshopCode || undefined,
        externalTeamCode: undefined,
        bound: row.externalRegistered === '1',
        boundCode: row.externalRegistered === '1' ? (row.teamCode || '') : ''
      }
      this.bindOpen = true
    },
    loadExternalTeams() {
      if (!this.selectedClient || !this.bindForm.workshopCode) {
        this.$modal.msgWarning('请先填写车间编号')
        return
      }
      this.bindLoading = true
      getExternalTeamList({
        subSystemId: this.selectedClient.id,
        workshopCode: this.bindForm.workshopCode
      }).then(res => {
        this.externalTeams = res.data || []
        this.externalTeamTip = this.externalTeams.length
          ? ('共 ' + this.externalTeams.length + ' 个班组，请选择与本地对应的班组')
          : '该车间没有查到外部班组'
        // 已关联时默认选中当前编码，便于核对
        if (this.bindForm.boundCode) {
          const hit = this.externalTeams.find(item => item.teamCode === this.bindForm.boundCode)
          if (hit) {
            this.bindForm.externalTeamCode = hit.teamCode
          }
        }
      }).catch(() => {
        this.externalTeams = []
        this.externalTeamTip = '查询外部班组失败'
      }).finally(() => {
        this.bindLoading = false
      })
    },
    submitBind(unbind) {
      if (unbind) {
        this.$modal.confirm('确认解除该班组与外部班组的关联？无人员引用时编码还原为班组名称，对方编码让出可关联给其他班组；仍有人员引用时编码保留，仅标记为未关联。').then(() => {
          this.bindSubmitting = true
          return bindExternalTeam(this.bindForm.id, '')
        }).then(() => {
          this.$modal.msgSuccess('已解除关联')
          this.bindOpen = false
          this.getList()
        }).catch(() => {
        }).finally(() => {
          this.bindSubmitting = false
        })
        return
      }
      if (!this.bindForm.externalTeamCode) {
        this.$modal.msgWarning('请选择外部班组')
        return
      }
      this.bindSubmitting = true
      bindExternalTeam(this.bindForm.id, this.bindForm.externalTeamCode).then(() => {
        this.$modal.msgSuccess('已关联外部班组 ' + this.bindForm.externalTeamCode)
        this.bindOpen = false
        this.getList()
      }).catch(() => {
        // 失败原因（接口未配置、编码冲突等）由请求拦截器统一提示
      }).finally(() => {
        this.bindSubmitting = false
      })
    },
    submitForm() {
      if (this.submitting) {
        return
      }
      this.$refs.form.validate(valid => {
        if (!valid) {
          return
        }
        this.submitting = true
        const payload = { ...this.form }
        if (!payload.id) {
          delete payload.teamCode
        }
        const request = payload.id ? updateSubSystemTeam : createSubSystemTeam
        request(payload).then(res => {
          const msg = res && res.msg
          const syncWarn = msg && (msg.indexOf('失败') !== -1 || msg.indexOf('未关联') !== -1 || msg.indexOf('未找到') !== -1)
          if (!payload.id && msg) {
            this.$message({
              type: 'warning',
              message: msg,
              duration: 8000,
              showClose: true
            })
          } else if (!payload.id && payload.syncToExternal) {
            this.$modal.msgSuccess('新增成功，已同步到业务系统')
          } else if (payload.id && syncWarn) {
            this.$message({
              type: 'warning',
              message: msg,
              duration: 8000,
              showClose: true
            })
          } else if (payload.id && msg) {
            this.$modal.msgSuccess(msg)
          } else {
            this.$modal.msgSuccess(payload.id ? '修改成功' : '新增成功')
          }
          this.open = false
          this.getList()
          this.loadClientList()
        }).catch(err => {
          const detail = err && err.message && err.message !== 'error' ? ('：' + err.message) : ''
          this.$modal.msgError((payload.id ? '修改失败' : '新增失败') + detail)
        }).finally(() => {
          this.submitting = false
        })
      })
    },
    handleDelete(row) {
      this.$modal.confirm('是否确认删除班组"' + row.teamName + '"？').then(() => {
        return deleteSubSystemTeam(row.id)
      }).then(() => {
        if (this.teamList && this.teamList.length === 1 && this.queryParams.pageNo > 1) {
          this.queryParams.pageNo -= 1
        }
        this.$modal.msgSuccess('删除成功')
        this.getList()
        this.loadClientList()
      }).catch(() => {})
    },
    handleDeleteBatch() {
      this.$modal.confirm('是否确认批量删除选中的班组？').then(() => {
        return deleteSubSystemTeamList(this.checkedIds)
      }).then(() => {
        const removing = (this.checkedIds || []).length
        if (this.teamList && this.teamList.length <= removing && this.queryParams.pageNo > 1) {
          this.queryParams.pageNo -= 1
        }
        this.$modal.msgSuccess('删除成功')
        this.checkedIds = []
        this.getList()
        this.loadClientList()
      }).catch(() => {})
    },
    handleRowCheckboxChange(selection) {
      this.checkedIds = selection.map(item => item.id)
    }
  }
}
</script>

<style lang="scss" scoped>
.sync-hint {
  color: #909399;
  font-size: 12px;
  line-height: 1.5;
  margin-top: 4px;
  white-space: normal;
  word-break: break-all;
}
.sync-hint.is-inline {
  margin-top: 0;
  line-height: 40px;
}
.sub-system-list {
  max-height: calc(100vh - 220px);
  overflow-y: auto;
}

.sub-system-item {
  padding: 12px 14px;
  margin-bottom: 8px;
  border: 1px solid #ebeef5;
  border-radius: 6px;
  cursor: pointer;
  transition: all 0.2s;

  &:hover,
  &.is-active {
    border-color: #409eff;
    background: #ecf5ff;
  }

  &__name {
    font-size: 14px;
    font-weight: 600;
    color: #303133;
    margin-bottom: 6px;
  }

  &__meta {
    display: flex;
    align-items: center;
    justify-content: space-between;
    font-size: 12px;
    color: #909399;
  }
}
</style>

