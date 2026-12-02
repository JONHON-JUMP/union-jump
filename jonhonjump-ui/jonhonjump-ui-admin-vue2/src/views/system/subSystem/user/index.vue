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
              <el-tag size="mini" type="info">{{ item.userCount || 0 }} 人</el-tag>
            </div>
          </div>
          <el-empty v-if="!clientsLoading && filteredClientList.length === 0" description="暂无业务系统" :image-size="60" />
        </div>
      </el-col>

      <!-- 用户数据（子表 sub_system_users） -->
      <el-col :span="20" :xs="24" v-loading="clientsLoading">
        <el-alert
          v-if="showSubSystemBindHint"
          title="与「人员管理 → 用户详情」同源：可按系统维度在此创建/关联主系统用户，也可在人员详情挂系统；分配角色后门户才有入口"
          type="warning"
          :closable="false"
          show-icon
          class="mb8"
        />
        <el-form :model="queryParams" ref="queryForm" size="small" :inline="true" v-show="showSearch" label-width="68px">
          <el-form-item label="车间" prop="workshopId">
            <el-select
              v-model="queryParams.workshopId"
              placeholder="请选择车间"
              clearable
              filterable
              style="width: 220px"
              @change="handleWorkshopFilterChange"
            >
              <el-option
                v-for="item in workshopFilterOptions"
                :key="item.workshopCode"
                :label="(item.workshopName || '') + ' (' + item.workshopCode + ')'"
                :value="item.workshopCode"
              />
            </el-select>
          </el-form-item>
          <el-form-item label="班组" prop="teamId">
            <el-select
              v-model="queryParams.teamId"
              :placeholder="queryParams.workshopId ? '请选择班组' : '请先选择车间'"
              :disabled="!queryParams.workshopId"
              clearable
              filterable
              style="width: 220px"
              @change="handleQuery"
            >
              <el-option
                v-for="item in queryTeamOptions"
                :key="item.teamCode"
                :label="item.teamName + ' (' + item.teamCode + ')'"
                :value="item.teamCode"
              />
            </el-select>
          </el-form-item>
          <el-form-item label="用户账号" prop="username">
            <el-input v-model="queryParams.username" placeholder="请输入用户账号" clearable style="width: 180px"
                      @keyup.enter.native="handleQuery"/>
          </el-form-item>
          <el-form-item label="用户姓名" prop="nickname">
            <el-input v-model="queryParams.nickname" placeholder="请输入用户姓名" clearable style="width: 180px"
                      @keyup.enter.native="handleQuery"/>
          </el-form-item>
          <el-form-item label="角色" prop="roleId">
            <el-select
              v-model="queryParams.roleId"
              placeholder="请选择角色"
              clearable
              filterable
              style="width: 220px"
              @change="handleQuery"
            >
              <el-option
                v-for="item in roleOptions"
                :key="item.id"
                :label="item.name"
                :value="item.id"
              />
            </el-select>
          </el-form-item>
          <el-form-item>
            <el-button type="primary" icon="el-icon-search" @click="handleQuery">搜索</el-button>
            <el-button icon="el-icon-refresh" @click="resetQuery">重置</el-button>
          </el-form-item>
        </el-form>

        <el-row :gutter="10" class="mb8">
            <el-col :span="1.5">
              <el-button type="primary" plain icon="el-icon-plus" size="mini" @click="handleAdd"
                         v-hasPermi="['sub-system:user:create']">新增</el-button>
            </el-col>
            <el-col :span="1.5">
              <el-button type="info" plain icon="el-icon-upload2" size="mini" @click="handleImport"
                         v-hasPermi="['sub-system:user:create']">导入</el-button>
            </el-col>
            <el-col :span="1.5">
              <el-button type="warning" plain icon="el-icon-download" size="mini" @click="handleExport" :loading="exportLoading"
                         v-hasPermi="['sub-system:user:list']">导出</el-button>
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

          <el-table v-loading="loading" :data="userList" @selection-change="handleRowCheckboxChange">
            <el-table-column v-if="isSuperAdmin" type="selection" width="55" fixed="left" />
            <el-table-column label="用户账号" prop="username" :show-overflow-tooltip="true" width="110" fixed="left" />
            <el-table-column label="用户姓名" prop="nickname" :show-overflow-tooltip="true" width="100" fixed="left" />
            <el-table-column label="车间编号" prop="workshopId" width="120" :show-overflow-tooltip="true">
              <template v-slot="scope">
                {{ scope.row.workshopId || '-' }}
              </template>
            </el-table-column>
            <el-table-column label="刷卡卡号" prop="cardNo" width="120" :show-overflow-tooltip="true" />
            <el-table-column label="ERP号" prop="erpNo" width="120" :show-overflow-tooltip="true" />
            <el-table-column label="班组编码" prop="teamId" width="110" />
            <el-table-column label="班组名称" prop="teamName" width="120" :show-overflow-tooltip="true" />
            <el-table-column label="角色" prop="roleNames" width="120" :show-overflow-tooltip="true" />
            <el-table-column label="JUMP用户" align="center" width="110">
              <template v-slot="scope">
                <el-tag :type="displayStatusType(scope.row)" size="mini">
                  {{ displayStatusLabel(scope.row) }}
                </el-tag>
              </template>
            </el-table-column>
            <el-table-column label="外部关联" align="center" width="110">
              <template v-slot="scope">
                <el-tag :type="scope.row.employeeRegistered === '1' ? 'success' : 'info'" size="mini">
                  {{ scope.row.employeeRegistered === '1' ? '已关联外部' : '未关联' }}
                </el-tag>
              </template>
            </el-table-column>
            <el-table-column label="备注" prop="remark" width="120" :show-overflow-tooltip="true" />
            <el-table-column label="创建时间" align="center" prop="createTime" width="180">
              <template v-slot="scope">
                <span>{{ parseTime(scope.row.createTime) }}</span>
              </template>
            </el-table-column>
            <el-table-column label="操作" align="center" width="300" fixed="right" class-name="small-padding fixed-width">
              <template v-slot="scope">
                <el-button size="mini" type="text" icon="el-icon-connection" @click="handleBind(scope.row)"
                           v-hasPermi="['sub-system:user:update']">关联外部</el-button>
                <el-button size="mini" type="text" icon="el-icon-edit"
                           :loading="openingKey === 'update:' + scope.row.id"
                           @click="handleUpdate(scope.row)"
                           v-hasPermi="['sub-system:user:update']">修改</el-button>
                <el-button size="mini" type="text" icon="el-icon-circle-check"
                           :loading="openingKey === 'role:' + scope.row.id"
                           @click="handleRole(scope.row)"
                           v-hasPermi="['sub-system:user:update']">分配角色</el-button>
                <el-button size="mini" type="text" icon="el-icon-delete" @click="handleDelete(scope.row)"
                           v-hasPermi="['sub-system:user:delete']">删除</el-button>
              </template>
            </el-table-column>
          </el-table>

          <pagination v-show="total>0" :total="total" :page.sync="queryParams.pageNo" :limit.sync="queryParams.pageSize"
                      @pagination="getList"/>
      </el-col>
    </el-row>

    <!-- 新增/修改：关闭销毁表单，避免下次 resetFields 踩到上次残留字段 -->
    <el-dialog :title="title" :visible.sync="open" width="760px" append-to-body destroy-on-close :before-close="handleDialogBeforeClose">
      <el-form ref="form" :model="form" :rules="rules" label-width="110px">
        <el-form-item v-if="!form.id" label="挂接目标" prop="hangLeafKey">
          <el-cascader
            v-model="hangPath"
            :options="hangableCascaderOptions"
            :props="hangCascaderProps"
            filterable
            clearable
            style="width: 100%"
            @change="handleHangLeafChange"
          />
        </el-form-item>
        <el-form-item v-else label="业务系统">
          <el-input :value="editClientLabel" disabled />
        </el-form-item>
        <el-form-item label="用户账号" prop="username">
          <el-input v-model="form.username" placeholder="请输入业务系统真实用户账号" maxlength="64" />
        </el-form-item>
        <el-form-item label="用户姓名" prop="nickname">
          <el-input v-model="form.nickname" placeholder="请输入用户姓名" maxlength="64" />
        </el-form-item>
        <el-divider content-position="left">组织与权限</el-divider>
        <el-form-item label="车间编号" prop="workshopId">
          <el-select
            v-if="formWorkshopOptions.length"
            v-model="form.workshopId"
            placeholder="请选择车间叶子，没有车间维度可留空"
            clearable
            filterable
            style="width: 100%"
            @change="handleWorkshopChange"
          >
            <el-option
              v-for="item in formWorkshopOptions"
              :key="item.workshopCode"
              :label="(item.workshopName || '') + ' (' + item.workshopCode + ')'"
              :value="item.workshopCode"
            />
          </el-select>
          <el-input
            v-else
            v-model="form.workshopId"
            :placeholder="syncWorkshopRequired ? 'Camstar 同步注册请填写车间编号' : '该系统没有车间叶子，可留空'"
            maxlength="50"
            clearable
            @change="handleWorkshopChange"
          />
        </el-form-item>
        <el-divider content-position="left">可同步到业务系统</el-divider>
        <el-form-item v-if="form.id" label="班组" prop="teamId">
          <el-select v-model="form.teamId" placeholder="请选择班组" clearable filterable style="width: 100%">
            <el-option
              v-for="item in teamOptions"
              :key="item.teamCode"
              :label="item.teamName + ' (' + item.teamCode + ')'"
              :value="item.teamCode"
            />
          </el-select>
        </el-form-item>
        <el-form-item label="域账号">
          <el-input :value="form.domainNo || ''" disabled />
        </el-form-item>
        <el-form-item label="刷卡卡号">
          <el-input v-model="form.cardNo" maxlength="64" clearable />
        </el-form-item>
        <el-form-item label="ERP号">
          <el-input v-model="form.erpNo" maxlength="64" clearable />
        </el-form-item>
        <el-form-item v-if="form.id" label="同步业务系统">
          <el-checkbox v-model="form.syncAccount">是否更新数据至业务系统</el-checkbox>
        </el-form-item>
        <el-form-item label="状态" prop="status">
          <el-radio-group v-model="form.status">
            <el-radio label="0">正常</el-radio>
            <el-radio label="1">禁用</el-radio>
          </el-radio-group>
        </el-form-item>
        <template v-if="!form.id">
          <el-form-item label="同步注册">
            <el-checkbox v-model="form.syncToExternal">同步注册到外部系统</el-checkbox>
            <div class="form-tip">勾选后在对方系统新增人员，并把已填写的用户姓名、域账号、刷卡卡号、ERP号一并登记到对方（非空才推）；对方已有该账号时跳过建人，并把这些字段补推过去</div>
          </el-form-item>
        </template>
        <el-form-item v-if="form.id" label="外部关联">
          <el-radio-group v-model="form.employeeRegistered">
            <el-radio label="0">未关联</el-radio>
            <el-radio label="1">已关联外部</el-radio>
          </el-radio-group>
        </el-form-item>
        <el-form-item label="备注" prop="remark">
          <el-input v-model="form.remark" type="textarea" placeholder="请输入备注" />
        </el-form-item>
      </el-form>
      <div slot="footer" class="dialog-footer">
        <el-button type="primary" :loading="submitting" @click="submitForm">确 定</el-button>
        <el-button @click="cancel">取 消</el-button>
      </div>
    </el-dialog>

    <!-- 分配角色：业务系统角色分配的唯一入口 -->
    <el-dialog title="分配角色" :visible.sync="openRole" width="560px" append-to-body>
      <el-form :model="roleForm" label-width="110px">
        <el-form-item label="用户姓名">
          <el-input v-model="roleForm.nickname" disabled />
        </el-form-item>
        <el-form-item label="角色">
          <el-select v-model="roleForm.roleIds" multiple placeholder="请选择角色" style="width: 100%" filterable>
            <el-option
              v-for="item in visibleRoleOptions"
              :key="item.id"
              :label="roleOptionLabel(item)"
              :value="item.id"
              :disabled="roleOptionDisabled(item)"
            />
          </el-select>
          <div v-if="roleForm.workshopId" class="form-tip">
            <template v-if="!roleForm.crossWorkshop">
              当前车间「{{ roleForm.workshopId }}」，默认仅展示该车间与未绑定车间的全局角色（如超管）；要选其它车间的角色，请勾选下方「跨车间选择角色」
            </template>
            <template v-else>
              已开启跨车间选择：可选用该业务系统全部车间的角色（同一套 MES 管多车间时角色可跨车间分配）
            </template>
          </div>
          <el-checkbox v-if="roleForm.workshopId" v-model="roleForm.crossWorkshop" style="margin-top: 4px">
            跨车间选择角色
          </el-checkbox>
        </el-form-item>
        <el-form-item label="同步外部">
          <el-checkbox v-model="roleForm.syncToExternal">同步上挂或解除角色到业务系统</el-checkbox>
          <div class="form-tip">
            勾选的角色必须已在「业务角色管理」中关联外部角色，否则本次同步失败；只增删 JUMP 管辖范围内的角色，对方系统手工挂的角色（含 Login）保持不变
          </div>
        </el-form-item>
      </el-form>
      <div slot="footer" class="dialog-footer">
        <el-button type="primary" :loading="roleSubmitting" @click="submitRole">确 定</el-button>
        <el-button @click="openRole = false">取 消</el-button>
      </div>
    </el-dialog>

    <!-- 业务系统用户导入（须先选择并确认已关联的业务系统） -->
    <el-dialog :title="upload.title" :visible.sync="upload.open" width="460px" append-to-body>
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
            <el-checkbox v-model="upload.updateSupport" /> 是否更新已存在的用户账号数据
          </div>
          <span>仅允许 xls/xlsx。按用户账号写入业务系统花名册，可不关联主系统用户。</span>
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
      title="导出业务用户"
      :loading="exportLoading"
      :preset-sub-system-id="exportPresetSubSystemId"
      :preset-workshop-code="queryParams.workshopId || ''"
      @confirm="submitExport"
    />

    <!-- 关联外部人员：选对方已有人员，或当场调「新增人员」再建 -->
    <el-dialog title="关联外部人员" :visible.sync="bindOpen" width="560px" append-to-body :close-on-click-modal="false">
      <el-form :model="bindForm" label-width="100px">
        <el-form-item label="用户账号">
          <el-input :value="bindForm.username + (bindForm.nickname ? '（' + bindForm.nickname + '）' : '')" disabled />
        </el-form-item>
        <el-form-item label="车间编号" required>
          <el-input
            v-model="bindForm.workshopCode"
            placeholder="请填写车间编号"
            maxlength="50"
            clearable
            :disabled="bindLoading"
            @change="onBindFilterChange"
          />
          <div class="form-tip">优先用业务用户上的车间编号；新增外部人员时必填</div>
        </el-form-item>
        <el-form-item label="外部人员">
          <div style="margin-bottom: 6px">
            <el-button size="mini" type="primary" plain :loading="bindLoading"
                       @click="loadExternalEmployees">查询外部人员</el-button>
            <el-button size="mini" type="primary" plain :loading="bindRegistering"
                       :disabled="!bindForm.workshopCode"
                       @click="pushRegisterFromBind">新增外部人员</el-button>
          </div>
          <el-select
            v-model="bindForm.userCode"
            filterable
            clearable
            :loading="bindLoading"
            :placeholder="bindLoading ? '正在查询外部人员…' : '选择对应的人员（姓名 + 工号）'"
            style="width: 100%"
          >
            <el-option
              v-for="item in externalEmployees"
              :key="item.userCode"
              :label="(item.userName || item.userCode) + '（' + item.userCode + (item.workshopName || item.workshopCode ? '，' + (item.workshopName || item.workshopCode) : '') + '）'"
              :value="item.userCode"
            />
          </el-select>
          <div class="form-tip">{{ externalEmployeeTip }}</div>
        </el-form-item>
      </el-form>
      <div slot="footer" class="dialog-footer">
        <el-button v-if="bindForm.employeeRegistered === '1'" type="text" :loading="bindSaving" @click="clearExternalEmployee">解除关联</el-button>
        <el-button type="primary" :loading="bindSaving" :disabled="!bindForm.userCode" @click="submitBind">保存关联</el-button>
        <el-button @click="bindOpen = false">取 消</el-button>
      </div>
    </el-dialog>
  </div>
