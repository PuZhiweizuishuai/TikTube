<template>
  <v-container fluid class="pa-6">
    <v-card class="mx-auto w-100 mb-6" elevation="2" rounded="lg">
      <v-toolbar color="green" density="comfortable">
        <v-toolbar-title class="text-h5 font-weight-bold text-white">
          <v-icon class="mr-2">mdi-account-group</v-icon>
          用户列表
        </v-toolbar-title>
        <v-spacer></v-spacer>
        <v-text-field
          v-model="search"
          prepend-inner-icon="mdi-magnify"
          label="搜索用户"
          single-line
          hide-details
          density="compact"
          bg-color="grey-lighten-4"
          variant="solo"
          class="mr-4 rounded-pill"
          style="max-width: 300px"
          @keydown="searchUser"
        ></v-text-field>
        <v-btn
          color="white"
          prepend-icon="mdi-account-plus"
          variant="elevated"
          :disabled="!canManageUsers"
          @click="openAddUserDialog"
          rounded="pill"
          class="mr-2"
        >
          新增用户
        </v-btn>
      </v-toolbar>

      <v-card-text class="pa-4">
        <v-data-table
          :headers="headers"
          :items="users"
          :loading="loading"
          :items-per-page="pageSize"
          class="elevation-0 rounded-lg"
          mobile-breakpoint="md"
          :hide-default-header="$vuetify.display.smAndDown"
          hover
        >
          <template #[`item.id`]="{ item }">
            <v-chip
              size="small"
              :to="`/user/${item.id}`"
              class="font-weight-medium text-primary text-subtitle-2"
              rounded="lg"
            >
              #{{ item.id }}
            </v-chip>
          </template>

          <template #[`item.username`]="{ item }">
            <div class="d-flex align-center">
              <v-avatar size="36" class="mr-3 elevation-2">
                <v-img :src="item.avatarUrl" alt="用户头像"></v-img>
              </v-avatar>
              <div>
                <v-btn
                  :to="`/user/${item.id}`"
                  variant="text"
                  color="primary"
                  density="comfortable"
                  class="px-0 font-weight-bold text-subtitle-1"
                >
                  {{ item.username }}
                </v-btn>
                <div class="text-caption text-grey" v-if="item.introduction">
                  {{
                    item.introduction.length > 20
                      ? item.introduction.slice(0, 20) + '...'
                      : item.introduction
                  }}
                </div>
              </div>
            </div>
          </template>

          <template #[`item.createTime`]="{ item }">
            <div class="d-flex flex-column">
              <span class="text-subtitle-2">{{ formatDate(item.createTime) }}</span>
              <span class="text-caption text-grey">
                {{ getTimeAgo(item.createTime) }}
              </span>
            </div>
          </template>

          <template #[`item.roles`]="{ item }">
            <div class="d-flex flex-wrap ga-1 justify-center">
              <v-chip
                v-for="role in item.roles || []"
                :key="role.roleId"
                :color="getRoleColor(role.roleCode)"
                size="small"
                class="text-white font-weight-medium"
                variant="elevated"
                @click="canAssignRoles && openRoleDialog(item)"
                rounded="pill"
              >
                {{ role.roleName }}
              </v-chip>
              <span v-if="!item.roles || item.roles.length === 0" class="text-caption text-grey">
                未分配
              </span>
            </div>
          </template>

          <template #[`item.roleExpire`]="{ item }">
            <div v-if="expiringRoles(item).length > 0" class="d-flex flex-column">
              <div
                v-for="role in expiringRoles(item)"
                :key="role.roleId"
                class="d-flex align-center justify-center"
              >
                <v-icon size="small" color="amber-darken-2" class="mr-1">mdi-calendar-end</v-icon>
                <span class="text-caption">{{ role.roleName }}：{{ formatDate(role.expireTime) }}</span>
              </div>
            </div>
            <v-icon v-else color="grey-lighten-1">mdi-minus</v-icon>
          </template>

          <template #[`item.status`]="{ item }">
            <div>
              <v-chip size="small" color="green" v-if="item.status == 0">正常</v-chip>
              <v-chip size="small" color="red" v-if="item.status == 1">封禁</v-chip>
              <span v-if="item.status == 1">{{ formatDate(item.blockEndTime) }}</span>
            </div>
          </template>

          <template #[`item.actions`]="{ item }">
            <div class="d-flex">
              <v-tooltip location="top" text="封禁用户">
                <template #activator="{ props }">
                  <v-btn
                    v-bind="props"
                    icon
                    size="small"
                    color="error"
                    variant="text"
                    @click="openBlockUserDialog(item)"
                    class="mr-2"
                  >
                    <v-icon>mdi-account-lock</v-icon>
                  </v-btn>
                </template>
              </v-tooltip>

              <v-tooltip location="top" text="重置密码">
                <template #activator="{ props }">
                  <v-btn
                    v-bind="props"
                    icon
                    size="small"
                    color="orange"
                    variant="text"
                    @click="openResetPasswordDialog(item)"
                  >
                    <v-icon>mdi-lock-reset</v-icon>
                  </v-btn>
                </template>
              </v-tooltip>
            </div>
          </template>

          <template #no-data>
            <div class="d-flex flex-column align-center py-6">
              <v-icon size="x-large" color="grey-lighten-1" class="mb-4">mdi-account-search</v-icon>
              <span class="text-body-1 text-medium-emphasis">没有找到用户数据</span>
              <v-btn color="primary" class="mt-4" @click="fetchUsers" prepend-icon="mdi-refresh">
                刷新数据
              </v-btn>
            </div>
          </template>

          <template #bottom>
            <div class="d-flex justify-space-between align-center pa-4">
              <div class="text-caption text-medium-emphasis">共 {{ totalCount }} 名用户</div>
              <Pagination
                v-model="page"
                :length="totalPage"
                :total-visible="7"
                rounded="lg"
                density="comfortable"
                @update:model-value="fetchUsers"
              />
            </div>
          </template>

          <template #loading>
            <div class="d-flex align-center justify-center pa-4">
              <v-progress-circular indeterminate color="primary"></v-progress-circular>
              <span class="ml-4 text-medium-emphasis">加载中，请稍候...</span>
            </div>
          </template>
        </v-data-table>
      </v-card-text>
    </v-card>

    <!-- 角色设置弹窗 -->
    <v-dialog v-model="roleDialog" max-width="500" transition="dialog-bottom-transition">
      <v-card elevation="4" rounded="lg">
        <v-toolbar color="primary" density="comfortable">
          <v-toolbar-title class="text-h6 text-white d-flex align-center">
            <v-icon class="mr-2">mdi-shield-account</v-icon>
            设置用户角色
          </v-toolbar-title>
          <v-spacer></v-spacer>
          <v-btn icon @click="roleDialog = false">
            <v-icon>mdi-close</v-icon>
          </v-btn>
        </v-toolbar>

        <v-card-text class="pt-6">
          <div class="d-flex align-center mb-6">
            <v-avatar size="60" class="mr-4 elevation-2">
              <v-img :src="selectedUser ? selectedUser.avatarUrl : ''" alt="用户头像"></v-img>
            </v-avatar>
            <div>
              <div class="text-h6 font-weight-bold">
                {{ selectedUser ? selectedUser.username : '' }}
              </div>
              <div class="text-caption text-medium-emphasis">
                ID: {{ selectedUser ? selectedUser.id : '' }}
              </div>
              <div class="d-flex align-center mt-1">
                <v-icon size="small" color="primary" class="mr-1">mdi-email-outline</v-icon>
                <span class="text-caption">{{ selectedUser ? selectedUser.mail : '' }}</span>
              </div>
            </div>
          </div>

          <v-divider class="mb-4"></v-divider>

          <div class="font-weight-medium mb-1">用户角色（可多选，权限取并集）</div>
          <div class="text-caption text-medium-emphasis mb-3">
            普通用户是基础角色，始终保留；其他角色可单独设置到期时间，留空表示永久。
          </div>

          <v-progress-linear v-if="rolesLoading" indeterminate color="primary" class="mb-3" />

          <div v-else class="role-assignment-list">
            <div v-for="role in rolesList" :key="role.id" class="role-assignment-item">
              <v-checkbox
                v-model="assignedRoleIds"
                :value="role.id"
                :disabled="role.roleCode === 'ROLE_USER'"
                density="comfortable"
                hide-details
              >
                <template #label>
                  <div class="d-flex align-center">
                    <v-icon :color="getRoleColor(role.roleCode)" size="small" class="mr-2">
                      {{ roleIcon(role.roleCode) }}
                    </v-icon>
                    <span class="font-weight-medium">{{ role.roleName }}</span>
                    <span class="text-caption text-medium-emphasis ml-2">{{ role.roleCode }}</span>
                    <v-chip v-if="role.builtIn === 1" size="x-small" class="ml-2">内置</v-chip>
                  </div>
                </template>
              </v-checkbox>

              <div
                v-if="assignedRoleIds.includes(role.id) && role.roleCode !== 'ROLE_USER'"
                class="pl-10 pb-2"
              >
                <v-menu
                  v-model="roleDateMenus[role.id]"
                  :close-on-content-click="false"
                  transition="scale-transition"
                  min-width="auto"
                >
                  <template #activator="{ props }">
                    <v-text-field
                      v-model="roleExpiry[role.id]"
                      :label="`${role.roleName} 到期日期（留空永久）`"
                      readonly
                      clearable
                      v-bind="props"
                      prepend-inner-icon="mdi-calendar-end"
                      variant="outlined"
                      density="compact"
                      hide-details
                      class="mt-2"
                    ></v-text-field>
                  </template>
                  <v-date-picker
                    v-model="roleExpiry[role.id]"
                    @update:model-value="roleDateMenus[role.id] = false"
                    color="primary"
                  ></v-date-picker>
                </v-menu>
              </div>
            </div>
          </div>
        </v-card-text>

        <v-card-actions class="pa-4">
          <v-spacer></v-spacer>
          <v-btn color="grey" variant="text" @click="roleDialog = false" class="mr-2"> 取消 </v-btn>
          <v-btn
            color="primary"
            variant="elevated"
            @click="updateUserRole"
            :loading="updateRoleLoading"
            :disabled="!canAssignRoles"
            rounded="lg"
            prepend-icon="mdi-content-save"
          >
            保存
          </v-btn>
        </v-card-actions>
      </v-card>
    </v-dialog>

    <!-- 重置密码弹窗 -->
    <v-dialog v-model="resetPasswordDialog" max-width="460" transition="dialog-top-transition">
      <v-card elevation="4" rounded="lg">
        <v-toolbar color="orange" density="comfortable">
          <v-toolbar-title class="text-h6 text-white d-flex align-center">
            <v-icon class="mr-2">mdi-lock-reset</v-icon>
            重置用户密码
          </v-toolbar-title>
          <v-spacer></v-spacer>
          <v-btn icon @click="resetPasswordDialog = false">
            <v-icon>mdi-close</v-icon>
          </v-btn>
        </v-toolbar>

        <v-card-text class="py-6">
          <div class="d-flex align-center mb-4">
            <v-avatar size="42" class="mr-3 elevation-1">
              <v-img :src="selectedUser ? selectedUser.avatarUrl : ''" alt="用户头像"></v-img>
            </v-avatar>
            <div class="text-h6 font-weight-medium">
              {{ selectedUser ? selectedUser.username : '' }}
            </div>
          </div>

          <v-alert
            v-if="!newPassword"
            color="warning"
            icon="mdi-alert"
            border="start"
            elevation="1"
            class="mb-6"
          >
            您确定要重置此用户的密码吗？此操作将生成一个新的随机密码，请确保将新密码安全地传达给用户。
          </v-alert>

          <v-expand-transition>
            <div v-if="newPassword" class="mt-4">
              <v-alert
                color="success"
                icon="mdi-check-circle"
                border="start"
                elevation="2"
                density="compact"
                class="mb-4"
              >
                密码已成功重置！
              </v-alert>

              <v-card variant="outlined" class="pa-4 password-display">
                <div class="text-subtitle-2 mb-2">新密码</div>
                <div class="d-flex align-center">
                  <code class="text-h6 font-weight-bold password-text">{{ newPassword }}</code>
                  <v-spacer></v-spacer>
                  <v-btn
                    icon
                    color="primary"
                    size="small"
                    variant="text"
                    @click="copyToClipboard(newPassword)"
                    class="ml-2"
                  >
                    <v-icon>mdi-content-copy</v-icon>
                  </v-btn>
                </div>
              </v-card>

              <div class="text-caption text-medium-emphasis mt-2">
                <v-icon size="small" class="mr-1">mdi-information</v-icon>
                请保存此密码，关闭窗口后将无法再次查看
              </div>
            </div>
          </v-expand-transition>
        </v-card-text>

        <v-card-actions class="pa-4">
          <v-spacer></v-spacer>
          <v-btn
            v-if="newPassword"
            color="primary"
            variant="text"
            @click="resetPasswordDialog = false"
            class="mr-2"
          >
            关闭
          </v-btn>
          <v-btn
            v-if="!newPassword"
            color="grey"
            variant="text"
            @click="resetPasswordDialog = false"
            class="mr-2"
          >
            取消
          </v-btn>
          <v-btn
            v-if="!newPassword"
            color="warning"
            variant="elevated"
            @click="resetPassword"
            :loading="resetLoading"
            rounded="lg"
            prepend-icon="mdi-lock-reset"
          >
            重置密码
          </v-btn>
        </v-card-actions>
      </v-card>
    </v-dialog>

    <!-- 新增用户弹窗 -->
    <v-dialog v-model="addUserDialog" max-width="600" transition="dialog-bottom-transition">
      <v-card elevation="4" rounded="lg">
        <v-toolbar color="primary" density="comfortable">
          <v-toolbar-title class="text-h6 text-white d-flex align-center">
            <v-icon class="mr-2">mdi-account-plus</v-icon>
            新增用户
          </v-toolbar-title>
          <v-spacer></v-spacer>
          <v-btn icon @click="addUserDialog = false">
            <v-icon>mdi-close</v-icon>
          </v-btn>
        </v-toolbar>

        <v-card-text class="py-6">
          <v-form ref="addUserForm" @submit.prevent="addUser">
            <v-row>
              <v-col cols="12" md="6">
                <v-text-field
                  v-model="newUser.mail"
                  label="邮箱"
                  placeholder="请输入邮箱"
                  :rules="[
                    (v) => !!v || '邮箱不能为空',
                    (v) => /^.+@.+\..+$/.test(v) || '邮箱格式错误',
                  ]"
                  type="email"
                  density="comfortable"
                  variant="outlined"
                  prepend-inner-icon="mdi-email-outline"
                  clearable
                  required
                />
              </v-col>

              <v-col cols="12" md="6">
                <v-text-field
                  v-model="newUser.phone"
                  label="手机号"
                  placeholder="请输入手机号（选填）"
                  density="comfortable"
                  variant="outlined"
                  prepend-inner-icon="mdi-phone-outline"
                  clearable
                />
              </v-col>
            </v-row>

            <v-row>
              <v-col cols="12" md="6">
                <v-text-field
                  v-model="newUser.username"
                  label="昵称"
                  placeholder="用户昵称"
                  :rules="[(v) => !!v || '昵称不能为空']"
                  density="comfortable"
                  variant="outlined"
                  prepend-inner-icon="mdi-account-outline"
                  clearable
                  required
                />
              </v-col>

              <v-col cols="12" md="6">
                <v-text-field
                  v-model="newUser.password"
                  label="密码"
                  placeholder="请设置密码"
                  :rules="[
                    (v) => !!v || '密码不能为空',
                    (v) => (v && v.length >= 6) || '密码长度不能小于6个字符',
                  ]"
                  density="comfortable"
                  variant="outlined"
                  prepend-inner-icon="mdi-lock-outline"
                  :append-inner-icon="showPassword ? 'mdi-eye-off' : 'mdi-eye'"
                  @click:append-inner="showPassword = !showPassword"
                  :type="showPassword ? 'text' : 'password'"
                  clearable
                  required
                />
              </v-col>
            </v-row>

            <v-row class="mt-2">
              <v-col cols="12">
                <v-select
                  v-model="newUser.roleCode"
                  :items="rolesList"
                  item-title="roleName"
                  item-value="roleCode"
                  label="初始角色"
                  hint="普通用户会自动绑定；选择其他角色时可设置到期时间"
                  persistent-hint
                  variant="outlined"
                  density="comfortable"
                  prepend-inner-icon="mdi-shield-account-outline"
                >
                  <template #item="{ item, props }">
                    <v-list-item v-bind="props">
                      <template #prepend>
                        <v-icon :color="getRoleColor(item.raw.roleCode)">
                          {{ roleIcon(item.raw.roleCode) }}
                        </v-icon>
                      </template>
                      <template #subtitle>{{ item.raw.roleCode }}</template>
                    </v-list-item>
                  </template>
                </v-select>
              </v-col>
            </v-row>

            <v-expand-transition>
              <div
                v-if="newUser.roleCode && newUser.roleCode !== 'ROLE_USER'"
                class="date-pickers-container mt-4"
              >
                <div class="font-weight-medium mb-3">
                  <v-icon color="primary" class="mr-1">mdi-calendar-clock</v-icon>
                  设置角色到期时间（留空永久）
                </div>
                <v-menu
                  v-model="newUserExpireMenu"
                  :close-on-content-click="false"
                  transition="scale-transition"
                  min-width="auto"
                >
                  <template #activator="{ props }">
                    <v-text-field
                      v-model="newUser.expireDate"
                      label="到期日期"
                      readonly
                      clearable
                      v-bind="props"
                      prepend-inner-icon="mdi-calendar-end"
                      variant="outlined"
                      density="comfortable"
                      hide-details
                    ></v-text-field>
                  </template>
                  <v-date-picker
                    v-model="newUser.expireDate"
                    @update:model-value="newUserExpireMenu = false"
                    color="primary"
                  ></v-date-picker>
                </v-menu>
              </div>
            </v-expand-transition>
          </v-form>
        </v-card-text>

        <v-card-actions class="pa-4">
          <v-spacer></v-spacer>
          <v-btn color="grey" variant="text" @click="addUserDialog = false" class="mr-2">
            取消
          </v-btn>
          <v-btn
            color="primary"
            variant="elevated"
            @click="addUser"
            :loading="addUserLoading"
            rounded="lg"
            prepend-icon="mdi-account-plus"
          >
            创建用户
          </v-btn>
        </v-card-actions>
      </v-card>
    </v-dialog>

    <!-- 封禁用户弹窗 -->
    <v-dialog v-model="blockUserDialog" max-width="500" transition="dialog-bottom-transition">
      <v-card elevation="4" rounded="lg">
        <v-toolbar
          :color="selectedUser && selectedUser.status === 1 ? 'success' : 'error'"
          density="comfortable"
        >
          <v-toolbar-title class="text-h6 text-white d-flex align-center">
            <v-icon class="mr-2">{{
              selectedUser && selectedUser.status === 1 ? 'mdi-account-check' : 'mdi-account-lock'
            }}</v-icon>
            {{ selectedUser && selectedUser.status === 1 ? '解除封禁' : '封禁用户' }}
          </v-toolbar-title>
          <v-spacer></v-spacer>
          <v-btn icon @click="blockUserDialog = false">
            <v-icon>mdi-close</v-icon>
          </v-btn>
        </v-toolbar>

        <v-card-text class="pt-6">
          <div class="d-flex align-center mb-6">
            <v-avatar size="60" class="mr-4 elevation-2">
              <v-img :src="selectedUser ? selectedUser.avatarUrl : ''" alt="用户头像"></v-img>
            </v-avatar>
            <div>
              <div class="text-h6 font-weight-bold">
                {{ selectedUser ? selectedUser.username : '' }}
              </div>
              <div class="text-caption text-medium-emphasis">
                ID: {{ selectedUser ? selectedUser.id : '' }}
              </div>
              <div class="d-flex align-center mt-1">
                <v-icon size="small" color="primary" class="mr-1">mdi-email-outline</v-icon>
                <span class="text-caption">{{ selectedUser ? selectedUser.mail : '' }}</span>
              </div>
            </div>
          </div>

          <v-divider class="mb-4"></v-divider>

          <v-alert
            :color="selectedUser && selectedUser.status === 1 ? 'success' : 'warning'"
            :icon="selectedUser && selectedUser.status === 1 ? 'mdi-information' : 'mdi-alert'"
            border="start"
            elevation="1"
            class="mb-4"
          >
            <span v-if="selectedUser && selectedUser.status === 1">
              该用户当前已被封禁
              <span v-if="selectedUser.blockEndTime > 0">
                至 {{ formatDate(selectedUser.blockEndTime) }}
              </span>
              <span v-else>（永久封禁）</span>
            </span>
            <span v-else> 您确定要封禁此用户吗？封禁后该用户将无法登录系统。 </span>
          </v-alert>

          <v-expand-transition>
            <div v-if="selectedUser && selectedUser.status === 0">
              <div class="font-weight-medium mb-3">选择封禁类型</div>
              <v-radio-group v-model="blockType" class="mb-4">
                <v-radio value="temporary">
                  <template #label>
                    <div class="d-flex align-center">
                      <v-icon color="orange" class="mr-1">mdi-clock-outline</v-icon>
                      <span>临时封禁</span>
                    </div>
                  </template>
                </v-radio>
                <v-radio value="permanent">
                  <template #label>
                    <div class="d-flex align-center">
                      <v-icon color="red" class="mr-1">mdi-block-helper</v-icon>
                      <span>永久封禁</span>
                    </div>
                  </template>
                </v-radio>
              </v-radio-group>

              <v-expand-transition>
                <div v-if="blockType === 'temporary'">
                  <div class="font-weight-medium mb-3">
                    <v-icon color="primary" class="mr-1">mdi-calendar-clock</v-icon>
                    设置封禁结束时间
                  </div>
                  <v-menu
                    v-model="blockEndDateMenu"
                    :close-on-content-click="false"
                    transition="scale-transition"
                    min-width="auto"
                  >
                    <template #activator="{ props }">
                      <v-text-field
                        v-model="blockEndDate"
                        label="封禁结束日期"
                        readonly
                        v-bind="props"
                        prepend-inner-icon="mdi-calendar-end"
                        variant="outlined"
                        density="comfortable"
                      ></v-text-field>
                    </template>
                    <v-date-picker
                      v-model="blockEndDate"
                      @update:model-value="blockEndDateMenu = false"
                      color="primary"
                    ></v-date-picker>
                  </v-menu>
                </div>
              </v-expand-transition>
            </div>
          </v-expand-transition>
        </v-card-text>

        <v-card-actions class="pa-4">
          <v-spacer></v-spacer>
          <v-btn color="grey" variant="text" @click="blockUserDialog = false" class="mr-2">
            取消
          </v-btn>
          <v-btn
            :color="selectedUser && selectedUser.status === 1 ? 'success' : 'error'"
            variant="elevated"
            @click="updateUserBlockStatus"
            :loading="blockUserLoading"
            rounded="lg"
            :prepend-icon="
              selectedUser && selectedUser.status === 1 ? 'mdi-account-check' : 'mdi-account-lock'
            "
          >
            {{ selectedUser && selectedUser.status === 1 ? '解除封禁' : '确认封禁' }}
          </v-btn>
        </v-card-actions>
      </v-card>
    </v-dialog>

    <AppSnackbar :state="toast" />
  </v-container>
