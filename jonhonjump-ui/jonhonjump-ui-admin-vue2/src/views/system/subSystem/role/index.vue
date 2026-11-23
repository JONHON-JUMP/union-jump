<template>
  <div class="app-container">
    <el-row :gutter="20">
      <!-- 左侧：业务系统列表（与业务菜单同款卡片） -->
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
              <el-tag size="mini" type="info">{{ item.roleCount || 0 }} 角色</el-tag>
            </div>
          </div>
          <el-empty v-if="!clientsLoading && filteredClientList.length === 0" description="暂无业务系统" :image-size="60" />
        </div>
      </el-col>

      <!-- 角色数据 -->
      <el-col :span="20" :xs="24" v-loading="clientsLoading">
        <el-alert
          v-if="showSubSystemBindHint"
          title="请先在左侧选择业务系统；有车间配置时可用车间筛选。人员日常授权在 JUMP 人员详情"
          type="warning"
          :closable="false"
          show-icon
          class="mb8"
        />
        <el-form :model="queryParams" ref="queryForm" size="small" :inline="true" v-show="showSearch" label-width="68px">
          <el-form-item v-if="workshopFilterOptions.length" label="车间" prop="workshopCode">
            <el-select
              v-model="queryParams.workshopCode"
              placeholder="车间筛选"
              clearable
              filterable
              style="width: 200px"
              @change="handleQuery"
            >
              <el-option
                v-for="item in workshopFilterOptions"
                :key="item.workshopCode"
                :label="(item.workshopName || '') + ' (' + item.workshopCode + ')'"
                :value="item.workshopCode"
              />
            </el-select>
          </el-form-item>
          <el-form-item label="角色名称" prop="name">
            <el-input v-model="queryParams.name" placeholder="请输入角色名称" clearable style="width: 240px"
                      @keyup.enter.native="handleQuery"/>
          </el-form-item>
          <el-form-item label="角色标识" prop="code">
            <el-input v-model="queryParams.code" placeholder="请输入角色标识" clearable style="width: 240px"
                      @keyup.enter.native="handleQuery"/>
          </el-form-item>
          <el-form-item label="状态" prop="status">
            <el-select v-model="queryParams.status" placeholder="角色状态" clearable style="width: 240px">
              <el-option v-for="dict in statusDictDatas" :key="parseInt(dict.value)" :label="dict.label" :value="parseInt(dict.value)"/>
            </el-select>
          </el-form-item>
          <el-form-item label="创建时间" prop="createTime">
            <el-date-picker v-model="queryParams.createTime" style="width: 240px" value-format="yyyy-MM-dd HH:mm:ss" type="daterange"
                            range-separator="-" start-placeholder="开始日期" end-placeholder="结束日期" :default-time="['00:00:00', '23:59:59']" />
          </el-form-item>
          <el-form-item>
            <el-button type="primary" icon="el-icon-search" @click="handleQuery">搜索</el-button>
            <el-button icon="el-icon-refresh" @click="resetQuery">重置</el-button>
          </el-form-item>
        </el-form>

        <el-row :gutter="10" class="mb8">
          <el-col :span="1.5">
            <el-button type="primary" plain icon="el-icon-plus" size="mini" @click="handleAdd"
                       v-hasPermi="['sub-system:role:create']">新增</el-button>
          </el-col>
          <el-col :span="1.5">
            <el-button type="info" plain icon="el-icon-upload2" size="mini" @click="handleImport"
                       v-hasPermi="['sub-system:role:create']">导入</el-button>
          </el-col>
          <el-col :span="1.5">
            <el-button type="warning" plain icon="el-icon-download" size="mini" @click="handleExport" :loading="exportLoading"
                       v-hasPermi="['sub-system:role:list']">导出</el-button>
          </el-col>
          <el-col :span="1.5">
            <el-button
              type="danger"
              plain
              icon="el-icon-delete"
              size="mini"
              :disabled="checkedIds.length === 0"
              @click="handleDeleteBatch"
              v-hasPermi="['sub-system:role:delete']"
            >批量删除</el-button>
          </el-col>
          <right-toolbar :showSearch.sync="showSearch" @queryTable="getList" />
        </el-row>

        <el-table v-loading="loading" :data="roleList" @selection-change="handleRowCheckboxChange">
          <el-table-column type="selection" width="55" fixed="left" />
          <el-table-column label="角色编号" prop="id" width="120" fixed="left" />
          <el-table-column label="角色名称" prop="name" :show-overflow-tooltip="true" width="150" fixed="left" />
          <el-table-column label="角色标识" prop="code" :show-overflow-tooltip="true" width="150" />
          <el-table-column label="车间编号" prop="workshopCode" width="110" :show-overflow-tooltip="true" />
          <el-table-column label="角色类型" prop="type" width="80">
            <template v-slot="scope">
              <dict-tag :type="DICT_TYPE.SYSTEM_ROLE_TYPE" :value="scope.row.type"/>
            </template>
          </el-table-column>
          <el-table-column label="显示顺序" prop="sort" width="100" />
          <el-table-column label="状态" align="center" width="100">
            <template v-slot="scope">
              <el-switch v-model="scope.row.status" :active-value="0" :inactive-value="1" @change="handleStatusChange(scope.row)"/>
            </template>
          </el-table-column>
          <el-table-column label="外部关联" align="center" width="110">
            <template v-slot="scope">
              <el-tag :type="scope.row.externalRoleId ? 'success' : 'info'" size="mini">
                {{ scope.row.externalRoleId ? '已关联外部' : '未关联' }}
              </el-tag>
            </template>
          </el-table-column>
          <el-table-column label="外部角色ID" prop="externalRoleId" min-width="170" :show-overflow-tooltip="true">
            <template v-slot="scope">
              <span>{{ scope.row.externalRoleId || '—' }}</span>
            </template>
          </el-table-column>
          <el-table-column label="创建时间" align="center" prop="createTime" width="180">
            <template v-slot="scope">
              <span>{{ parseTime(scope.row.createTime) }}</span>
            </template>
          </el-table-column>
          <el-table-column label="操作" align="center" width="330" fixed="right" class-name="small-padding fixed-width">
            <template v-slot="scope">
              <el-button size="mini" type="text" icon="el-icon-edit" @click="handleUpdate(scope.row)"
                         v-hasPermi="['sub-system:role:update']">修改</el-button>
              <el-button size="mini" type="text" icon="el-icon-connection" @click="handleBind(scope.row)"
                         v-hasPermi="['sub-system:role:update']">关联外部</el-button>
              <el-button size="mini" type="text" icon="el-icon-circle-check" @click="handleMenu(scope.row)"
                         v-hasPermi="['sub-system:role:update']">菜单权限</el-button>
              <el-button size="mini" type="text" icon="el-icon-menu" @click="handleQuickNav(scope.row)"
                         v-hasPermi="['sub-system:role:update']">快捷导航</el-button>
              <el-button size="mini" type="text" icon="el-icon-delete" @click="handleDelete(scope.row)"
                         v-hasPermi="['sub-system:role:delete']">删除</el-button>
            </template>
          </el-table-column>
        </el-table>

        <pagination v-show="total>0" :total="total" :page.sync="queryParams.pageNo" :limit.sync="queryParams.pageSize"
                    @pagination="getList"/>
      </el-col>
    </el-row>

    <!-- 新增/修改：关闭销毁表单，避免下次 resetFields 踩到上次残留字段 -->
    <el-dialog :title="title" :visible.sync="open" width="560px" append-to-body destroy-on-close>
      <el-form ref="form" :model="form" :rules="formRules" label-width="110px">
        <el-form-item label="业务系统">
          <el-input :value="selectedClient ? selectedClient.name + ' (' + selectedClient.clientId + ')' : ''" disabled />
        </el-form-item>
        <el-form-item label="角色名称" prop="name">
          <el-input v-model="form.name" placeholder="请输入角色名称" maxlength="30" />
        </el-form-item>
        <el-form-item label="角色标识" prop="code">
          <el-input v-model="form.code" placeholder="请输入角色标识" maxlength="100" />
        </el-form-item>
        <el-form-item label="角色顺序" prop="sort">
          <el-input-number v-model="form.sort" controls-position="right" :min="0" />
        </el-form-item>
        <el-form-item label="状态" prop="status">
          <el-radio-group v-model="form.status">
            <el-radio v-for="dict in statusDictDatas" :key="parseInt(dict.value)" :label="parseInt(dict.value)">{{ dict.label }}</el-radio>
          </el-radio-group>
        </el-form-item>
        <el-form-item label="车间编号" prop="workshopCode">
          <el-select
            v-if="workshopFilterOptions.length"
            v-model="form.workshopCode"
            placeholder="请选择车间叶子，没有车间维度可留空"
            clearable
            filterable
            style="width: 100%"
            @change="refreshRoleCreateBinding"
          >
            <el-option
              v-for="item in workshopFilterOptions"
              :key="item.workshopCode"
              :label="(item.workshopName || '') + ' (' + item.workshopCode + ')'"
              :value="item.workshopCode"
            />
          </el-select>
          <el-input
            v-else
            v-model="form.workshopCode"
            placeholder="该系统没有车间叶子，可留空"
            maxlength="50"
            clearable
            @change="refreshRoleCreateBinding"
          />
          <div class="form-tip">写在角色自身。开了车间维度时，同步注册才必须选择叶子</div>
        </el-form-item>
        <template v-if="!form.id">
          <el-form-item label="同步注册">
            <el-checkbox v-model="form.syncToExternal">同步注册到外部系统</el-checkbox>
            <div class="form-tip">新建后同时在业务系统建同名角色，成功后自动回存外部角色</div>
          </el-form-item>
          <div v-if="form.syncToExternal" class="form-tip" style="margin: -8px 0 12px 110px">
            <div>对方系统角色名固定为 车间编号_角色名称</div>
            <div v-if="syncRoleNamePreview">将同步角色名：<b>{{ syncRoleNamePreview }}</b></div>
          </div>
        </template>
        <div v-else class="form-tip" style="margin: 0 0 12px 110px">只修改 JUMP 本地，不同步到业务系统</div>
      </el-form>
      <div slot="footer" class="dialog-footer">
        <el-button type="primary" :loading="submitting" @click="submitForm">确 定</el-button>
        <el-button @click="cancel">取 消</el-button>
      </div>
    </el-dialog>

    <!-- 关联外部角色：绑定外部系统已有角色的 roleId，之后分配角色按 ID 同步 -->
    <el-dialog title="关联外部角色" :visible.sync="bindOpen" width="560px" append-to-body
               custom-class="bind-external-role-dialog" :close-on-click-modal="false">
      <el-form :model="bindForm" label-width="100px">
        <el-form-item label="角色名称">
          <el-input :value="bindForm.name + (bindForm.externalRoleId ? '（已关联 ' + bindForm.externalRoleId + '）' : '')" disabled />
        </el-form-item>
        <el-form-item label="车间" required>
          <el-select
            v-if="workshopFilterOptions.length"
            v-model="bindForm.workshopCode"
            placeholder="请选择车间叶子"
            clearable
            filterable
            style="width: 100%"
            :disabled="bindLoading"
            @change="onBindFilterChange"
          >
            <el-option
              v-for="item in workshopFilterOptions"
              :key="item.workshopCode"
              :label="(item.workshopName || '') + ' (' + item.workshopCode + ')'"
              :value="item.workshopCode"
            />
          </el-select>
          <el-input
            v-else
            v-model="bindForm.workshopCode"
            placeholder="该系统没有车间叶子，请填写车间编号"
            maxlength="50"
            clearable
            :disabled="bindLoading"
            @change="onBindFilterChange"
          />
          <div class="form-tip">优先用角色上的车间编号；查询/注册外部角色时必填</div>
        </el-form-item>
        <el-form-item label="外部角色">
          <div style="margin-bottom: 6px">
            <el-button size="mini" type="primary" plain :loading="bindLoading"
                       :disabled="!bindForm.workshopCode"
                       @click="loadExternalRoles">查询外部角色</el-button>
            <el-button size="mini" type="primary" plain :loading="bindRegistering"
                       :disabled="!bindForm.workshopCode"
                       @click="pushRegisterFromBind">新增外部角色</el-button>
          </div>
          <el-select
            ref="externalRoleSelect"
            :key="'ext-role-' + externalRoles.length + '-' + (bindForm.workshopCode || '')"
            v-model="bindForm.externalRoleId"
            filterable
            clearable
            :loading="bindLoading"
            :placeholder="bindLoading ? '正在查询外部角色…' : '选择对应的角色（角色名 + roleId）'"
            popper-class="external-role-dropdown"
            style="width: 100%"
          >
            <el-option
              v-for="item in externalRoles"
              :key="item.roleId"
              :label="item.roleName + '（' + item.roleId + '）'"
              :value="item.roleId"
            />
          </el-select>
          <div v-if="externalRoleTip" class="form-tip">{{ externalRoleTip }}</div>
          <div class="form-tip">绑定后「分配角色」勾选同步时按此 ID 上挂；对方系统手工挂的其他角色不受影响</div>
        </el-form-item>
      </el-form>
      <div slot="footer" class="dialog-footer">
        <el-button v-if="bindForm.bound" type="danger" plain :loading="bindSubmitting" @click="submitBind(true)">解除关联</el-button>
        <el-button type="primary" :loading="bindSubmitting" :disabled="!bindForm.externalRoleId" @click="submitBind(false)">保存关联</el-button>
        <el-button @click="bindOpen = false">取 消</el-button>
      </div>
    </el-dialog>

    <!-- 分配菜单权限（含目录/页面/按钮；数据范围在业务系统本地配置） -->
    <el-dialog title="分配菜单权限" :visible.sync="openMenu" width="500px" append-to-body>
      <el-form :model="menuForm" label-width="80px">
        <el-form-item label="角色名称">
          <el-input v-model="menuForm.name" disabled />
        </el-form-item>
        <el-form-item label="角色标识">
          <el-input v-model="menuForm.code" disabled />
        </el-form-item>
        <el-form-item label="菜单权限">
          <div style="margin-bottom: 8px; color: #909399; font-size: 12px;">可勾选目录、页面及按钮权限；勾选页面时也会自动带上该页按钮。数据范围请在业务系统本地配置。</div>
          <el-checkbox v-model="menuExpand" @change="handleCheckedTreeExpand($event, 'menu')">展开/折叠</el-checkbox>
          <el-checkbox v-model="menuNodeAll" @change="handleCheckedTreeNodeAll($event, 'menu')">全选/全不选</el-checkbox>
          <el-tree
            class="tree-border"
            :data="menuOptions"
            show-checkbox
            ref="menu"
            node-key="id"
            :check-strictly="menuCheckStrictly"
            empty-text="加载中，请稍后"
            :props="defaultProps"
          />
        </el-form-item>
      </el-form>
      <div slot="footer" class="dialog-footer">
        <el-button type="primary" :disabled="!menuChecksReady" @click="submitMenu">确 定</el-button>
        <el-button @click="openMenu = false">取 消</el-button>
      </div>
    </el-dialog>

    <role-quick-nav-dialog
      :visible.sync="openQuickNav"
      :role-name="quickNavForm.name"
      :role-code="quickNavForm.code"
      :menu-tree="quickNavMenuTree"
      :leaf-menu-ids="quickNavLeafMenuIds"
      :menu-ids="quickNavMenuIds"
      :loaded="quickNavLoaded"
      :saving="quickNavSaving"
      @save="submitQuickNav"
    />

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
            <el-checkbox v-model="upload.updateSupport" /> 是否更新已存在的角色（按角色标识）
          </div>
          <span>仅允许 xls/xlsx。须先选择并确认关联业务系统。</span>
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
      title="导出业务角色"
      :loading="exportLoading"
      :preset-sub-system-id="selectedClient && selectedClient.id"
      :preset-workshop-code="queryParams.workshopCode || ''"
      @confirm="submitExport"
    />
  </div>
