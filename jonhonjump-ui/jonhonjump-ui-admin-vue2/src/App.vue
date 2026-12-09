<template>
  <div id="app">
    <router-view />
    <session-lock
      :visible="sessionLocked"
      :idle-minutes="sessionIdleMinutes"
      @relogin="handleRelogin"
    />
    <theme-picker />
  </div>
</template>

<script>
import ThemePicker from "@/components/ThemePicker";
import SessionLock from "@/components/SessionLock";
import { getAccessToken, markLogoutInProgress } from "@/utils/auth";
import { initSessionGuard, destroySessionGuard, pauseSessionGuard } from "@/utils/sessionGuard";
import { loadSessionIdleTimeoutConfig, getSessionIdleTimeoutMinutes } from "@/utils/sessionIdleConfig";
import { redirectToLogin } from "@/utils/switchUser";
import { broadcastForceLoginHome } from "@/utils/portalLogoutBroadcast";
import { declareBusinessTakeover, isBusinessPortalRoute } from "@/utils/portalBusinessTabGuard";

export default {
  name: "App",
  components: { ThemePicker, SessionLock },
  data() {
    return {
      sessionLocked: false,
      sessionIdleMinutes: 60
    }
  },
  watch: {
    // 数组形式：两个职责互不干扰。
    // 1) immediate 宣告：进入子系统业务页即宣告接管共享身份（含刷新/直链落地），
    //    其它页签若也开着业务页会被提示并自动关闭（见 portalBusinessTabGuard）。
    // 2) 原有锁屏计时同步：保持非 immediate（mounted 首跑），路由任何变化照旧触发。
    '$route': [
      {
        immediate: true,
        handler(to) {
          if (isBusinessPortalRoute(to && to.path)) {
            declareBusinessTakeover((to.meta && to.meta.menuTitle) || (to.meta && to.meta.title) || '');
          }
        }
      },
      {
        handler() {
          this.syncSessionGuard();
        }
      }
    ],
    sessionLocked(locked) {
      if (locked) {
        pauseSessionGuard()
      } else {
        this.syncSessionGuard()
      }
    }
  },
  mounted() {
    this.syncSessionGuard()
  },
  beforeDestroy() {
    destroySessionGuard()
  },
  methods: {
    syncSessionGuard() {
      destroySessionGuard()
      this.sessionLocked = false
      if ((this.$route.meta && this.$route.meta.publicPage) || !getAccessToken()) {
        return
      }
      // 并行加载空闲锁屏时长（来自参数配置，非写死）
      loadSessionIdleTimeoutConfig(true).then(timeoutMs => {
        // 配置请求返回前可能已经切换到公共页面。
        if ((this.$route.meta && this.$route.meta.publicPage) || !getAccessToken()) return
        this.sessionIdleMinutes = getSessionIdleTimeoutMinutes()
        if (timeoutMs <= 0) {
          return
        }
        initSessionGuard(() => {
          if (this.$route.meta && this.$route.meta.publicPage) return
          pauseSessionGuard()
          // 空闲锁屏=整机无人：踢掉所有标签页（含其它账号），安全优先。
          // 打静默标记：锁屏期间没人会去点「重新登录」确认框
          markLogoutInProgress()
          broadcastForceLoginHome()
          this.$store.dispatch('LogOut').finally(() => {
            this.sessionLocked = true
          })
        }, timeoutMs)
      })
    },
    handleRelogin() {
      destroySessionGuard()
      redirectToLogin('/index')
    }
  },
  metaInfo() {
    return {
      title: this.$route.meta && this.$route.meta.publicPage
        ? this.$route.meta.title
        : this.$store.state.settings.dynamicTitle && this.$store.state.settings.title,
      titleTemplate: title => {
        return title ? `${title} - ${process.env.VUE_APP_TITLE}` : process.env.VUE_APP_TITLE
      }
    }
  }
};
</script>
<style scoped>
#app .theme-picker {
  display: none;
}
</style>
