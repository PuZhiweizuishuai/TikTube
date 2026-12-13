<template>
  <v-container fluid class="pa-6">
    <v-card class="mx-auto w-100 mb-6" elevation="2" rounded="lg">
      <v-toolbar color="indigo" density="comfortable">
        <v-toolbar-title class="text-h5 font-weight-bold text-white">
          <v-icon class="mr-2">mdi-shield-account</v-icon>
          角色与权限
        </v-toolbar-title>
        <v-spacer></v-spacer>
        <v-btn
          color="white"
          prepend-icon="mdi-plus"
          variant="elevated"
          rounded="pill"
          :disabled="!canManage"
          @click="openCreateDialog"
        >
          新增角色
        </v-btn>
      </v-toolbar>

      <v-card-text class="pa-4">
        <v-alert
          v-if="!canManage"
          type="info"
          variant="tonal"
          density="compact"
          class="mb-4"
        >
          你只有查看权限，分配角色权限需要「管理角色权限」权限。
        </v-alert>

        <v-data-table
          :headers="headers"
          :items="roles"
          :loading="loading"
          class="elevation-0 rounded-lg"
          hover
        >
          <template #[`item.roleName`]="{ item }">
            <div class="d-flex flex-column">
              <div class="d-flex align-center">
                <span class="font-weight-medium">{{ item.roleName }}</span>
                <v-chip v-if="item.builtIn === 1" size="x-small" color="grey" class="ml-2">
                  内置
                </v-chip>
              </div>
              <span class="text-caption text-medium-emphasis">{{ item.roleCode }}</span>
            </div>
          </template>

          <template #[`item.description`]="{ item }">
            <span class="text-body-2">{{ item.description || '—' }}</span>
          </template>

          <template #[`item.userCount`]="{ item }">
            <v-chip size="small" variant="tonal" color="primary">{{ item.userCount }}</v-chip>
          </template>

          <template #[`item.permissionCount`]="{ item }">
            <v-chip v-if="item.roleCode === 'ROLE_ADMIN'" size="small" color="green" variant="tonal">
              全部
            </v-chip>
            <v-chip v-else size="small" variant="tonal" color="indigo">
              {{ item.permissionCount }}
            </v-chip>
          </template>

          <template #[`item.status`]="{ item }">
            <v-chip size="small" :color="item.status === 0 ? 'success' : 'grey'" variant="tonal">
              {{ item.status === 0 ? '启用' : '停用' }}
            </v-chip>
          </template>

          <template #[`item.actions`]="{ item }">
            <div class="d-flex justify-center">
              <v-tooltip location="top" text="分配权限">
                <template #activator="{ props }">
                  <v-btn
                    v-bind="props"
                    icon
                    size="small"
                    color="indigo"
                    variant="text"
                    :disabled="!canManage"
                    @click="openPermissionDialog(item)"
                  >
                    <v-icon>mdi-key-chain</v-icon>
                  </v-btn>
                </template>
              </v-tooltip>

              <v-tooltip location="top" text="编辑角色">
                <template #activator="{ props }">
                  <v-btn
                    v-bind="props"
                    icon
                    size="small"
                    color="primary"
                    variant="text"
                    :disabled="!canManage"
                    @click="openEditDialog(item)"
                  >
                    <v-icon>mdi-pencil</v-icon>
                  </v-btn>
                </template>
              </v-tooltip>

              <v-tooltip location="top" text="删除角色">
                <template #activator="{ props }">
                  <v-btn
                    v-bind="props"
                    icon
                    size="small"
                    color="error"
                    variant="text"
                    :disabled="!canManage || item.builtIn === 1"
                    @click="deleteRole(item)"
                  >
                    <v-icon>mdi-delete</v-icon>
                  </v-btn>
                </template>
              </v-tooltip>
            </div>
          </template>

          <template #no-data>
            <div class="d-flex flex-column align-center py-6">
              <v-icon size="x-large" color="grey-lighten-1" class="mb-4">mdi-shield-off-outline</v-icon>
              <span class="text-body-1 text-medium-emphasis">暂无角色</span>
            </div>
          </template>
        </v-data-table>
      </v-card-text>
    </v-card>

    <!-- 新增 / 编辑角色 -->
    <v-dialog v-model="roleDialog" max-width="560" transition="dialog-bottom-transition">
      <v-card elevation="4" rounded="lg">
        <v-toolbar color="indigo" density="comfortable">
          <v-toolbar-title class="text-h6 text-white">
            {{ isEditing ? '编辑角色' : '新增角色' }}
          </v-toolbar-title>
          <v-spacer></v-spacer>
          <v-btn icon @click="roleDialog = false">
            <v-icon>mdi-close</v-icon>
          </v-btn>
        </v-toolbar>

        <v-card-text class="pt-6">
          <v-text-field
            v-model="roleForm.roleCode"
            label="角色标识"
            placeholder="ROLE_REVIEWER"
            hint="以 ROLE_ 开头，只允许大写字母、数字和下划线；创建后不可修改"
            persistent-hint
            :disabled="isEditing && roleForm.builtIn === 1"
            variant="outlined"
            density="comfortable"
            class="mb-4"
            prepend-inner-icon="mdi-tag-outline"
          />

          <v-text-field
            v-model="roleForm.roleName"
            label="角色名称"
            placeholder="内容审核员"
            variant="outlined"
            density="comfortable"
            class="mb-4"
            prepend-inner-icon="mdi-account-badge-outline"
          />

          <v-textarea
            v-model="roleForm.description"
            label="角色描述"
            rows="2"
            variant="outlined"
            density="comfortable"
            class="mb-4"
          />

          <v-row>
            <v-col cols="6">
              <v-text-field
                v-model.number="roleForm.sort"
                label="排序"
                type="number"
                variant="outlined"
                density="comfortable"
                prepend-inner-icon="mdi-sort-numeric-ascending"
              />
            </v-col>
            <v-col cols="6" class="d-flex align-center">
              <v-switch
                v-model="roleForm.enabled"
                label="启用角色"
                color="success"
                hide-details
                :disabled="roleForm.roleCode === 'ROLE_ADMIN'"
              />
            </v-col>
          </v-row>
        </v-card-text>

        <v-card-actions class="pa-4">
          <v-spacer></v-spacer>
          <v-btn color="grey" variant="text" class="mr-2" @click="roleDialog = false">取消</v-btn>
          <v-btn
            color="indigo"
            variant="elevated"
            rounded="lg"
            :loading="saveLoading"
            prepend-icon="mdi-content-save"
            @click="saveRole"
          >
            保存
          </v-btn>
        </v-card-actions>
      </v-card>
    </v-dialog>

    <!-- 分配权限 -->
    <v-dialog v-model="permissionDialog" max-width="760" transition="dialog-bottom-transition">
      <v-card elevation="4" rounded="lg">
        <v-toolbar color="indigo" density="comfortable">
          <v-toolbar-title class="text-h6 text-white">
            分配权限 · {{ currentRole ? currentRole.roleName : '' }}
          </v-toolbar-title>
          <v-spacer></v-spacer>
          <v-btn icon @click="permissionDialog = false">
            <v-icon>mdi-close</v-icon>
          </v-btn>
        </v-toolbar>

        <v-card-text class="pt-5" style="max-height: 60vh; overflow-y: auto">
          <v-alert
            v-if="isAdminRole"
            type="success"
            variant="tonal"
            density="compact"
            class="mb-4"
          >
            管理员角色隐式拥有全部权限，无需手工分配；新增权限点后也会自动生效。
          </v-alert>

          <template v-else>
            <div
              v-for="group in permissionGroups"
              :key="group.module"
              class="mb-5"
            >
              <div class="d-flex align-center mb-2">
                <v-icon size="small" color="indigo" class="mr-2">mdi-folder-key-network-outline</v-icon>
                <span class="text-subtitle-2 font-weight-bold">{{ group.module }}</span>
                <v-chip size="x-small" class="ml-2" variant="tonal">
                  {{ group.permissions.length }}
                </v-chip>
              </div>
              <v-row dense>
                <v-col
                  v-for="permission in group.permissions"
                  :key="permission.id"
                  cols="12"
                  md="6"
                >
                  <v-checkbox
                    v-model="checkedPermissionIds"
                    :value="permission.id"
                    density="compact"
                    hide-details
                  >
                    <template #label>
                      <div>
                        <div class="text-body-2">{{ permission.permName }}</div>
                        <div class="text-caption text-medium-emphasis">{{ permission.permCode }}</div>
                      </div>
                    </template>
                  </v-checkbox>
                </v-col>
              </v-row>
            </div>
          </template>
        </v-card-text>

        <v-card-actions class="pa-4">
          <v-spacer></v-spacer>
          <v-btn color="grey" variant="text" class="mr-2" @click="permissionDialog = false">取消</v-btn>
          <v-btn
            v-if="!isAdminRole"
            color="indigo"
            variant="elevated"
            rounded="lg"
            :loading="permissionLoading"
            prepend-icon="mdi-content-save"
            @click="savePermissions"
          >
            保存权限
          </v-btn>
        </v-card-actions>
      </v-card>
    </v-dialog>

    <AppSnackbar :state="toast" />
  </v-container>