</template>

<script>
import {
  assignSubSystemRoleMenu,
  bindSubSystemExternalRole,
  createSubSystemRole,
  deleteSubSystemRole,
  deleteSubSystemRoleList,
  getSubSystemClientSimpleList,
  getSubSystemExternalRoleList,
  getSubSystemMenuSimpleList,
  getSubSystemRole,
  getSubSystemRoleMenuIds,
  getSubSystemRolePage,
  importSubSystemRoleTemplate,
  exportSubSystemRole,
  registerSubSystemRole,
  updateSubSystemRole,
  updateSubSystemRoleStatus
} from '@/api/system/subSystemRole'
import { getLeafApiBindings, bindingLabel } from '@/api/system/subSystemApiBinding'
import { getSubSystemRoleCreateApis } from '@/api/system/subSystemApiConfig'
import { getSubSystemRoleQuickNavList, saveSubSystemRoleQuickNav } from '@/api/system/subSystem/roleQuickNav'
import { buildSubSystemRoleQuickNavCheckTree, getSubSystemQuickNavLeafIds } from '@/utils/roleQuickNavMenus'
import { restoreRoleMenuCheckedKeys } from '@/utils/roleMenuTree'
import RoleQuickNavDialog from '@/views/system/components/RoleQuickNavDialog.vue'
import { refreshPortalMenusAfterAdminChange } from '@/utils/portalMenuRefresh'
import { CommonStatusEnum } from '@/utils/constants'
import { DICT_TYPE, ensureDictDatas, getDictDatas } from '@/utils/dict'
import { getBaseHeader } from '@/utils/request'
import subSystemImportGate from '@/utils/subSystemImportGate'
import { escapeHtml } from '@/utils/escapeHtml'
import workshopLeftNav from '../mixins/workshopLeftNav'
import LeafExportDialog from '../components/LeafExportDialog.vue'