</template>

<script>
import AppSnackbar from '@/components/common/AppSnackbar.vue'
import Pagination from '@/components/common/Pagination.vue'
import { useMessage } from '@/composables/useMessage'
import { useUserStore } from '@/stores/userStore'
import { formatDate } from '@/utils/format'

export default {
  name: 'UserList',
  components: { AppSnackbar, Pagination },
  setup() {
    const { toast, showMessage } = useMessage()

    return {
      toast,
      showMessage,
      userStore: useUserStore(),
      // 模板里直接使用格式化函数
      formatDate,
    }
  },
  data() {
    return {
      users: [],
      loading: false,
      search: '',
      page: 1,
      pageSize: 20,
      totalPage: 1,
      totalCount: 0,
      headers: [
        { title: 'ID', key: 'id', align: 'start', sortable: true, width: '80px' },
        { title: '用户名', key: 'username', align: 'start', sortable: true, width: '220px' },
        { title: '邮箱', key: 'mail', align: 'start', sortable: true },
        { title: '电话', key: 'phone', align: 'start', sortable: true },
        { title: '注册时间', key: 'createTime', align: 'start', sortable: true },
        { title: '投稿数量', key: 'submitCount', align: 'center', sortable: true, width: '100px' },
        { title: '粉丝数量', key: 'fansCount', align: 'center', sortable: true, width: '100px' },
        { title: '用户角色', key: 'roles', align: 'center', sortable: false },
        { title: '用户状态', key: 'status', align: 'center', width: '100px' },
        { title: '角色有效期', key: 'roleExpire', align: 'center', sortable: false },
        { title: '操作', key: 'actions', align: 'center', sortable: false, width: '100px' },
      ],

      // 角色设置相关
      roleDialog: false,
      selectedUser: null,
      rolesList: [],
      rolesLoading: false,
      assignedRoleIds: [],
      roleExpiry: {},
      roleDateMenus: {},
      updateRoleLoading: false,

      // 重置密码相关
      resetPasswordDialog: false,
      newPassword: '',
      resetLoading: false,

      // 封禁用户相关
      blockUserDialog: false,
      blockType: 'temporary',
      blockEndDate: null,
      blockEndDateMenu: false,
      blockUserLoading: false,

      // 新增用户相关
      addUserDialog: false,
      addUserLoading: false,
      showPassword: false,
      newUser: {
        mail: '',
        phone: '',
        username: '',
        password: '',
        roleCode: 'ROLE_USER',
        expireDate: null,
      },
      newUserExpireMenu: false,
    }
  },
  created() {
    this.fetchUsers()
    if (this.canAssignRoles) {
      this.fetchRoles()
    }
    this.initNewUserDates()
  },
  computed: {
    canAssignRoles() {
      return this.userStore.hasPermission('admin:user:role')
    },
    canManageUsers() {
      return this.userStore.hasPermission('admin:user:manage')
    },
  },
  methods: {
    fetchUsers() {
      this.loading = true
      this.httpGet(`/admin/user/list?limit=${this.pageSize}&page=${this.page}`, (json) => {
        if (json && json.data) {
          this.users = json.data.list
          this.totalCount = json.data.totalCount
          this.totalPage = json.data.totalPage
          this.pageSize = json.data.pageSize
        }
        this.loading = false
      })
    },
    searchUser(e) {
      if (e.key !== 'Enter') {
        return
      }
      if (this.search == '') {
        this.fetchUsers()
        return
      }
      this.httpGet(
        `/admin/user/list?limit=${this.pageSize}&page=${this.page}&search=${this.search}`,
        (json) => {
          if (json && json.data) {
            this.users = json.data.list
            this.totalCount = json.data.totalCount
            this.totalPage = json.data.totalPage
          }
          this.loading = false
        }
      )
    },
    getTimeAgo(timestamp) {
      if (!timestamp) return ''
      const now = new Date()
      const date = new Date(timestamp)
      const diffInSeconds = Math.floor((now - date) / 1000)

      if (diffInSeconds < 60) {
        return `${diffInSeconds}秒前`
      } else if (diffInSeconds < 3600) {
        return `${Math.floor(diffInSeconds / 60)}分钟前`
      } else if (diffInSeconds < 86400) {
        return `${Math.floor(diffInSeconds / 3600)}小时前`
      } else if (diffInSeconds < 2592000) {
        return `${Math.floor(diffInSeconds / 86400)}天前`
      } else if (diffInSeconds < 31536000) {
        return `${Math.floor(diffInSeconds / 2592000)}个月前`
      } else {
        return `${Math.floor(diffInSeconds / 31536000)}年前`
      }
    },
    getRoleColor(roleCode) {
      switch (roleCode) {
        case 'ROLE_ADMIN':
          return 'red'
        case 'ROLE_VIP':
          return 'amber-darken-2'
        default:
          return 'blue'
      }
    },
    roleIcon(roleCode) {
      switch (roleCode) {
        case 'ROLE_ADMIN':
          return 'mdi-shield-account'
        case 'ROLE_VIP':
          return 'mdi-crown'
        default:
          return 'mdi-account'
      }
    },
    expiringRoles(item) {
      return (item.roles || []).filter((role) => role.expireTime)
    },
    fetchRoles() {
      this.httpGet('/admin/role/list', (json) => {
        this.rolesList = json?.data || []
      })
    },
    openRoleDialog(user) {
      if (!this.canAssignRoles) {
        this.showMessage('你没有分配用户角色的权限', 'warning')
        return
      }
      this.selectedUser = user
      this.assignedRoleIds = []
      this.roleExpiry = {}
      this.roleDateMenus = {}
      this.rolesLoading = true
      this.roleDialog = true
      // 先用列表里的角色回填，接口返回后再以最新数据覆盖
      this.applyUserRoles(user.roles || [])
      this.httpGet(
        `/admin/user/roles/${user.id}`,
        (json) => {
          this.applyUserRoles(json?.data || [])
          this.rolesLoading = false
        },
        () => {
          this.rolesLoading = false
        }
      )
    },
    applyUserRoles(roles) {
      const assigned = []
      const expiry = {}
      for (const role of roles) {
        assigned.push(role.roleId)
        if (role.expireTime) {
          expiry[role.roleId] = this.formatDateForPicker(role.expireTime)
        }
      }
      // 普通用户是基础角色，始终保留
      const baseRole = this.rolesList.find((role) => role.roleCode === 'ROLE_USER')
      if (baseRole && !assigned.includes(baseRole.id)) {
        assigned.push(baseRole.id)
      }
      this.assignedRoleIds = assigned
      this.roleExpiry = expiry
    },
    formatDateForPicker(timestamp) {
      const date = new Date(timestamp)
      return `${date.getFullYear()}-${String(date.getMonth() + 1).padStart(2, '0')}-${String(
        date.getDate()
      ).padStart(2, '0')}`
    },
    updateUserRole() {
      if (!this.selectedUser) return
      if (this.rolesList.length === 0) {
        this.showMessage('角色列表尚未加载，请刷新后重试', 'error')
        return
      }

      const roles = []
      for (const roleId of this.assignedRoleIds) {
        const role = this.rolesList.find((item) => item.id === roleId)
        if (!role) continue
        let expireTime = null
        if (role.roleCode !== 'ROLE_USER' && this.roleExpiry[roleId]) {
          const end = new Date(this.roleExpiry[roleId])
          end.setHours(23, 59, 59, 999)
          expireTime = end.getTime()
          if (expireTime <= Date.now()) {
            this.showMessage(`角色「${role.roleName}」的到期时间必须晚于当前时间`, 'error')
            return
          }
        }
        roles.push({ roleId, expireTime })
      }

      this.updateRoleLoading = true
      this.httpPost(
        '/admin/user/roles',
        { userId: this.selectedUser.id, roles },
        (json) => {
          this.updateRoleLoading = false
          if (json?.status === 200) {
            this.showMessage('用户角色更新成功', 'success')
            this.fetchUsers()
            this.roleDialog = false
          } else {
            this.showMessage(json?.message || '用户角色更新失败', 'error')
          }
        },
        () => {
          this.updateRoleLoading = false
        }
      )
    },
    openResetPasswordDialog(user) {
      this.selectedUser = user
      this.newPassword = ''
      this.resetPasswordDialog = true
    },
    openBlockUserDialog(item) {
      this.selectedUser = item
      this.blockType = 'temporary'

      // 设置默认封禁结束时间为一周后
      const oneWeekLater = new Date()
      oneWeekLater.setDate(oneWeekLater.getDate() + 7)
      this.blockEndDate = this.formatDateForPicker(oneWeekLater)

      this.blockUserDialog = true
    },
    updateUserBlockStatus() {
      if (!this.selectedUser) return

      this.blockUserLoading = true

      try {
        let blockEndTime = 0

        // 如果是解除封禁
        if (this.selectedUser.status === 1) {
          blockEndTime = 0
        } else {
          // 如果是封禁用户
          if (this.blockType === 'permanent') {
            blockEndTime = 0 // 永久封禁
          } else {
            // 临时封禁，将日期转换为时间戳
            const endDate = new Date(this.blockEndDate)
            endDate.setHours(23, 59, 59, 999) // 设置为当天的最后一毫秒
            blockEndTime = endDate.getTime()
          }
        }

        // 修改为使用httpPost方法
        this.httpPost(
          '/admin/user/lock',
          {
            id: this.selectedUser.id,
            status: this.selectedUser.status === 1 ? 0 : 1, // 切换状态
            blockEndTime: blockEndTime,
          },
          (json) => {
            if (json.data === true) {
              // 操作成功
              this.showMessage(
                this.selectedUser.status === 1 ? '用户已解除封禁' : '用户已被封禁',
                'success'
              )

              // 更新用户状态
              this.selectedUser.status = this.selectedUser.status === 1 ? 0 : 1
              this.selectedUser.blockEndTime = blockEndTime

              // 刷新用户列表
              this.fetchUsers()

              // 关闭弹窗
              this.blockUserDialog = false
            } else {
              this.showMessage('操作失败，请重试', 'error')
            }
            this.blockUserLoading = false
          }
        )
      } catch (error) {
        console.error('封禁用户出错:', error)
        this.showMessage('操作失败: ' + (error.response?.data?.message || '未知错误'), 'error')
        this.blockUserLoading = false
      }
    },
    resetPassword() {
      if (!this.selectedUser) return

      this.resetLoading = true
      this.httpPost('/admin/user/update/pwd', { id: this.selectedUser.id }, (json) => {
        if (json.data != '') {
          this.newPassword = json.data
          this.showMessage('密码重置成功', 'success')
        } else {
          this.showMessage('密码重置失败', 'error')
        }
        this.resetLoading = false
      })
    },
    copyToClipboard(text) {
      navigator.clipboard.writeText(text).then(
        () => {
          this.showMessage('密码已复制到剪贴板', 'success')
        },
        () => {
          this.showMessage('复制失败，请手动复制', 'error')
        }
      )
    },
    openAddUserDialog() {
      if (!this.canManageUsers) {
        this.showMessage('你没有新增用户的权限', 'warning')
        return
      }
      this.initNewUserDates()
      this.addUserDialog = true
    },
    initNewUserDates() {
      this.newUser = {
        mail: '',
        phone: '',
        username: '',
        password: '',
        roleCode: 'ROLE_USER',
        expireDate: null,
      }
    },
    addUser() {
      // 验证表单
      if (!this.newUser.mail || !this.newUser.username || !this.newUser.password) {
        this.showMessage('请填写必填信息', 'error')
        return
      }

      if (!/^.+@.+\..+$/.test(this.newUser.mail)) {
        this.showMessage('邮箱格式错误', 'error')
        return
      }

      if (this.newUser.password.length < 6) {
        this.showMessage('密码长度不能小于6个字符', 'error')
        return
      }

      if (this.newUser.phone && !/^[1][3-9][0-9]{9}$/.test(this.newUser.phone)) {
        this.showMessage('手机号码格式错误', 'error')
        return
      }

      let expireTime = null
      if (this.newUser.roleCode && this.newUser.roleCode !== 'ROLE_USER' && this.newUser.expireDate) {
        const end = new Date(this.newUser.expireDate)
        end.setHours(23, 59, 59, 999)
        expireTime = end.getTime()
        if (expireTime <= Date.now()) {
          this.showMessage('角色到期时间必须晚于当前时间', 'error')
          return
        }
      }

      // 构建请求数据
      const userData = {
        mail: this.newUser.mail,
        phone: this.newUser.phone || '',
        username: this.newUser.username,
        password: this.newUser.password,
        roleCode: this.newUser.roleCode,
        expireTime,
      }

      //this.addUserLoading = true

      this.httpPost('/admin/user/add', userData, (json) => {
        if (json.status == 200) {
          this.showMessage('用户创建成功', 'success')
          this.fetchUsers() // 刷新列表
          this.addUserDialog = false
        } else {
          this.showMessage(json.message, 'error')
        }
      })
    },
  },
}
</script>

<style>
.v-data-table {
  border-radius: 8px;
  overflow: hidden;
}

.v-data-table-header th {
  font-weight: bold !important;
  background-color: #f5f5f5 !important;
}

.v-avatar img {
  object-fit: cover;
}

.date-pickers-container {
  padding: 16px;
  background-color: #f5f5f5;
  border-radius: 8px;
}

.role-assignment-list {
  max-height: 360px;
  overflow-y: auto;
}

.role-assignment-item {
  border-bottom: 1px solid #eeeeee;
}

.role-assignment-item:last-child {
  border-bottom: none;
}

.password-display {
  background-color: #f8f9fa;
}

.password-text {
  font-family: monospace;
  letter-spacing: 1px;
}
</style>