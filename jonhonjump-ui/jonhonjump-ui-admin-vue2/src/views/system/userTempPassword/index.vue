<template>
  <div class="app-container">
    <el-card shadow="never" class="mb8">
      <div slot="header">
        <span>申请临时登录密码</span>
      </div>
      <el-form ref="applyForm" :model="applyForm" :rules="applyRules" label-width="120px" size="small">
        <el-row :gutter="16">
          <el-col :span="8">
            <el-form-item :label="'人员(' + userTotal + ')'" prop="userId">
              <el-select v-model="applyForm.userId" filterable remote reserve-keyword clearable
                         placeholder="输入用户名 / 姓名 / 工号搜索"
                         :remote-method="searchUsers" :loading="userLoading"
                         style="width: 100%">
                <el-option v-for="item in userOptions" :key="item.userId"
                           :label="item.nickname + '（' + item.username + (item.employeeNo ? ' / ' + item.employeeNo : '') + '）'"
                           :value="item.userId" />
              </el-select>
            </el-form-item>
          </el-col>
          <el-col :span="5">
            <el-form-item label="有效期" prop="durationMinutes">
              <el-select v-model="applyForm.durationMinutes" style="width: 100%">
                <el-option label="30 分钟" :value="30" />
                <el-option label="60 分钟" :value="60" />
                <el-option label="90 分钟" :value="90" />
                <el-option label="180 分钟" :value="180" />
              </el-select>
            </el-form-item>
          </el-col>
          <el-col :span="8">
            <el-form-item label="用途备注">
              <el-input v-model="applyForm.remark" maxlength="200" clearable placeholder="选填，如：代为处理报工问题" />
            </el-form-item>
          </el-col>
          <el-col :span="3">
            <el-form-item label-width="10px">
              <el-button type="primary" size="small" icon="el-icon-key" :loading="creating"
                         :disabled="!applyForm.userId" @click="handleCreate"
                         v-hasPermi="['system:user-temp-password:create']">生成</el-button>
            </el-form-item>
          </el-col>
        </el-row>
      </el-form>
    </el-card>

    <el-card shadow="never">
      <div slot="header">
        <span>我的申请记录</span>
      </div>
      <el-table v-loading="loading" :data="list">
        <el-table-column label="编号" prop="id" width="80" align="center" />
        <el-table-column label="目标用户" min-width="150" :show-overflow-tooltip="true">
          <template v-slot="scope">
            <span>{{ scope.row.nickname }}（{{ scope.row.username }}）</span>
          </template>
        </el-table-column>
        <el-table-column label="临时密码" min-width="180">
          <template v-slot="scope">
            <span v-if="scope.row.plainPassword" class="pwd-text" @click="copyText(scope.row.plainPassword)">{{ scope.row.plainPassword }}</span>
            <span v-else>—</span>
          </template>
        </el-table-column>
        <el-table-column label="有效期" width="90" align="center">
          <template v-slot="scope">{{ scope.row.durationMinutes }} 分钟</template>
        </el-table-column>
        <el-table-column label="过期时间" prop="expireTime" width="160" align="center">
          <template v-slot="scope">
            <span>{{ parseTime(scope.row.expireTime) }}</span>
          </template>
        </el-table-column>
        <el-table-column label="状态" width="90" align="center">
          <template v-slot="scope">
            <el-tag v-if="rowStatus(scope.row) === 'active'" type="success" size="mini">有效</el-tag>
            <el-tag v-else-if="rowStatus(scope.row) === 'expired'" type="info" size="mini">已过期</el-tag>
            <el-tag v-else type="danger" size="mini">已作废</el-tag>
          </template>
        </el-table-column>
        <el-table-column label="已使用" width="80" align="center">
          <template v-slot="scope">
            <span>{{ scope.row.usedCount || 0 }} 次</span>
          </template>
        </el-table-column>
        <el-table-column label="首次使用" prop="usedTime" width="160" align="center">
          <template v-slot="scope">
            <span>{{ scope.row.usedTime ? parseTime(scope.row.usedTime) : '—' }}</span>
          </template>
        </el-table-column>
        <el-table-column label="备注" prop="remark" min-width="140" :show-overflow-tooltip="true">
          <template v-slot="scope">
            <span>{{ scope.row.remark || '—' }}</span>
          </template>
        </el-table-column>
        <el-table-column label="申请人" prop="creatorNickname" width="110" align="center" :show-overflow-tooltip="true" />
        <el-table-column label="申请时间" prop="createTime" width="160" align="center">
          <template v-slot="scope">
            <span>{{ parseTime(scope.row.createTime) }}</span>
          </template>
        </el-table-column>
        <el-table-column label="操作" width="100" align="center" fixed="right">
          <template v-slot="scope">
            <el-button v-if="rowStatus(scope.row) === 'active'" size="mini" type="text" icon="el-icon-close"
                       @click="handleRevoke(scope.row)" v-hasPermi="['system:user-temp-password:revoke']">作废</el-button>
            <span v-else>—</span>
          </template>
        </el-table-column>
      </el-table>
      <pagination v-show="total > 0" :total="total" :page.sync="queryParams.pageNo" :limit.sync="queryParams.pageSize"
                  @pagination="getList" />
    </el-card>

    <!-- 生成结果；未过期前申请记录里仍可查看 -->
    <el-dialog title="临时密码已生成" :visible.sync="resultVisible" width="480px" append-to-body
               :close-on-click-modal="false" @close="resultClosed">
      <div class="result-user">
        {{ result.nickname }}（登录用户名：{{ result.username }}）
      </div>
      <div class="result-password" @click="copyPassword">{{ result.password }}</div>
      <div class="result-tip">
        过期时间：{{ parseTime(result.expireTime) }}<br />
        未过期前，可在下方申请记录里再次查看和复制。过期或作废后不再显示。<br />
        人员本人密码不受影响。点击上方密码可直接复制。
      </div>
      <div slot="footer">
        <el-button type="primary" size="small" @click="copyPassword">复制密码</el-button>
        <el-button size="small" @click="resultVisible = false">我已保存，关闭</el-button>
      </div>
    </el-dialog>
  </div>