export default {
  name: 'SubSystemRole',
  mixins: [subSystemImportGate, workshopLeftNav],
  components: { RoleQuickNavDialog, LeafExportDialog },
  data() {
    return {
      loading: false,
      exportLoading: false,
      exportOpen: false,
      submitting: false,
      showSearch: true,
      total: 0,
      roleList: [],
      clientList: [],
      clientKeyword: '',
      /** mixin 左侧树叶子计数字段 */
      leftNavCountKey: 'roleCount',
      selectedClient: null,
      roleCreateApis: [],
      bindOpen: false,
      bindLoading: false,
      bindSubmitting: false,
      bindRegistering: false,
      externalRoles: [],
      externalRoleTip: '',
      bindForm: {},
      title: '',
      open: false,
      openMenu: false,
      openQuickNav: false,
      quickNavLoaded: false,
      quickNavSaving: false,
      quickNavForm: {},
      quickNavMenuTree: [],
      quickNavLeafMenuIds: [],
      quickNavMenuIds: [],
      menuExpand: false,
      menuNodeAll: false,
      menuCheckStrictly: true,
      menuChecksReady: false,
      menuOptions: [],
      menuForm: {},
      checkedIds: [],
      flatMenuList: [],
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
        name: undefined,
        code: undefined,
        status: undefined,
        workshopCode: undefined,
        createTime: []
      },
      form: {},
      defaultProps: {
        label: 'name',
        children: 'children'
      },
      rules: {
        name: [{ required: true, message: '角色名称不能为空', trigger: 'blur' }],
        code: [{ required: true, message: '角色标识不能为空', trigger: 'blur' }],
        sort: [{ required: true, message: '角色顺序不能为空', trigger: 'blur' }],
        status: [{ required: true, message: '状态不能为空', trigger: 'change' }]
      }
    }
  },
  computed: {
    statusDictDatas() {
      return getDictDatas(DICT_TYPE.COMMON_STATUS)
    },
    filteredClientList() {
      const keyword = (this.clientKeyword || '').trim().toLowerCase()
      if (!keyword) {
        return this.clientList
      }
      return (this.clientList || []).filter(item =>
        (item.name && item.name.toLowerCase().includes(keyword)) ||
        (item.clientId && item.clientId.toLowerCase().includes(keyword))
      )
    },
    syncWorkshopRequired() {
      if (!this.form || this.form.id || !this.form.syncToExternal) {
        return false
      }
      return !!(this.selectedClient && this.selectedClient.workshopScopeEnabled)
        && this.workshopFilterOptions.length > 0
    },
    syncRoleNamePreview() {
      if (!this.form || !this.form.syncToExternal) {
        return ''
      }
      const workshop = (this.form.workshopCode || '').trim()
      const name = (this.form.name || '').trim()
      if (!workshop || !name) {
        return ''
      }
      const prefix = workshop + '_'
      return name.startsWith(prefix) ? name : (prefix + name)
    },
    formRules() {
      if (this.form && this.form.syncToExternal && !this.form.id && this.syncWorkshopRequired) {
        return Object.assign({}, this.rules, {
          workshopCode: [{ required: true, message: '请选择车间', trigger: 'change' }]
        })
      }
      return this.rules
    },
    uploadAction() {
      const id = this.selectedClient && this.selectedClient.id
      const update = this.upload.updateSupport ? 'true' : 'false'
      return process.env.VUE_APP_BASE_API + '/admin-api/system/sub-system-role/import'
        + '?subSystemId=' + (id || '')
        + '&updateSupport=' + update
    },
  },
  created() {
    ensureDictDatas(DICT_TYPE.COMMON_STATUS).finally(() => {
      this.loadClientList()
    })
  },
  methods: {
    loadClientList() {
      return this.withClientsLoading(() => {
        return Promise.all([
          getSubSystemClientSimpleList(true),
          this.loadWorkshopList()
        ]).then(([clientRes]) => {
          this.clientList = (clientRes && clientRes.data) || []
          if (this.syncSelectedClientFromList()) {
            return
          }
          if (!this.selectedClient && this.clientList.length > 0) {
            this.handleClientClick(this.clientList[0])
          }
        })
      })
    },
    onWorkshopNavSelected(item) {
      this.queryParams.name = undefined
      this.queryParams.code = undefined
      this.queryParams.status = undefined
      this.queryParams.workshopCode = item.workshopCode
      this.queryParams.createTime = []
      this.queryParams.pageNo = 1
      this.getList()
    },
    onSystemNavSelected(item) {
      this.handleClientClick(item)
    },
    handleClientClick(item) {
      this.leftNavMode = 'system'
      this.selectedWorkshop = null
      this.selectedClient = item
      this.queryParams.name = undefined
      this.queryParams.code = undefined
      this.queryParams.status = undefined
      this.queryParams.workshopCode = undefined
      this.queryParams.createTime = []
      this.queryParams.pageNo = 1
      this.getList()
    },
    getList() {
      if (!this.selectedClient) {
        this.roleList = []
        this.total = 0
        return
      }
      const seq = (this._listSeq = (this._listSeq || 0) + 1)
      this.loading = true
      getSubSystemRolePage({
        ...this.queryParams,
        subSystemId: this.selectedClient.id,
        workshopCode: this.selectedWorkshop ? this.selectedWorkshop.workshopCode : this.queryParams.workshopCode
      }).then(res => {
        if (seq !== this._listSeq) {
          return
        }
        this.roleList = res.data.list || []
        this.total = res.data.total || 0
      }).catch(() => {
        if (seq === this._listSeq) {
          this.roleList = []
          this.total = 0
        }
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
        name: undefined,
        code: undefined,
        sort: 0,
        status: CommonStatusEnum.ENABLE,
        dataScope: undefined,
        deptCheckStrictly: false,
        menuCheckStrictly: true,
        // 默认同步注册：新建即在对方建角色（车间编号_角色名称）
        syncToExternal: true,
        apiSubSystemId: undefined,
        apiLabel: '',
        workshopCode: this.selectedWorkshop ? this.selectedWorkshop.workshopCode : undefined
      }
      // 只清校验，不调用 resetFields。关过一次后再 resetFields，ElementUI 会对没有 prop 的表单项执行 indexOf，直接报错，修改弹窗打不开
      this.$nextTick(() => {
        if (this.$refs.form && typeof this.$refs.form.clearValidate === 'function') {
          this.$refs.form.clearValidate()
        }
      })
    },
    cancel() {
      this.open = false
      this.resetFormData()
    },
    handleAdd() {
      this.ensureSubSystemBoundBeforeAction('新增角色', { requireConfirm: false }).then(() => {
        this.resetFormData()
        this.open = true
        this.title = '添加业务系统角色'
        this.refreshRoleCreateBinding()
      }).catch(() => {})
    },
    /** 可选「角色新增」接口目标（接口管理中 role_create 已启用） */
    loadRoleCreateApis() {
      return getSubSystemRoleCreateApis().then(res => {
        this.roleCreateApis = res.data || []
      }).catch(() => {
        this.roleCreateApis = []
      })
    },
    handleSyncToExternalChange() {
      if (this.form.syncToExternal) {
        this.refreshRoleCreateBinding()
      }
    },
    refreshRoleCreateBinding() {
      const subSystemId = this.form.subSystemId || (this.selectedClient && this.selectedClient.id)
      this.applyLeafBinding(this.form, subSystemId, this.form.workshopCode, 'role_create')
    },
    applyLeafBinding(target, subSystemId, workshopCode, scene) {
      if (!target) {
        return Promise.resolve()
      }
      target.apiSubSystemId = undefined
      target.apiLabel = ''
      if (!subSystemId) {
        return Promise.resolve()
      }
      return getLeafApiBindings(subSystemId, workshopCode).then(res => {
        const hit = ((res.data && res.data.bindings) || []).find(item => item.scene === scene)
        if (!hit) {
          return
        }
        target.apiSubSystemId = hit.apiSubSystemId
        target.apiLabel = bindingLabel(hit)
      }).catch(() => {})
    },
    handleExport() {
      this.exportOpen = true
    },
    submitExport(leaf) {
      const name = (leaf.label || '业务角色').replace(/[\\/:*?"<>|]/g, '_')
      this.exportLoading = true
      exportSubSystemRole({
        subSystemId: leaf.subSystemId,
        workshopCode: leaf.workshopCode || ''
      }).then(response => {
        this.$download.excel(response, '业务角色-' + name + '.xls')
        this.exportOpen = false
      }).catch(() => {
        // 越权/接口失败由拦截器统一提示；弹窗保留，换叶子或稍后重试
      }).finally(() => {
        this.exportLoading = false
      })
    },
    handleImport() {
      this.ensureSubSystemBoundBeforeAction('导入').then(() => {
        this.upload.title = '导入业务系统角色 — ' + (this.selectedClient.name || '')
        this.upload.open = true
        this.upload.headers = getBaseHeader()
      }).catch(() => {})
    },
    importTemplate() {
      importSubSystemRoleTemplate().then(response => {
        this.$download.excel(response, '业务系统角色导入模板.xls')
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
      getSubSystemRole(row.id).then(res => {
        this.form = {
          id: res.data.id,
          subSystemId: res.data.subSystemId,
          name: res.data.name,
          code: res.data.code,
          sort: res.data.sort,
          status: res.data.status,
          workshopCode: res.data.workshopCode
        }
        this.open = true
        this.title = '修改业务系统角色'
        // 记录原 code，保存时若变更要二次确认（子系统按 code 判断 admin/super_admin）
        this._originalCode = res.data.code
        this.$nextTick(() => {
          if (this.$refs.form && typeof this.$refs.form.clearValidate === 'function') {
            this.$refs.form.clearValidate()
          }
        })
      }).catch(() => {
        this.$modal.msgError('加载角色信息失败，请重试')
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
        const payload = {
          id: this.form.id,
          subSystemId: this.form.subSystemId,
          name: this.form.name,
          code: this.form.code,
          sort: this.form.sort,
          status: this.form.status,
          workshopCode: this.form.workshopCode
        }
        if (!this.form.id && this.form.syncToExternal) {
          payload.syncToExternal = true
          payload.apiSubSystemId = this.form.apiSubSystemId
        }
        const request = this.form.id ? updateSubSystemRole : createSubSystemRole
        const doSubmit = () => {
          request(payload).then(res => {
            if (!this.form.id && res && res.msg) {
              this.$modal.msgWarning(res.msg)
            } else {
              this.$modal.msgSuccess(this.form.id ? '修改成功'
                : (this.form.syncToExternal ? '新增成功，已同步注册并关联外部角色' : '新增成功'))
            }
            this.open = false
            this.getList()
            this.loadClientList()
          }).catch(() => {
            // 具体原因由请求拦截器提示（角色重名、外部同名、已分配等）
          }).finally(() => {
            this.submitting = false
          })
        }
        if (this.form.id && this._originalCode && payload.code !== this._originalCode) {
          this.$confirm('角色标识（code）是子系统判断权限的依据，修改后可能影响已对接的系统（如 admin/super_admin）。确定修改吗？',
            '修改角色标识', { type: 'warning', confirmButtonText: '确定修改', cancelButtonText: '取消' })
            .then(doSubmit)
            .catch(() => {})
          return
        }
        doSubmit()
      })
    },
    /** 关联外部角色：把对方系统已有角色的 roleId 绑到本地角色 */
    handleBind(row) {
      this.bindForm = {
        id: row.id,
        subSystemId: row.subSystemId,
        name: row.name,
        externalRoleId: row.externalRoleId || undefined,
        apiSubSystemId: undefined,
        apiLabel: '',
        workshopCode: row.workshopCode || this.inferWorkshopFromRoleName(row.name),
        bound: !!row.externalRoleId,
        boundRoleId: row.externalRoleId || undefined
      }
      this.externalRoles = []
      this.externalRoleTip = ''
      this.bindOpen = true
      this.applyLeafBinding(this.bindForm, this.bindForm.subSystemId, this.bindForm.workshopCode, 'role_query')
    },
    onBindFilterChange() {
      this.bindForm.externalRoleId = this.bindForm.boundRoleId || undefined
      this.externalRoles = []
      this.externalRoleTip = ''
      this.applyLeafBinding(this.bindForm, this.bindForm.subSystemId, this.bindForm.workshopCode, 'role_query')
    },
    /** 角色名带「车间_」前缀时直接取前缀当车间 */
    inferWorkshopFromRoleName(name) {
      const n = (name || '').trim()
      const idx = n.indexOf('_')
      return idx > 0 ? n.substring(0, idx) : undefined
    },
    loadExternalRoles(silent) {
      if (!this.bindForm.workshopCode) {
        this.externalRoleTip = '请先选择车间'
        if (!silent) {
          this.$modal.msgWarning(this.externalRoleTip)
        }
        return
      }
      if (!this.bindForm.apiSubSystemId) {
        this.applyLeafBinding(this.bindForm, this.bindForm.subSystemId, this.bindForm.workshopCode, 'role_query').then(() => {
          if (!this.bindForm.apiSubSystemId) {
            this.externalRoleTip = '暂时无法查询外部角色'
            if (!silent) {
              this.$modal.msgWarning(this.externalRoleTip)
            }
            return
          }
          this.loadExternalRoles(silent)
        })
        return
      }
      this.bindLoading = true
      this.externalRoleTip = ''
      getSubSystemExternalRoleList(this.bindForm.apiSubSystemId, this.bindForm.workshopCode, this.bindForm.name).then(res => {
        this.externalRoles = res.data || []
        if (!this.externalRoles.length) {
          this.externalRoleTip = '没有查到外部角色（已按车间列表和当前角色名查询）'
          if (!silent) {
            this.$modal.msgWarning(this.externalRoleTip)
          }
          return
        }
        this.externalRoleTip = '共 ' + this.externalRoles.length + ' 个。当前角色名已按全系统补查，点开下拉按角色名或 roleId 选择'
        const current = this.bindForm.externalRoleId
        const stillThere = current && this.externalRoles.some(item => item.roleId === current)
        if (stillThere) {
          return
        }
        const wanted = (this.bindForm.name || '').trim().toLowerCase()
        const workshop = (this.bindForm.workshopCode || '').trim().toLowerCase()
        const prefixed = workshop && wanted.indexOf(workshop + '_') !== 0
          ? (workshop + '_' + wanted) : ''
        const hit = this.externalRoles.find(item => (item.roleName || '').trim().toLowerCase() === wanted)
          || (prefixed ? this.externalRoles.find(item => (item.roleName || '').trim().toLowerCase() === prefixed) : null)
        if (hit) {
          this.bindForm.externalRoleId = hit.roleId
        }
      }).catch(() => {
        this.externalRoles = []
        this.externalRoleTip = '查询外部角色失败，请确认车间后重试'
      }).finally(() => {
        this.bindLoading = false
      })
    },
    /** 对方系统没有对应角色时，直接调「角色新增」注册（后端自动按 车间_角色名 推送并回存 roleId） */
    pushRegisterFromBind() {
      if (!this.bindForm.workshopCode) {
        this.$modal.msgWarning('请先选择车间')
        return
      }
      const subSystemId = this.bindForm.subSystemId
      getLeafApiBindings(subSystemId, this.bindForm.workshopCode).then(res => {
        const hit = ((res.data && res.data.bindings) || []).find(item => item.scene === 'role_create')
        this.$modal.confirm('将按 车间编号_角色名称 注册到业务系统？').then(() => {
          this.bindRegistering = true
          return registerSubSystemRole(this.bindForm.id, {
            apiSubSystemId: hit && hit.apiSubSystemId ? hit.apiSubSystemId : undefined,
            workshopCode: this.bindForm.workshopCode
          })
        }).then(res2 => {
          if (!res2) {
            return
          }
          if (res2.msg) {
            this.$modal.msgWarning(res2.msg)
          } else {
            this.$modal.msgSuccess('注册成功')
          }
          this.getList()
          return this.loadExternalRoles()
        }).catch(() => {}).finally(() => {
          this.bindRegistering = false
        })
      }).catch(() => {
        this.$modal.msgError('暂时无法注册到业务系统')
      })
    },
    /** 保存/解除关联（解除后该角色不参与外部同步） */
    submitBind(unbind) {
      const action = unbind ? '解除关联' : '保存关联'
      const roleId = unbind ? '' : this.bindForm.externalRoleId
      this.bindSubmitting = true
      bindSubSystemExternalRole(this.bindForm.id, roleId).then(() => {
        this.$modal.msgSuccess(action + '成功')
        this.bindOpen = false
        this.getList()
      }).catch(() => {
        this.$modal.msgError(action + '失败，请重试')
      }).finally(() => {
        this.bindSubmitting = false
      })
    },
    handleDelete(row) {
      this.$modal.confirm('是否确认删除角色"' + row.name + '"？').then(() => {
        return deleteSubSystemRole(row.id)
      }).then(() => {
        if (this.roleList && this.roleList.length === 1 && this.queryParams.pageNo > 1) {
          this.queryParams.pageNo -= 1
        }
        this.$modal.msgSuccess('删除成功')
        this.getList()
        this.loadClientList()
      }).catch(() => {})
    },
    handleDeleteBatch() {
      this.$modal.confirm('是否确认批量删除选中的业务系统角色？').then(() => {
        return deleteSubSystemRoleList(this.checkedIds)
      }).then(() => {
        const removing = (this.checkedIds || []).length
        if (this.roleList && this.roleList.length <= removing && this.queryParams.pageNo > 1) {
          this.queryParams.pageNo -= 1
        }
        this.$modal.msgSuccess('删除成功')
        this.checkedIds = []
        this.getList()
        this.loadClientList()
      }).catch(() => {})
    },
    handleStatusChange(row) {
      const text = row.status === CommonStatusEnum.ENABLE ? '启用' : '停用'
      this.$modal.confirm('确认要"' + text + '""' + row.name + '"角色吗?').then(() => {
        return updateSubSystemRoleStatus(row.id, row.status)
      }).then(() => {
        this.$modal.msgSuccess(text + '成功')
      }).catch(() => {
        row.status = row.status === CommonStatusEnum.ENABLE ? CommonStatusEnum.DISABLE : CommonStatusEnum.ENABLE
      })
    },
    handleMenu(row) {
      this.menuForm = {
        roleId: row.id,
        name: row.name,
        code: row.code
      }
      this.menuExpand = false
      this.menuNodeAll = false
      this.menuChecksReady = false
      this.openMenu = true
      getSubSystemMenuSimpleList(row.subSystemId).then(res => {
        const allMenus = res.data || []
        this.flatMenuList = allMenus
        this.menuOptions = this.handleTree(allMenus, 'id')
        this.$nextTick(() => {
          getSubSystemRoleMenuIds(row.id).then(menuRes => {
            restoreRoleMenuCheckedKeys(
              this,
              this.$refs.menu,
              menuRes.data || [],
              value => { this.menuCheckStrictly = value },
              () => { this.menuChecksReady = true },
              allMenus
            )
          })
        })
      })
    },
    handleQuickNav(row) {
      this.quickNavForm = {
        roleId: row.id,
        subSystemId: row.subSystemId,
        name: row.name,
        code: row.code
      }
      this.quickNavMenuTree = []
      this.quickNavLeafMenuIds = []
      this.quickNavMenuIds = []
      this.quickNavLoaded = false
      this.openQuickNav = true
      Promise.all([
        getSubSystemMenuSimpleList(row.subSystemId),
        getSubSystemRoleMenuIds(row.id),
        getSubSystemRoleQuickNavList(row.id)
      ]).then(([menuRes, roleMenuRes, quickNavRes]) => {
        const allMenus = menuRes.data || []
        const roleMenuIds = roleMenuRes.data || []
        this.quickNavMenuTree = buildSubSystemRoleQuickNavCheckTree(allMenus, roleMenuIds)
        this.quickNavLeafMenuIds = getSubSystemQuickNavLeafIds(allMenus, roleMenuIds)
        this.quickNavMenuIds = (quickNavRes.data && quickNavRes.data.menuIds) || []
        this.quickNavLoaded = true
      }).catch(() => {
        this.quickNavLoaded = false
        this.$modal.msgError('加载快捷导航菜单失败')
        this.openQuickNav = false
      })
    },
    submitQuickNav(menuIds) {
      this.quickNavSaving = true
      saveSubSystemRoleQuickNav({
        subSystemId: this.quickNavForm.subSystemId,
        roleId: this.quickNavForm.roleId,
        menuIds: menuIds || []
      }).then(() => {
        this.$modal.msgSuccess('保存成功')
        this.openQuickNav = false
        refreshPortalMenusAfterAdminChange({
          scope: 'sub',
          clientId: this.selectedClient && this.selectedClient.clientId,
          subSystemId: this.selectedClient && this.selectedClient.id
        })
      }).finally(() => {
        this.quickNavSaving = false
      })
    },
    handleCheckedTreeExpand(value, type) {
      if (type === 'menu') {
        const treeList = this.menuOptions
        for (let i = 0; i < treeList.length; i++) {
          this.$refs.menu.store.nodesMap[treeList[i].id].expanded = value
        }
      }
    },
    handleCheckedTreeNodeAll(value, type) {
      if (type === 'menu') {
        this.$refs.menu.setCheckedNodes(value ? this.menuOptions : [])
      }
    },
    submitMenu() {
      if (!this.menuChecksReady) {
        this.$modal.msgWarning('菜单权限还在加载，请稍后再保存')
        return
      }
      const menuTree = this.$refs.menu
      const nodeCount = menuTree && menuTree.store ? Object.keys(menuTree.store.nodesMap || {}).length : 0
      if ((this.menuOptions || []).length > 0 && nodeCount === 0) {
        this.$modal.msgWarning('菜单树还没准备好，请稍后再保存')
        return
      }
      assignSubSystemRoleMenu({
        roleId: this.menuForm.roleId,
        menuIds: [...this.$refs.menu.getCheckedKeys(), ...this.$refs.menu.getHalfCheckedKeys()]
      }).then(() => {
        this.$modal.msgSuccess('分配成功')
        this.openMenu = false
        refreshPortalMenusAfterAdminChange({
          scope: 'sub',
          clientId: this.selectedClient && this.selectedClient.clientId,
          subSystemId: this.selectedClient && this.selectedClient.id
        })
      })
    },
    handleRowCheckboxChange(selection) {
      this.checkedIds = selection.map(item => item.id)
    }
  }
}
</script>

<style lang="scss" scoped>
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

.tree-border {
  margin-top: 5px;
  border: 1px solid #e5e6e7;
  background: #fff none;
  border-radius: 4px;
  width: 100%;
}

::v-deep .bind-external-role-dialog .el-dialog__body {
  overflow: visible;
}
</style>

<style lang="scss">
/* 下拉挂到 body，必须压过对话框，否则选项点不到 */
.external-role-dropdown {
  z-index: 4000 !important;
}
</style>