</template>

<script>
import {
  assignSubSystemUserRole,
  createSubSystemUser,
  deleteSubSystemUser,
  deleteSubSystemUserList,
  getSubSystemClientSimpleList,
  getSubSystemPostSimpleList,
  getSubSystemRoleSimpleList,
  getSubSystemTeamSimpleList,
  getSubSystemUser,
  getSubSystemUserPage,
  getSubSystemUserRoleIds,
  importSubSystemUserTemplate,
  exportSubSystemUser,
  updateSubSystemUser,
  bindExternalEmployee,
  syncSubSystemUserAccount
} from '@/api/system/subSystemUsers'
import {
  getSubSystemRegisterableApis,
  listExternalEmployees,
  registerSubSystemEmployee
} from '@/api/system/subSystemEmployee'
import { getHangableExternalTree } from '@/api/system/subSystemWorkshop'
import { getLeafApiBindings, bindingLabel } from '@/api/system/subSystemApiBinding'
import { getUser } from '@/api/system/user'
import { getBaseHeader } from '@/utils/request'
import subSystemImportGate from '@/utils/subSystemImportGate'
import { escapeHtml } from '@/utils/escapeHtml'
import { subSystemRoleOptionLabel, isSubSystemRoleOptionDisabled, filterSubSystemRoleOptions, findUnlinkedRoleNames } from '@/utils/subSystemRoleOption'
import dialogDirtyGuard from '@/mixins/dialogDirtyGuard'
import workshopLeftNav from '../mixins/workshopLeftNav'
import LeafExportDialog from '../components/LeafExportDialog.vue'