</template>

<script>
import {
  createTempPassword,
  getManageableUserList,
  getTempPasswordPage,
  revokeTempPassword
} from '@/api/system/userTempPassword'

export default {
  name: 'UserTempPassword',
  data() {
    return {
      loading: false,
      creating: false,
      userLoading: false,
      userTotal: 0,
      userOptions: [],
      applyForm: {
        userId: undefined,
        durationMinutes: 90,
        remark: undefined
      },
      applyRules: {
        userId: [{ required: true, message: '请选择人员', trigger: 'change' }],
        durationMinutes: [{ required: true, message: '请选择有效期', trigger: 'change' }]
      },
      list: [],
      total: 0,
      queryParams: {
        pageNo: 1,
        pageSize: 10
      },
      resultVisible: false,
      result: {}
    }
  },
  created() {
    this.searchUsers('')
    this.getList()
  },
  methods: {
    searchUsers(keyword) {
      this.userLoading = true
      getManageableUserList(keyword || '').then(res => {
        const data = res.data
        if (Array.isArray(data)) {
          this.userOptions = data
          this.userTotal = data.length
        } else {
          this.userOptions = (data && data.list) || []
          this.userTotal = (data && data.total) || 0
        }
      }).catch(() => {
        this.userOptions = []
        this.userTotal = 0
      }).finally(() => {
        this.userLoading = false
      })
    },
    handleCreate() {
      this.$refs.applyForm.validate(valid => {
        if (!valid) {
          return
        }
        if (this.creating) {
          return
        }
        this.$modal.confirm('确认为【' + this.selectedUserName() + '】生成临时密码？该人员当前的临时密码（如有）将被作废。')
          .then(() => {
            this.creating = true
            return createTempPassword({
              userId: this.applyForm.userId,
              durationMinutes: this.applyForm.durationMinutes,
              remark: this.applyForm.remark
            })
          })
          .then(res => {
            this.result = res.data || {}
            this.resultVisible = true
            this.getList()
          })
          .catch(() => {})
          .finally(() => {
            this.creating = false
          })
      })
    },
    selectedUserName() {
      const hit = this.userOptions.find(item => item.userId === this.applyForm.userId)
      return hit ? (hit.nickname + '（' + hit.username + '）') : '该人员'
    },
    handleRevoke(row) {
      this.$modal.confirm('确认作废【' + row.nickname + '】的临时密码？作废后立即无法用于登录。').then(() => {
        return revokeTempPassword(row.id)
      }).then(() => {
        this.$modal.msgSuccess('已作废')
        this.getList()
      }).catch(() => {})
    },
    getList() {
      this.loading = true
      getTempPasswordPage(this.queryParams).then(res => {
        this.list = (res.data && res.data.list) || []
        this.total = (res.data && res.data.total) || 0
      }).finally(() => {
        this.loading = false
      })
    },
    rowStatus(row) {
      if (row.status === 2) {
        return 'revoked'
      }
      if (row.expireTime && new Date(row.expireTime).getTime() <= Date.now()) {
        return 'expired'
      }
      return 'active'
    },
    copyText(text) {
      const value = String(text || '')
      if (!value) {
        return
      }
      if (navigator.clipboard && navigator.clipboard.writeText) {
        navigator.clipboard.writeText(value).then(() => {
          this.$modal.msgSuccess('已复制')
        }).catch(() => {
          this.fallbackCopy(value)
        })
      } else {
        this.fallbackCopy(value)
      }
    },
    copyPassword() {
      this.copyText(this.result.password)
    },
    fallbackCopy(text) {
      const input = document.createElement('textarea')
      input.value = text
      document.body.appendChild(input)
      input.select()
      try {
        document.execCommand('copy')
        this.$modal.msgSuccess('已复制')
      } catch (e) {
        this.$modal.msgError('复制失败，请手动选择复制')
      }
      document.body.removeChild(input)
    },
    resultClosed() {
      this.result = {}
    }
  }
}
</script>

<style scoped>
.pwd-text {
  color: #087ce5;
  cursor: pointer;
  user-select: all;
}
.result-user {
  text-align: center;
  color: #606266;
  font-size: 14px;
}
.result-password {
  margin: 16px 0;
  padding: 12px;
  text-align: center;
  font-size: 24px;
  font-weight: 600;
  letter-spacing: 2px;
  color: #087ce5;
  background: #f4f8ff;
  border-radius: 6px;
  cursor: pointer;
  user-select: all;
}
.result-tip {
  color: #909399;
  font-size: 12px;
  line-height: 1.8;
  text-align: center;
}
</style>