</template>

<script>
import AppSnackbar from '@/components/common/AppSnackbar.vue'
import { useMessage } from '@/composables/useMessage'
import { useUserStore } from '@/stores/userStore'

export default {
  name: 'RoleManageView',
  components: { AppSnackbar },
  setup() {
    const { toast, showMessage } = useMessage()
    return {
      toast,
      showMessage,
      userStore: useUserStore(),
    }
  },
  data() {
    return {
      loading: false,
      roles: [],
      permissions: [],
      headers: [
        { title: '角色', key: 'roleName', align: 'start', sortable: true },
        { title: '描述', key: 'description', align: 'start' },
        { title: '用户数', key: 'userCount', align: 'center', width: '90px' },
        { title: '权限数', key: 'permissionCount', align: 'center', width: '90px' },
        { title: '状态', key: 'status', align: 'center', width: '90px' },
        { title: '操作', key: 'actions', align: 'center', sortable: false, width: '140px' },
      ],

      roleDialog: false,
      isEditing: false,
      saveLoading: false,
      roleForm: {
        id: null,
        roleCode: '',
        roleName: '',
        description: '',
        sort: 100,
        enabled: true,
        builtIn: 0,
      },

      permissionDialog: false,
      currentRole: null,
      checkedPermissionIds: [],
      permissionLoading: false,
    }
  },
  computed: {
    canManage() {
      return this.userStore.hasPermission('admin:role:manage')
    },
    isAdminRole() {
      return this.currentRole && this.currentRole.roleCode === 'ROLE_ADMIN'
    },
    permissionGroups() {
      const groups = new Map()
      for (const permission of this.permissions) {
        const module = permission.module || '其他'
        if (!groups.has(module)) {
          groups.set(module, [])
        }
        groups.get(module).push(permission)
      }
      return Array.from(groups, ([module, permissions]) => ({ module, permissions }))
    },
  },
  created() {
    this.fetchRoles()
    this.fetchPermissions()
  },
  methods: {
    fetchRoles() {
      this.loading = true
      this.httpGet(
        '/admin/role/list',
        (json) => {
          this.roles = json?.data || []
          this.loading = false
        },
        () => {
          this.loading = false
        }
      )
    },
    fetchPermissions() {
      this.httpGet('/admin/permission/list', (json) => {
        this.permissions = json?.data || []
      })
    },
    openCreateDialog() {
      this.isEditing = false
      this.roleForm = {
        id: null,
        roleCode: '',
        roleName: '',
        description: '',
        sort: 100,
        enabled: true,
        builtIn: 0,
      }
      this.roleDialog = true
    },
    openEditDialog(role) {
      this.isEditing = true
      this.roleForm = {
        id: role.id,
        roleCode: role.roleCode,
        roleName: role.roleName,
        description: role.description || '',
        sort: role.sort ?? 100,
        enabled: role.status === 0,
        builtIn: role.builtIn,
      }
      this.roleDialog = true
    },
    saveRole() {
      const form = this.roleForm
      if (!form.roleCode || !form.roleName) {
        this.showMessage('请填写角色标识和角色名称', 'error')
        return
      }
      if (!/^ROLE_[A-Z0-9_]{2,40}$/.test(form.roleCode)) {
        this.showMessage('角色标识必须以 ROLE_ 开头，只允许大写字母、数字和下划线', 'error')
        return
      }
      const payload = {
        id: form.id,
        roleCode: form.roleCode,
        roleName: form.roleName,
        description: form.description,
        sort: form.sort,
        status: form.enabled ? 0 : 1,
      }
      const url = this.isEditing ? '/admin/role/update' : '/admin/role/save'
      this.saveLoading = true
      this.httpPost(
        url,
        payload,
        (json) => {
          this.saveLoading = false
          if (json?.status === 200) {
            this.showMessage('保存成功', 'success')
            this.roleDialog = false
            this.fetchRoles()
          } else {
            this.showMessage(json?.message || '保存失败', 'error')
          }
        },
        () => {
          this.saveLoading = false
        }
      )
    },
    deleteRole(role) {
      if (role.builtIn === 1) {
        this.showMessage('内置角色不能删除', 'warning')
        return
      }
      if (!window.confirm(`确定删除角色「${role.roleName}」吗？`)) {
        return
      }
      this.httpPost('/admin/role/delete', { id: role.id }, (json) => {
        if (json?.status === 200) {
          this.showMessage('删除成功', 'success')
          this.fetchRoles()
        } else {
          this.showMessage(json?.message || '删除失败', 'error')
        }
      })
    },
    openPermissionDialog(role) {
      this.currentRole = role
      this.checkedPermissionIds = []
      this.permissionDialog = true
      if (role.roleCode === 'ROLE_ADMIN') {
        return
      }
      this.httpGet(`/admin/role/permissions/${role.id}`, (json) => {
        this.checkedPermissionIds = json?.data || []
      })
    },
    savePermissions() {
      if (!this.currentRole) {
        return
      }
      this.permissionLoading = true
      this.httpPost(
        '/admin/role/permissions',
        {
          roleId: this.currentRole.id,
          permissionIds: this.checkedPermissionIds,
        },
        (json) => {
          this.permissionLoading = false
          if (json?.status === 200) {
            this.showMessage('权限保存成功', 'success')
            this.permissionDialog = false
            this.fetchRoles()
          } else {
            this.showMessage(json?.message || '保存失败', 'error')
          }
        },
        () => {
          this.permissionLoading = false
        }
      )
    },
  },
}
</script>