export default {
  name: 'SubSystemUser',
  mixins: [subSystemImportGate, workshopLeftNav, dialogDirtyGuard],
  components: { LeafExportDialog },
  data() {
    return {
      loading: false,
      exportLoading: false,
      exportOpen: false,
      showSearch: true,
      total: 0,
      userList: [],
      clientList: [],
      clientKeyword: '',
      /** mixin 左侧树叶子计数字段 */
      leftNavCountKey: 'userCount',
      selectedClient: null,
      listSubSystemId: null,
      roleOptions: [],
      postOptions: [],
      teamOptions: [],
      queryTeamList: [],
      hangableTree: [],
      hangPath: [],
      hangCascaderProps: {
        value: 'value',
        label: 'label',
        children: 'children',
        emitPath: true,
        checkStrictly: false
      },
      title: '',
      open: false,
      submitting: false,
      openRole: false,
      roleSubmitting: false,
      form: {},
      roleForm: {},
      mainUserInfo: {},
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
        subSystemId: undefined,
        username: undefined,
        mainUserId: undefined,
        workshopId: undefined,
        nickname: undefined,
        teamId: undefined,
        roleId: undefined
      },
      registerApis: [],
      bindOpen: false,
      bindLoading: false,
      bindSaving: false,
      bindRegistering: false,
      externalEmployees: [],
      externalEmployeeTip: '',
      bindForm: {
        id: undefined,
        username: '',
        nickname: '',
        employeeRegistered: '0',
        apiSubSystemId: undefined,
        apiLabel: '',
        workshopCode: undefined,
        userCode: undefined,
        usernameWithWorkshop: false
      },
      // 按行锁定打开中状态；勿用全局 boolean，否则一挂全表「修改」点不动，关页重进才恢复
      openingKey: '',
      rules: {
        hangLeafKey: [{
          validator: (rule, value, callback) => {
            if (this.form.id) {
              callback()
              return
            }
            if (!value && !this.form.subSystemId) {
              callback(new Error('请选择挂接的业务系统/车间'))
              return
            }
            callback()
          },
          trigger: 'change'
        }],
        username: [{ required: true, message: '用户账号不能为空', trigger: 'blur' }],
        workshopId: [{
          validator: (rule, value, callback) => {
            if (!this.syncWorkshopRequired) {
              callback()
              return
            }
            if (!value) {
              callback(new Error('请选择车间'))
              return
            }
            callback()
          },
          trigger: 'change'
        }]
      }
    }
  },
  computed: {
    isSuperAdmin() {
      const roles = (this.$store.getters && this.$store.getters.roles) || []
      return roles.includes('super_admin')
    },
    exportPresetSubSystemId() {
      if (this.listSubSystemId != null) {
        return this.listSubSystemId
      }
      if (this.queryParams && this.queryParams.subSystemId != null && this.queryParams.subSystemId !== '') {
        return this.queryParams.subSystemId
      }
      return this.selectedClient && this.selectedClient.id
    },
    /** 角色下拉只展示当前车间可选的角色（其它车间未选中的隐藏，已选中的保留回显）；勾选跨车间后展示全部 */
    visibleRoleOptions() {
      return filterSubSystemRoleOptions(this.roleOptions, this.roleForm.workshopId, this.roleForm.roleIds,
        !!this.roleForm.crossWorkshop)
    },
    queryTeamOptions() {
      const code = this.queryParams && this.queryParams.workshopId
      if (!code) {
        return []
      }
      return (this.queryTeamList || []).filter(item => item.workshopCode === code)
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
    formTargetSystem() {
      const id = this.form && this.form.subSystemId
      if (id != null) {
        const hit = (this.clientList || []).find(item => item.id === id)
        if (hit) {
          return hit
        }
      }
      return this.selectedClient || null
    },
    formWorkshopOptions() {
      const system = this.formTargetSystem
      const id = system && system.id
      if (!id) {
        return []
      }
      return (this.workshopList || []).filter(item => item.subSystemId === id)
    },
    syncWorkshopRequired() {
      if (!this.form || this.form.id || !this.form.syncToExternal) {
        return false
      }
      const api = (this.registerApis || []).find(item => item.subSystemId === this.form.apiSubSystemId)
      const camstar = !!(api && api.apiType && String(api.apiType).toLowerCase().indexOf('camstar') >= 0)
      const system = this.formTargetSystem
      const multi = !!(system && system.workshopScopeEnabled) && this.formWorkshopOptions.length > 1
      return camstar || multi
    },
    hangableCascaderOptions() {
      return (this.hangableTree || []).map(node => {
        if (node.nodeType === 'group') {
          const children = (node.children || []).map(c => ({
            value: this.leafKey(c.subSystemId, c.workshopCode),
            label: c.label,
            leafMeta: c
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
          value: this.leafKey(node.subSystemId, node.workshopCode),
          label: node.label,
          leafMeta: node
        }
      }).filter(Boolean)
    },
    editClientLabel() {
      const hit = (this.clientList || []).find(c => c.id === this.form.subSystemId)
      if (hit) {
        return (hit.name || '') + ' (' + (hit.clientId || '') + ')'
      }
      return this.selectedClient
        ? (this.selectedClient.name + ' (' + this.selectedClient.clientId + ')')
        : ''
    },
    uploadAction() {
      const id = this.selectedClient && this.selectedClient.id
      const update = this.upload.updateSupport ? 'true' : 'false'
      return process.env.VUE_APP_BASE_API + '/admin-api/system/sub-system-users/import'
        + '?subSystemId=' + (id || '')
        + '&updateSupport=' + update
    },
  },
  created() {
    this.loadClientList()
    this.loadRegisterableApis()
  },
  activated() {
    this.openingKey = ''
  },
  deactivated() {
    this.openingKey = ''
  },
  methods: {
    formatErpNos(erpNos) {
      if (!erpNos) {
        return ''
      }
      if (Array.isArray(erpNos)) {
        return erpNos.join('、')
      }
      return String(erpNos)
    },
    resetMainUserInfo() {
      this.mainUserInfo = {
        nickname: undefined,
        employeeNo: undefined,
        cardNo: undefined,
        erpNos: undefined,
        domainNo: undefined
      }
    },
    fillMainUserInfo(data) {
      this.mainUserInfo = {
        nickname: data.nickname,
        employeeNo: data.employeeNo,
        cardNo: data.cardNo,
        erpNos: data.erpNos,
        domainNo: data.domainNo
      }
    },
    handleMainUserIdChange(mainUserId) {
      if (!mainUserId) {
        this.resetMainUserInfo()
        return
      }
      getUser(mainUserId).then(res => {
        this.fillMainUserInfo(res.data || {})
      }).catch(() => {
        this.resetMainUserInfo()
      })
    },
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
      this.queryParams.subSystemId = item.subSystemId
      this.queryParams.workshopId = item.workshopCode
      this.queryParams.username = undefined
      this.queryParams.nickname = undefined
      this.queryParams.teamId = undefined
      this.queryParams.roleId = undefined
      this.queryParams.pageNo = 1
      this.listSubSystemId = item.subSystemId
      this.getList()
    },
    onSystemNavSelected(item) {
      this.handleClientClick(item)
    },
    loadSubOptions(subSystemId) {
      const id = subSystemId || (this.selectedClient ? this.selectedClient.id : null)
      if (!id) {
        this.roleOptions = []
        this.postOptions = []
        this.teamOptions = []
        return Promise.resolve()
      }
      // 单项失败不影响其它下拉；对齐主系统用户管理：选项后台加载，不堵弹窗
      return Promise.all([
        getSubSystemRoleSimpleList(id).then(res => { this.roleOptions = res.data || [] }).catch(() => { this.roleOptions = [] }),
        getSubSystemPostSimpleList(id).then(res => { this.postOptions = res.data || [] }).catch(() => { this.postOptions = [] })
      ]).then(() => this.reloadTeams(id).catch(() => { this.teamOptions = [] }))
    },
    leafKey(subSystemId, workshopId) {
      const w = workshopId == null || workshopId === '' ? '' : String(workshopId)
      return subSystemId + '|' + w
    },
    findHangLeafMeta(key) {
      for (const node of this.hangableTree || []) {
        if (node.nodeType === 'group') {
          const hit = (node.children || []).find(c => this.leafKey(c.subSystemId, c.workshopCode) === key)
          if (hit) {
            return hit
          }
        } else if (this.leafKey(node.subSystemId, node.workshopCode) === key) {
          return node
        }
      }
      return null
    },
    loadHangableTree() {
      return getHangableExternalTree().then(res => {
        this.hangableTree = res.data || []
      }).catch(() => {
        this.hangableTree = []
      })
    },
    /** 左侧已选系统时，新增默认挂到该系统下的叶子（一对一直接选中） */
    preselectHangFromLeftNav() {
      const ssId = this.selectedClient && this.selectedClient.id
      if (!ssId || !(this.hangableTree || []).length) {
        return
      }
      const matches = []
      for (const node of this.hangableTree) {
        if (node.nodeType === 'group' && node.subSystemId === ssId) {
          (node.children || []).forEach(c => matches.push(c))
        } else if (node.subSystemId === ssId) {
          matches.push(node)
        }
      }
      if (!matches.length) {
        return
      }
      const prefer = this.selectedWorkshop
        ? matches.find(m => m.workshopCode === this.selectedWorkshop.workshopCode)
        : null
      const leaf = prefer || (matches.length === 1 ? matches[0] : null)
      if (!leaf) {
        return
      }
      const key = this.leafKey(leaf.subSystemId, leaf.workshopCode)
      if (prefer || matches.length === 1) {
        // 组下叶子：cascader path = [group, leaf]
        const group = (this.hangableTree || []).find(n =>
          n.nodeType === 'group' && n.subSystemId === ssId
        )
        this.hangPath = group ? ['g-' + ssId, key] : [key]
        this.handleHangLeafChange(this.hangPath)
      }
    },
    handleHangLeafChange(path) {
      const key = path && path.length ? path[path.length - 1] : null
      this.form.hangLeafKey = key
      const meta = key ? this.findHangLeafMeta(key) : null
      this.form.subSystemId = meta ? meta.subSystemId : undefined
      this.form.workshopId = meta && meta.workshopCode ? meta.workshopCode : undefined
      this.form.teamId = undefined
      this.form.postIds = []
      if (this.form.subSystemId) {
        this.loadSubOptions(this.form.subSystemId)
        this.applyLeafBinding(this.form, this.form.subSystemId, this.form.workshopId, 'user_register')
      }
    },
    handleWorkshopChange() {
      this.form.teamId = undefined
      const id = this.form.subSystemId || (this.selectedClient && this.selectedClient.id)
      this.reloadTeams(id)
      if (!this.form.id) {
        this.applyLeafBinding(this.form, this.form.subSystemId, this.form.workshopId, 'user_register')
      }
    },
    reloadTeams(subSystemId) {
      if (!subSystemId) {
        this.teamOptions = []
        return Promise.resolve()
      }
      return getSubSystemTeamSimpleList(subSystemId).then(res => {
        this.teamOptions = res.data || []
      }).catch(() => {
        this.teamOptions = []
      })
    },
    handleClientClick(item, options = {}) {
      this.leftNavMode = 'system'
      this.selectedWorkshop = null
      this.selectedClient = item
      this.queryParams.subSystemId = item.id
      this.queryParams.workshopId = options.workshopId || undefined
      this.queryParams.username = undefined
      this.queryParams.nickname = undefined
      this.queryParams.teamId = undefined
      this.queryParams.roleId = undefined
      this.queryParams.pageNo = 1
      this.listSubSystemId = item.id
      this.loadQueryTeams(item.id)
      this.loadSubOptions(item.id)
      if (options.skipGetList !== true) {
        this.getList()
      }
    },
    loadQueryTeams(subSystemId) {
      if (!subSystemId) {
        this.queryTeamList = []
        return
      }
      getSubSystemTeamSimpleList(subSystemId).then(res => {
        if (!this.selectedClient || this.selectedClient.id !== subSystemId) {
          return
        }
        this.queryTeamList = res.data || []
      }).catch(() => {
        this.queryTeamList = []
      })
    },
    handleWorkshopFilterChange() {
      this.queryParams.teamId = undefined
      this.handleQuery()
    },
    getList() {
      const seq = (this._listSeq = (this._listSeq || 0) + 1)
      const params = { ...this.queryParams }
      if (this.listSubSystemId != null) {
        params.subSystemId = this.listSubSystemId
      } else if (params.subSystemId == null || params.subSystemId === '') {
        delete params.subSystemId
      }
      this.loading = true
      getSubSystemUserPage(params).then(res => {
        // 快速切系统/筛选：只认最后一次请求
        if (seq !== this._listSeq) {
          return
        }
        this.userList = res.data.list || []
        this.total = res.data.total || 0
      }).catch(() => {
        if (seq === this._listSeq) {
          this.userList = []
          this.total = 0
        }
      }).finally(() => {
        if (seq === this._listSeq) {
          this.loading = false
        }
      })
    },
    handleQuery() {
      if (this.selectedClient) {
        this.queryParams.subSystemId = this.selectedClient.id
        this.listSubSystemId = this.selectedClient.id
      } else if (this.queryParams.subSystemId == null || this.queryParams.subSystemId === '') {
        this.queryParams.subSystemId = undefined
        this.listSubSystemId = null
      }
      this.queryParams.pageNo = 1
      this.getList()
    },
    resetQuery() {
      this.resetForm('queryForm')
      this.queryParams.subSystemId = this.selectedClient ? this.selectedClient.id : undefined
      this.queryParams.workshopId = this.selectedWorkshop ? this.selectedWorkshop.workshopCode : undefined
      this.listSubSystemId = this.selectedClient ? this.selectedClient.id : null
      this.queryParams.pageNo = 1
      this.getList()
    },
    resetFormData() {
      this.form = {
        id: undefined,
        hangLeafKey: undefined,
        subSystemId: undefined,
        mainUserId: undefined,
        username: undefined,
        nickname: undefined,
        workshopId: undefined,
        teamId: undefined,
        status: '0',
        employeeRegistered: '0',
        syncToExternal: false,
        apiSubSystemId: undefined,
        apiLabel: '',
        usernameWithWorkshop: '0',
        cardNo: undefined,
        erpNo: undefined,
        domainNo: undefined,
        syncAccount: false,
        remark: undefined
      }
      this.editOrigin = null
      this.hangPath = []
      // 弹窗未打开时不要 resetFields：ElementUI 会对 undefined 调 indexOf 直接炸
      // 整表单已赋默认值，只需清校验；打开后再 nextTick 清一次更稳
      this.$nextTick(() => {
        if (this.$refs.form && typeof this.$refs.form.clearValidate === 'function') {
          this.$refs.form.clearValidate()
        }
      })
    },
    cancel() {
      this.confirmCloseDialog(this.dialogFormValue(), () => {
        this.open = false
        this.resetFormData()
      })
    },
    /** 关闭弹窗（右上角/遮罩/ESC）前做一次脏检查 */
    handleDialogBeforeClose(done) {
      this.confirmCloseDialog(this.dialogFormValue(), () => {
        this.open = false
        this.resetFormData()
        done()
      })
    },
    dialogFormValue() {
      return { ...this.form }
    },
    snapshotEditFields(form) {
      const text = value => value == null ? '' : String(value).trim()
      return {
        username: text(form.username),
        nickname: text(form.nickname),
        workshopId: text(form.workshopId),
        teamId: text(form.teamId),
        status: text(form.status),
        employeeRegistered: text(form.employeeRegistered),
        cardNo: text(form.cardNo),
        erpNo: text(form.erpNo),
        remark: text(form.remark)
      }
    },
    syncFieldsChanged() {
      const origin = this.editOrigin
      if (!origin) {
        return true
      }
      const now = this.snapshotEditFields(this.form)
      return ['nickname', 'cardNo', 'erpNo', 'teamId'].some(key => now[key] !== origin[key])
    },
    shouldClearExternalTeam() {
      const origin = this.editOrigin
      if (!origin) {
        return false
      }
      const now = this.snapshotEditFields(this.form)
      return origin.teamId !== '' && now.teamId === ''
    },
    editFormChanged() {
      const origin = this.editOrigin
      if (!origin) {
        return true
      }
      const now = this.snapshotEditFields(this.form)
      return Object.keys(origin).some(key => now[key] !== origin[key])
    },
    handleAdd() {
      // 与人员管理一致：挂接树选系统，不强制锁死左侧当前系统
      this.resetFormData()
      this.open = true
      this.title = '添加业务系统用户'
      this.loadHangableTree().then(() => {
        this.preselectHangFromLeftNav()
        this.$nextTick(() => {
          if (this.$refs.form && typeof this.$refs.form.clearValidate === 'function') {
            this.$refs.form.clearValidate()
          }
          // 预选完成后再记快照，避免一打开就显示"有未保存修改"
          this.markDialogPristine(this.dialogFormValue())
        })
      })
    },
    handleExport() {
      this.exportOpen = true
    },
    submitExport(leaf) {
      const name = (leaf.label || '业务用户').replace(/[\\/:*?"<>|]/g, '_')
      this.exportLoading = true
      exportSubSystemUser({
        subSystemId: leaf.subSystemId,
        workshopCode: leaf.workshopCode || ''
      }).then(response => {
        this.$download.excel(response, '业务用户-' + name + '.xls')
        this.exportOpen = false
      }).catch(() => {
        // 越权/接口失败由拦截器统一提示；弹窗保留，换叶子或稍后重试
      }).finally(() => {
        this.exportLoading = false
      })
    },
    handleImport() {
      this.ensureSubSystemBoundBeforeAction('导入').then(() => {
        this.upload.title = '导入业务系统用户 — ' + (this.selectedClient.name || '')
        this.upload.open = true
        this.upload.headers = getBaseHeader()
      }).catch(() => {})
    },
    importTemplate() {
      importSubSystemUserTemplate().then(response => {
        this.$download.excel(response, '业务系统用户导入模板.xls')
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
      let text = '新建绑定：' + ((data.createKeys && data.createKeys.length) || 0)
      ;(data.createKeys || []).forEach(k => { text += '<br />&nbsp;&nbsp;' + escapeHtml(k) })
      text += '<br />更新绑定：' + ((data.updateKeys && data.updateKeys.length) || 0)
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
      const openKey = 'update:' + row.id
      this.openingKey = openKey
      // 只等详情 → 立刻开弹窗；下拉后台补。禁止在未打开时 resetFields（会 indexOf undefined）
      getSubSystemUser(row.id).then(res => {
        // 连点两行时丢弃先到但已过期的响应，避免 A 的详情盖掉 B
        if (this.openingKey !== openKey) {
          return
        }
        this.form = {
          id: res.data.id,
          subSystemId: res.data.subSystemId,
          mainUserId: res.data.mainUserId,
          username: (res.data.usernameWithWorkshop === '1' && res.data.workshopId
            && res.data.username && String(res.data.username).indexOf(String(res.data.workshopId) + '_') !== 0)
            ? (String(res.data.workshopId).trim() + '_' + String(res.data.username).trim())
            : res.data.username,
          nickname: res.data.nickname,
          workshopId: res.data.workshopId,
          teamId: res.data.teamId,
          status: res.data.status || '0',
          employeeRegistered: res.data.employeeRegistered || '0',
          usernameWithWorkshop: '0',
          cardNo: res.data.cardNo,
          erpNo: res.data.erpNo,
          domainNo: res.data.domainNo,
          // 已关联外部的人推送才有意义；未关联默认不勾，避免未配置接口的系统每次保存都弹同步失败
          syncAccount: res.data.employeeRegistered === '1',
          registeredApiType: res.data.registeredApiType,
          remark: res.data.remark,
          apiSubSystemId: undefined
        }
        this.editOrigin = this.snapshotEditFields(this.form)
        this.open = true
        this.title = '修改业务系统用户'
        this.markDialogPristine(this.dialogFormValue())
        this.openingKey = ''
        this.$nextTick(() => {
          if (this.$refs.form && typeof this.$refs.form.clearValidate === 'function') {
            this.$refs.form.clearValidate()
          }
        })
        return this.loadSubOptions(row.subSystemId || res.data.subSystemId).then(() => {
          return this.reloadTeams(this.form.subSystemId)
        })
      }).catch(() => {
        if (this.openingKey === openKey) {
          this.$modal.msgError('加载用户信息失败，请重试')
          this.openingKey = ''
        }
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
        const isAdd = !this.form.id
        if (isAdd && !this.form.subSystemId) {
          this.$modal.msgWarning('请选择挂接的业务系统/车间')
          return
        }
        const payload = Object.assign({}, this.form)
        delete payload.hangLeafKey
        const syncToExternal = !!payload.syncToExternal
        // 「同步业务系统」只在修改弹窗出现；新增统一走「同步注册」，注册后按非空字段补推
        const syncAccount = !isAdd && !!payload.syncAccount
        // 补推判定用表单值（domainNo 是展示字段，不进 payload；新增表单没有班组）
        const hasSyncAccount = [this.form.nickname, this.form.domainNo, this.form.cardNo, this.form.erpNo]
          .some(value => value != null && String(value).trim() !== '')
        delete payload.apiSubSystemId
        delete payload.syncToExternal
        delete payload.syncAccount
        delete payload.domainNo
        delete payload.postIds
        // 角色入库唯一入口是「分配角色」，本表单不携带任何角色数据
        delete payload.roleIds
        // 新增不再写班组/岗位，这些只在修改弹窗里维护
        if (isAdd) {
          delete payload.teamId
          delete payload.postIds
        }
        // 用户名即业务系统真实账号，不再按车间编号拼接
        payload.usernameWithWorkshop = '0'
        if (isAdd) {
          // 新增时外部关联状态由注册结果回写，不随表单提交
          delete payload.employeeRegistered
        }
        delete payload.registeredApiType
        const shouldRegister = isAdd && syncToExternal
        this.submitting = true
        const request = isAdd ? createSubSystemUser : updateSubSystemUser
        const afterSaved = (msg) => {
          this.$modal.msgSuccess(msg)
          this.open = false
          const sid = payload.subSystemId
          const client = (this.clientList || []).find(c => c.id === sid)
          if (isAdd) {
            // 新增后按保存的车间定位列表，避免仍停在别的车间筛选里看不见新人
            if (client && (!this.selectedClient || this.selectedClient.id !== sid)) {
              // handleClientClick 内部已按「新系统 + 车间」刷新一次；不要再补一次 getList，
              // 否则两个请求并发返回，先到的旧筛选结果可能覆盖后到的新结果
              this.handleClientClick(client, { workshopId: payload.workshopId })
            } else {
              this.queryParams.workshopId = payload.workshopId || undefined
              this.selectedWorkshop = null
              this.getList()
              this.loadClientList()
            }
          } else if (client && (!this.selectedClient || this.selectedClient.id !== sid)) {
            this.handleClientClick(client)
          } else {
            this.getList()
            this.loadClientList()
          }
        }
        request(payload).then(res => {
          const savedId = this.form.id || res.data
          const pushAccount = () => {
            if (!syncAccount) {
              return Promise.resolve(null)
            }
            return syncSubSystemUserAccount({ id: savedId, clearTeam: this.shouldClearExternalTeam() })
          }
          if (!shouldRegister) {
            if (syncAccount && !this.syncFieldsChanged()) {
              afterSaved(this.editFormChanged() ? '修改成功，业务系统无修改项' : '保存成功，无修改项')
              return
            }
            return pushAccount().then(syncRes => {
              const synced = syncRes && syncRes.data && syncRes.data.message
              afterSaved(synced || (isAdd ? '新增成功' : '修改成功'))
            }).catch(() => {
              this.$modal.msgError('已保存在 JUMP。用户姓名、域账号、刷卡卡号、ERP号、班组同步到业务系统失败')
              this.open = false
              this.getList()
            })
          }
          return registerSubSystemEmployee({
            workshopCode: payload.workshopId,
            ids: [savedId]
          }).then(regRes => {
            const results = regRes.data || []
            const fail = results.filter(r => !r.success)
            if (fail.length) {
              this.$modal.msgError('用户已保存，但同步到业务系统失败：' + (fail[0].message || '未知错误'))
              this.open = false
              this.getList()
              this.loadClientList()
              return
            }
            // 没填任何可同步字段时建人即完成（建人接口本就携带非空字段）
            if (!hasSyncAccount) {
              afterSaved('新增成功，已同步注册并关联外部人员')
              return
            }
            // 对方已有账号被跳过建人时，把非空字段补推一次（改人接口）
            return syncSubSystemUserAccount({ id: savedId }).then(syncRes => {
              const synced = syncRes && syncRes.data && syncRes.data.message
              afterSaved(synced || '新增成功，已同步注册并关联外部人员')
            }).catch(() => {
              this.$modal.msgError('人员已注册。用户姓名、域账号、刷卡卡号、ERP号、班组同步失败')
              this.open = false
              this.getList()
              this.loadClientList()
            })
          })
        }).catch(() => {
          // 具体原因由请求拦截器提示（如「用户名已存在」「角色车间不一致」），不再叠加通用提示
        }).finally(() => {
          this.submitting = false
        })
      })
    },
    handleDelete(row) {
      this.$modal.confirm('是否确认删除该业务系统用户？').then(() => {
        return deleteSubSystemUser(row.id)
      }).then(() => {
        if (this.userList && this.userList.length === 1 && this.queryParams.pageNo > 1) {
          this.queryParams.pageNo -= 1
        }
        this.$modal.msgSuccess('删除成功')
        this.getList()
        this.loadClientList()
      }).catch(() => {})
    },
    handleDeleteBatch() {
      this.$modal.confirm('是否确认批量删除选中的业务系统用户？').then(() => {
        return deleteSubSystemUserList(this.checkedIds)
      }).then(() => {
        const removing = (this.checkedIds || []).length
        if (this.userList && this.userList.length <= removing && this.queryParams.pageNo > 1) {
          this.queryParams.pageNo -= 1
        }
        this.$modal.msgSuccess('删除成功')
        this.getList()
        this.loadClientList()
      }).catch(() => {})
    },
    /** 有没有挂上仍存在的 JUMP 用户。0 和空都是无。有且本行被禁用时标出来 */
    hasJumpUser(row) {
      const id = row && row.mainUserId
      return id != null && id !== '' && Number(id) > 0
    },
    displayStatusLabel(row) {
      if (!this.hasJumpUser(row)) {
        return '无'
      }
      return row.status === '1' ? '有（禁用）' : '有'
    },
    displayStatusType(row) {
      if (!this.hasJumpUser(row)) {
        return 'info'
      }
      return row.status === '1' ? 'danger' : 'success'
    },
    handleRole(row) {
      // 对齐主系统：先开弹窗再拉角色，不堵在 loadSubOptions 上
      this.roleForm = {
        id: row.id,
        nickname: row.nickname,
        workshopId: row.workshopId || '',
        roleIds: [],
        // 跨车间选择：默认关闭，仅展示当前车间角色；开启后可选该业务系统全部车间角色
        crossWorkshop: false,
        // 默认不同步外部：多数角色未关联外部角色，默认勾选会让“分配成功”看起来像失败
        syncToExternal: false,
        apiSubSystemId: undefined,
        apiLabel: '',
        rosterSubSystemId: row.subSystemId
      }
      this.openRole = true
      this.applyLeafBinding(this.roleForm, row.subSystemId, row.workshopId, 'role_assign')
      const openKey = 'role:' + row.id
      this.openingKey = openKey
      const sid = row.subSystemId
      Promise.all([
        getSubSystemRoleSimpleList(sid).then(res => {
          if (this.openingKey === openKey) {
            this.roleOptions = res.data || []
          }
        }).catch(() => {
          if (this.openingKey === openKey) {
            this.roleOptions = []
          }
        }),
        getSubSystemUserRoleIds(row.id).then(res => {
          if (this.openingKey === openKey) {
            this.roleForm.roleIds = res.data || []
          }
        }).catch(() => {
          if (this.openingKey === openKey) {
            this.$modal.msgError('加载已分配角色失败，请重试')
          }
        })
      ]).finally(() => {
        if (this.openingKey === openKey) {
          this.openingKey = ''
        }
      })
    },
    roleOptionLabel(item) {
      return subSystemRoleOptionLabel(item, { syncToExternal: this.roleForm.syncToExternal })
    },
    /** 车间叶子下：禁选其它车间编号的角色（未打车间的角色如超管可选）；停用角色也不可选；跨车间模式下不限车间 */
    roleOptionDisabled(item) {
      return isSubSystemRoleOptionDisabled(item, this.roleForm.workshopId, !!this.roleForm.crossWorkshop)
    },
    submitRole() {
      // 车间叶子下：已选角色不能是其它车间的（历史勾选也拦一道，与后端校验一致）；跨车间模式下放行
      if (this.roleForm.workshopId && !this.roleForm.crossWorkshop) {
        const bad = (this.roleForm.roleIds || []).some(id => {
          const role = this.roleOptions.find(r => r.id === id)
          return role && role.workshopCode && String(role.workshopCode) !== String(this.roleForm.workshopId)
        })
        if (bad) {
          this.$modal.msgError('请只选择当前车间「' + this.roleForm.workshopId + '」下的角色')
          return
        }
      }
      // 所选角色未关联外部时推送必失败：自动放弃「同步外部」只保存 JUMP 分配，
      // 不让勾选的同步直接撞一次外部报错
      let syncToExternal = !!this.roleForm.syncToExternal
      if (syncToExternal) {
        const unlinked = findUnlinkedRoleNames(this.roleOptions, this.roleForm.roleIds)
        if (unlinked.length) {
          syncToExternal = false
          this.$modal.msgWarning('所选角色中「' + unlinked.join('、') + '」未关联外部，本次不同步外部，仅保存 JUMP 分配')
        }
      }
      this.roleSubmitting = true
      assignSubSystemUserRole({
        id: this.roleForm.id,
        roleIds: this.roleForm.roleIds || [],
        syncToExternal: syncToExternal
      }).then(res => {
        const data = res.data || {}
        if (data.externalSynced && data.externalSuccess === false) {
          // 本地分配已生效不回滚；明示外部失败原因，重新分配一次即重试
          this.$modal.msgError('JUMP 分配成功；外部系统同步失败：' + (data.externalMessage || '未知错误'))
        } else if (data.externalSynced) {
          this.$modal.msgSuccess('分配成功，已同步外部系统')
        } else {
          this.$modal.msgSuccess('分配成功')
        }
        this.openRole = false
        this.getList()
      }).catch(err => {
        const detail = err && err.message && err.message !== 'error' ? ('：' + err.message) : ''
        this.$modal.msgError('分配失败' + detail)
      }).finally(() => {
        this.roleSubmitting = false
      })
    },
    handleRowCheckboxChange(selection) {
      this.checkedIds = selection.map(item => item.id)
    },
    /** 可选「新增人员」接口目标（接口管理中 create 已启用；与花名册系统解耦） */
    loadRegisterableApis() {
      return getSubSystemRegisterableApis().then(res => {
        this.registerApis = res.data || []
      }).catch(() => {
        this.registerApis = []
      })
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
    handleBind(row) {
      this.externalEmployees = []
      this.externalEmployeeTip = ''
      this.bindForm = {
        id: row.id,
        username: row.username,
        nickname: row.nickname,
        employeeRegistered: row.employeeRegistered || '0',
        apiSubSystemId: undefined,
        apiLabel: '',
        workshopCode: row.workshopId || undefined,
        userCode: undefined,
        usernameWithWorkshop: row.usernameWithWorkshop === '1',
        rosterSubSystemId: row.subSystemId || (this.selectedClient && this.selectedClient.id)
      }
      this.bindOpen = true
      const sid = row.subSystemId || (this.selectedClient && this.selectedClient.id)
      this.applyLeafBinding(this.bindForm, sid, row.workshopId, 'employee_query')
      this.loadSubOptions(sid).then(() => {
        if (!this.bindForm.workshopCode) {
          this.bindForm.workshopCode = row.workshopId || undefined
        }
      })
    },
    onBindFilterChange() {
      this.bindForm.userCode = undefined
      this.externalEmployees = []
      this.externalEmployeeTip = ''
      const sid = this.bindForm.rosterSubSystemId || (this.selectedClient && this.selectedClient.id)
      this.applyLeafBinding(this.bindForm, sid, this.bindForm.workshopCode, 'employee_query')
    },
    loadExternalEmployees(silent) {
      if (!this.bindForm.apiSubSystemId) {
        const sid = this.bindForm.rosterSubSystemId || (this.selectedClient && this.selectedClient.id)
        this.applyLeafBinding(this.bindForm, sid, this.bindForm.workshopCode, 'employee_query').then(() => {
          if (!this.bindForm.apiSubSystemId) {
            if (!silent) {
              this.$modal.msgWarning('暂时无法查询外部人员')
            }
            return
          }
          this.loadExternalEmployees(silent)
        })
        return
      }
      if (!this.bindForm.username) {
        if (!silent) {
          this.$modal.msgWarning('当前记录没有工号，无法查询外部人员')
        }
        return
      }
      this.bindLoading = true
      // 默认全系统按工号查（与接口管理「查询人员」相同），不按车间拉固定条数。
      // 车间仍传给后端，仅用于再查一次「车间编号_工号」
      listExternalEmployees(this.bindForm.apiSubSystemId,
        this.bindForm.workshopCode,
        this.bindForm.username).then(res => {
        const list = res.data || []
        this.externalEmployees = list
        this.externalEmployeeTip = list.length
          ? ('共 ' + list.length + ' 人（按工号全系统查询）。请选择与本地用户账号相同，或 车间编号_用户账号 的人员')
          : '没有查到该工号的外部人员'
        const bare = (this.bindForm.username || '').trim()
        const workshop = (this.bindForm.workshopCode || '').trim()
        const prefixed = workshop ? (workshop + '_' + bare) : ''
        const sameCode = (a, b) => a && b && String(a).trim().toLowerCase() === String(b).trim().toLowerCase()
        const hit = (prefixed && list.find(item => sameCode(item.userCode, prefixed)))
          || list.find(item => sameCode(item.userCode, bare))
        if (hit) {
          this.bindForm.userCode = hit.userCode
          this.bindForm.usernameWithWorkshop = hit.userCode === prefixed
        }
      }).catch(() => {
        this.externalEmployees = []
        this.externalEmployeeTip = '查询外部人员失败'
      }).finally(() => {
        this.bindLoading = false
      })
    },
    submitBind() {
      if (!this.bindForm.userCode) {
        this.$modal.msgWarning('请选择外部人员')
        return
      }
      this.bindSaving = true
      bindExternalEmployee(this.bindForm.id, this.bindForm.userCode, this.bindForm.workshopCode, this.bindForm.apiSubSystemId)
        .then(() => {
          this.$modal.msgSuccess('已关联外部人员')
          this.bindOpen = false
          this.getList()
        }).finally(() => {
          this.bindSaving = false
        })
    },
    clearExternalEmployee() {
      this.bindSaving = true
      bindExternalEmployee(this.bindForm.id, '', this.bindForm.workshopCode, this.bindForm.apiSubSystemId)
        .then(() => {
          this.$modal.msgSuccess('已解除关联')
          this.bindOpen = false
          this.getList()
        }).finally(() => {
          this.bindSaving = false
        })
    },
    pushRegisterFromBind() {
      this.bindRegistering = true
      registerSubSystemEmployee({
        workshopCode: this.bindForm.workshopCode,
        ids: [this.bindForm.id]
      }).then(res => {
        const results = res.data || []
        // 接口没返回任何结果时不能当成注册成功
        if (!results.length) {
          this.$modal.msgError('外部系统未返回注册结果，请刷新后重试')
          return
        }
        const fail = results.filter(r => !r.success)
        if (fail.length) {
          this.$modal.msgError(fail[0].message || '注册失败')
          return
        }
        // 展示后端真实结果（如"已注册，跳过推送"），避免把跳过推送误当成真的调了接口
        this.$modal.msgSuccess(results[0].message || '已在外部系统建人并关联')
        this.bindForm.employeeRegistered = '1'
        this.getList()
        this.loadExternalEmployees(true)
      }).catch(() => {
        // 失败原因（后端连接异常/业务错误）由全局拦截器统一提示，这里保证不再误报成功
      }).finally(() => {
        this.bindRegistering = false
      })
    },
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

.form-tip {
  color: #909399;
  font-size: 12px;
  line-height: 1.4;
  margin-top: 4px;
}

.register-users {
  width: 100%;
  max-height: 220px;
  overflow-y: auto;
  border: 1px solid #ebeef5;
  border-radius: 4px;
  padding: 6px 12px;
}

.register-user-row {
  display: flex;
  align-items: center;
  /* Chrome 82 不支持 flex gap，用 margin 实现等价间距 */
  > :not(:last-child) { margin-right: 8px; }
  min-height: 28px;
  font-size: 13px;
  color: #303133;
}

.register-result-msg {
  color: #909399;
  font-size: 12px;
  word-break: break-all;
}
</style>
