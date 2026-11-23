<template>
  <nav
    :class="{
      collapsed: collapsible && !expanded && !embedded,
      'has-tabs': businessTabs.length,
      'is-animating': animate,
      'in-seam': embedded
    }"
    class="portal-taskbar"
    :aria-label="expanded ? '门户应用任务栏' : '展开门户应用任务栏'"
    @click.stop
  >
    <button
      v-if="collapsible && !expanded"
      class="taskbar-indicator"
      type="button"
      aria-label="展开底部导航栏"
      @click="$emit('expand')"
    >
      <span />
    </button>

    <div class="taskbar-content" :aria-hidden="collapsible && !expanded">
      <button
        class="fixed-entry home-entry"
        :class="{ active: isHome }"
        type="button"
        :tabindex="tabIndex"
        @click="goHome"
      >
        <span>首页</span>
      </button>

      <button class="all-apps" type="button" :tabindex="tabIndex" @click="$emit('all-apps')">
        <span>全部应用</span>
      </button>

      <span v-if="businessTabs.length" class="taskbar-divider" />

      <!-- 新打开的菜单排在「全部应用」之后，不插在首页和全部应用中间 -->
      <div v-if="businessTabs.length" ref="tabScroller" class="business-tabs" aria-label="已打开应用">
        <div
          v-for="tab in businessTabs"
          :key="tabKey(tab)"
          :class="{ active: isActive(tab) }"
          class="business-tab"
        >
          <button
            type="button"
            class="business-tab-main"
            :tabindex="tabIndex"
            :title="tab.title"
            @click="activateTab(tab)"
          >
            <span>{{ tab.title }}</span>
          </button>
          <button
            type="button"
            class="close-tab"
            :tabindex="tabIndex"
            :aria-label="'关闭' + tab.title"
            @click.stop.prevent="closeTab(tab)"
          >
            <i class="el-icon-close" />
          </button>
        </div>
      </div>

      <button
        v-if="collapsible && expanded"
        class="fold-dock"
        type="button"
        :tabindex="tabIndex"
        aria-label="折叠底部导航栏"
        title="折叠底部导航栏"
        @click="$emit('collapse')"
      >
        <i class="el-icon-arrow-down" />
      </button>
    </div>
  </nav>
</template>

<script>
import {
  resolvePortalFrameRoute,
  isPortalSubSystemHomePath,
  resolvePortalMenuTitle,
  lookupPathLinkEntry,
  lookupPathLinkExact,
  portalTabKey,
  portalQueryBucket,
  portalTabsMatch,
  portalPathAliasKey,
  isPortalPathDescendant,
  buildPortalChildTabTitle
} from '@/utils/portalRoute'
import { syncPortalIframeView } from '@/utils/portalIframe'

export default {
  name: 'PortalDock',
  props: {
    expanded: {
      type: Boolean,
      default: true
    },
    collapsible: {
      type: Boolean,
      default: false
    },
    animate: {
      type: Boolean,
      default: false
    },
    embedded: {
      type: Boolean,
      default: false
    }
  },
  computed: {
    visitedViews() {
      return this.$store.state.tagsView.visitedViews
    },
    recentViewPaths() {
      return this.$store.state.tagsView.recentViewPaths
    },
    businessTabs() {
      const map = this.$store.state.portal.pathLinkMap
      const systems = this.$store.state.portal.systemList
      const currentSystem = this.$store.state.portal.currentSystem || 'main'
      return this.visitedViews
        .filter(view => {
          if (view.path === '/index' || view.path === '/') return false
          if (!view.name && !(view.meta && view.meta.link)) return false
          if (view.meta && view.meta.portalHome) return false
          if (isPortalSubSystemHomePath(view.path)) return false
          // 只展示当前系统页签：切走系统后不应再看到上一系统菜单
          // 例外：主系统菜单（工作台下的页面）在子系统模式下也能打开，应显示在 Dock
          const isPortal = /^\/portal\//.test(view.path || '')
          if (currentSystem === 'main') {
            if (isPortal) return false
          } else if (isPortal && !(
            view.path === `/portal/${currentSystem}`
            || String(view.path).startsWith(`/portal/${currentSystem}/`)
          )) {
            // 其它子系统的 portal 页签过滤掉；主系统路由（非 portal）放行
            return false
          }
          return true
        })
        .map(view => {
          // 只有门户壳才按 PortalFrame 还原标题，勿把主系统页签强行改写
          const isPortal = /^\/portal\//.test(view.path || '')
          const resolved = isPortal
            ? resolvePortalFrameRoute(
              { ...view, name: view.name || 'PortalFrame' },
              map,
              systems
            )
            : view
          const exactEntry = isPortal ? lookupPathLinkExact(view.path, map) : null
          const mapEntry = isPortal ? (exactEntry || lookupPathLinkEntry(view.path, map)) : null
          const isChild = isPortal && (
            !!(resolved.meta && resolved.meta.portalChild)
            || !!(view.meta && view.meta.portalChild)
            || portalQueryBucket(view) === 'child'
            || (!!mapEntry && !exactEntry)
          )
          const parentMenuTitle = (mapEntry && mapEntry.title) || (mapEntry && mapEntry.menuTitle)
          const storedChildTitle = resolvePortalMenuTitle(
            view.meta && view.meta.portalChildTitle,
            isChild && view.title !== parentMenuTitle ? view.title : '',
            isChild && resolved.meta && resolved.meta.portalChildTitle
          )
          const title = isChild
            ? (storedChildTitle || buildPortalChildTabTitle(parentMenuTitle, view, systems))
            : (resolvePortalMenuTitle(
              resolved.meta && resolved.meta.menuTitle,
              resolved.meta && resolved.meta.title,
              mapEntry && mapEntry.title,
              mapEntry && mapEntry.menuTitle,
              view.title,
              view.meta && view.meta.menuTitle,
              view.meta && view.meta.title
            ) || '业务页')
          if (!title || title === 'no-name') {
            return null
          }
          return {
            ...view,
            title,
            meta: {
              ...(view.meta || {}),
              ...((isPortal && resolved.meta) || {}),
              title,
              menuTitle: title,
              portalChild: isChild || !!(view.meta && view.meta.portalChild),
              portalChildTitle: isChild ? title : (view.meta && view.meta.portalChildTitle)
            }
          }
        })
        .filter(Boolean)
    },
    isHome() {
      return this.$route.path === '/index' || this.$route.path === '/'
    },
    tabIndex() {
      return this.collapsible && !this.expanded ? -1 : 0
    }
  },
  mounted() {
    this.observeTabScroller()
  },
  updated() {
    this.observeTabScroller()
  },
  beforeDestroy() {
    if (this._tabResize) {
      this._tabResize.disconnect()
      this._tabResize = null
      this._tabResizeEl = null
    }
  },
  watch: {
    '$route.fullPath': {
      immediate: true,
      handler() {
        this.registerCurrentRoute()
        // 只滚底栏自己的标签条，把当前菜单带进可视区。
        // 不用 scrollIntoView，否则会连带把页面容器往下撑一下。
        this.$nextTick(this.scrollActiveTabIntoView)
      }
    },
    expanded(isExpanded) {
      if (isExpanded) this.$nextTick(this.scrollActiveTabIntoView)
    }
  },
  methods: {
    registerCurrentRoute() {
      if (this.$store.state.portal.iframeSyncSuspended) return
      const route = this.$route
      if (!route.name || this.isHome) return
      if (isPortalSubSystemHomePath(route.path)) return
      syncPortalIframeView(this.$store, route)
      this.$store.dispatch('tagsView/touchVisitedView', route)
    },
    tabKey(tab) {
      return portalTabKey(tab) || tab.path
    },
    isActive(tab) {
      return portalTabsMatch(tab, this.$route)
    },
    activateTab(tab) {
      // 全部应用盖在内容上时，当前菜单地址没变，也要先收起它，否则点已打开的页签没反应
      this.$emit('activate-tab', tab)
      if (this.isActive(tab)) {
        return
      }
      this.$router.push(tab.fullPath || tab.path)
    },
    closeTab(tab) {
      // 路径别名/子路径也算当前页：否则 isActive=false 时只 delView 再 sync，页签会被加回来（叉不掉）
      const route = this.$route
      const closingCurrent = this.isActive(tab)
        || portalTabsMatch(tab, route)
        || portalPathAliasKey(tab.path) === portalPathAliasKey(route.path)
        || isPortalPathDescendant(route.path, tab.path)
      this.$store.dispatch('portal/closePortalTab', {
        tab,
        active: closingCurrent
      }).catch(() => {})
    },
    goHome() {
      // 与顶栏一致：走 navigateToPortalHome（会发 portal-explicit-home 关抽屉）
      this.$store.dispatch('portal/navigateToPortalHome').catch(err => {
        this.$message.error(typeof err === 'string' ? err : (err.message || '返回首页失败'))
      })
    },
    observeTabScroller() {
      const scroller = this.$refs.tabScroller
      if (!window.ResizeObserver || !scroller || scroller === this._tabResizeEl) return
      if (this._tabResize) this._tabResize.disconnect()
      this._tabResize = new ResizeObserver(() => this.scrollActiveTabIntoView())
      this._tabResize.observe(scroller)
      this._tabResizeEl = scroller
    },
    scrollActiveTabIntoView() {
      // 底栏默认收起时，菜单名在隐藏层里。对它们 scrollIntoView 会把整条任务栏撑开再缩回
      if (this.collapsible && !this.expanded) {
        return
      }
      const scroller = this.$refs.tabScroller
      if (!scroller) return
      const activeTab = scroller.querySelector('.business-tab.active')
      if (!activeTab) return
      const scrollerRect = scroller.getBoundingClientRect()
      const tabRect = activeTab.getBoundingClientRect()
      if (tabRect.left < scrollerRect.left) {
        scroller.scrollLeft -= scrollerRect.left - tabRect.left
      } else if (tabRect.right > scrollerRect.right) {
        scroller.scrollLeft += tabRect.right - scrollerRect.right
      }
    }
  }
}
</script>

<style lang="scss" scoped>
$primary: #087ce5;

.portal-taskbar {
  position: fixed;
  bottom: 4px;
  left: 50%;
  z-index: 30;
  display: grid;
  width: max-content;
  max-width: calc(100% - 40px);
  height: 40px;
  padding: 4px 6px;
  box-sizing: border-box;
  place-items: center;
  border-radius: 12px;
  background: rgba(255, 255, 255, .97);
  box-shadow: 0 8px 18px rgba(36, 76, 111, .16);
  transform: translateX(-50%);
}

.portal-taskbar.is-animating {
  transition:
    width .26s cubic-bezier(.16, 1, .3, 1),
    height .26s cubic-bezier(.16, 1, .3, 1),
    padding .26s cubic-bezier(.16, 1, .3, 1),
    border-radius .26s cubic-bezier(.16, 1, .3, 1),
    box-shadow .22s ease;
}

.portal-taskbar.collapsed {
  width: 152px;
  height: 18px;
  padding: 0;
  overflow: hidden;
  border-radius: 10px 10px 0 0;
  box-shadow: 0 4px 12px rgba(36, 76, 111, .16);
}

.portal-taskbar.collapsed.has-tabs {
  width: 152px;
}

.taskbar-content {
  display: flex;
  width: max-content;
  max-width: 100%;
  min-width: 0;
  height: 32px;
  align-items: center;
  opacity: 1;
  transition: opacity .14s ease .08s;
}
.taskbar-content > * + * {
  margin-left: 7px;
}

.portal-taskbar.collapsed .taskbar-content {
  position: absolute;
  opacity: 0;
  pointer-events: none;
  transition-delay: 0s;
}

/* 路由驱动的瞬时收起不做内容淡出：dock 已经瞬间变矮，内容再淡出 0.14s
   会在切页时留下一下残影/闪烁 */
.portal-taskbar:not(.is-animating) .taskbar-content {
  transition: none;
}

.portal-taskbar button {
  border: 0;
  color: #536a83;
  background: transparent;
  font: inherit;
  cursor: pointer;
}

.fixed-entry,
.all-apps,
.fold-dock {
  display: flex;
  flex: 0 0 auto;
  width: auto;
  height: 32px;
  padding: 0 12px;
  align-items: center;
  justify-content: center;
  border-radius: 8px;
  flex-direction: row;
}

.fixed-entry:hover,
.fold-dock:hover {
  outline: none;
  background: #edf5fc;
}
.fixed-entry:focus,
.fold-dock:focus {
  outline: none;
  background: #edf5fc;
}

.fixed-entry.active {
  color: #fff;
  background: $primary;
}

.fixed-entry span,
.all-apps span {
  margin: 0;
  font-size: 13px;
  font-weight: 600;
  line-height: 32px;
  white-space: nowrap;
}

.business-tabs {
  display: flex;
  width: max-content;
  max-width: min(720px, calc(100vw - 280px));
  min-width: 0;
  height: 32px;
  padding: 0;
  overflow-x: auto;
  overflow-y: hidden;
  align-items: center;
  flex: 0 1 auto;
  scrollbar-width: none;
}
.business-tabs > * + * {
  margin-left: 7px;
}

.business-tabs::-webkit-scrollbar { width: 0; height: 0; display: none; }
/* Chrome 82 不认识 :focus-visible，写进同一组会把整条规则丢掉，焦点黑框就去不掉 */
.portal-taskbar button,
.portal-taskbar button:focus,
.portal-taskbar button:active,
.business-tab-main,
.business-tab-main:focus,
.close-tab,
.close-tab:focus {
  outline: none !important;
  box-shadow: none;
}

.business-tab {
  position: relative;
  display: flex;
  flex: 0 0 auto;
  width: auto;
  max-width: 160px;
  height: 32px;
  padding: 0 4px 0 10px;
  align-items: center;
  justify-content: center;
  border-radius: 8px;
  color: #536a83;
  background: transparent;
  transition: color .18s ease, background .18s ease;
}

.business-tab-main {
  display: flex;
  width: auto;
  min-width: 0;
  height: 100%;
  padding: 0;
  align-items: center;
  justify-content: center;
  border: 0;
  border-radius: 8px;
  color: inherit !important;
  background: transparent !important;
  flex-direction: row;
  cursor: pointer;
  font: inherit;
}

.business-tab:hover,
.business-tab:focus-within {
  outline: none;
  color: #075eb5;
  background: #edf5fc !important;
}

.business-tab-main:active { transform: scale(.98); }

.business-tab.active {
  color: #fff !important;
  background: $primary !important;
}

.business-tab.active .business-tab-main {
  color: #fff !important;
}

.business-tab-main > span {
  max-width: 120px;
  margin: 0;
  overflow: hidden;
  color: inherit;
  font-size: 13px;
  font-weight: 600;
  line-height: 32px;
  text-align: center;
  white-space: nowrap;
  text-overflow: ellipsis;
}

.close-tab {
  position: static;
  z-index: 2;
  display: grid;
  flex: 0 0 16px;
  width: 16px;
  height: 16px;
  margin-left: 2px;
  padding: 0;
  place-items: center;
  border: 0;
  border-radius: 50%;
  color: #61778e;
  background: transparent;
  font-size: 12px;
  cursor: pointer;
  opacity: .72;
  transition: opacity .16s ease, color .16s ease, background .16s ease;
}
.close-tab i {
  font-size: 12px;
  pointer-events: none;
}

.business-tab:hover .close-tab,
.business-tab.active .close-tab { opacity: 1; }
.business-tab:focus .close-tab { opacity: 1; }
.business-tab.active .close-tab { color: #fff; background: transparent; }
.close-tab:hover {
  color: #fff;
  background: #e5484d;
}

.all-apps {
  color: #fff;
  background: #17263a;
}
.all-apps:hover,
.all-apps:focus {
  color: #fff;
  background: #243447;
}

.fold-dock {
  flex: 0 0 28px;
  width: 28px;
  padding: 0;
  color: #5d6f83;
}
.fold-dock i {
  font-size: 14px;
}
.fold-dock:hover,
.fold-dock:focus {
  color: $primary;
}

.taskbar-divider {
  width: 1px;
  height: 16px;
  margin: 0 2px !important;
  background: #d9e4ed;
}

.taskbar-indicator {
  position: absolute;
  top: 0;
  right: 0;
  bottom: 0;
  left: 0;
  display: grid;
  width: 100%;
  height: 100%;
  padding: 0;
  place-items: center;
  border-radius: inherit;
}

.taskbar-indicator:hover {
  outline: none;
  background: rgba(255, 255, 255, .72);
}
.taskbar-indicator:focus {
  outline: none;
  background: rgba(255, 255, 255, .72);
}

.taskbar-indicator span {
  width: 92px;
  height: 5px;
  border-radius: 3px;
  background: #61758b;
  transition: width .18s ease, background .18s ease;
}

.taskbar-indicator:hover span {
  width: 104px;
  background: $primary;
}
.taskbar-indicator:focus span {
  width: 104px;
  background: $primary;
}

@media (max-width: 720px) {
  .portal-taskbar:not(.collapsed) {
    bottom: 4px;
    width: calc(100% - 16px);
  }

  .portal-taskbar.collapsed,
  .portal-taskbar.collapsed.has-tabs {
    bottom: 4px;
    width: 136px;
  }

  .business-tabs {
    max-width: calc(100vw - 220px);
  }
}

@media (prefers-reduced-motion: reduce) {
  *,
  *::before,
  *::after {
    scroll-behavior: auto !important;
    transition-duration: .01ms !important;
  }
}

/* 旧 Chromium（<90）：dock 展开是 width/height/padding 布局动画，每帧全页 layout，
   82 上卡顿明显；降级为瞬时展开。子元素 hover 之类的着色过渡不受影响 */
:root.legacy-anim .portal-taskbar {
  transition: none !important;
}

/* 放在顶栏和内容之间，白底与顶栏同一套 */
.portal-taskbar.in-seam {
  position: relative;
  bottom: auto;
  left: auto;
  z-index: auto;
  display: flex;
  width: 100%;
  max-width: none;
  height: 36px;
  padding: 2px 8px;
  transform: none;
  place-items: stretch;
  border-radius: 10px;
  background: rgba(255, 255, 255, .95);
  box-shadow: 0 6px 16px rgba(45, 91, 130, .08);
}

.portal-taskbar.in-seam .taskbar-content {
  width: 100%;
  max-width: 100%;
  height: 32px;
}

.portal-taskbar.in-seam .business-tabs {
  flex: 1 1 auto;
  width: 0;
  min-width: 0;
  max-width: none;
  height: 32px;
}

/* 三类入口分成三种样子：首页浅蓝、全部应用深色、已打开菜单带边框，当前页实心蓝 */
.portal-taskbar.in-seam .fixed-entry,
.portal-taskbar.in-seam .all-apps,
.portal-taskbar.in-seam .business-tab {
  height: 28px;
  border-radius: 7px;
}

.portal-taskbar.in-seam .fixed-entry:not(.active) {
  color: #075eb5;
  background: #e7f3fc;
  box-shadow: inset 0 0 0 1px #9ecaf0;
}

.portal-taskbar.in-seam .fixed-entry:not(.active):hover,
.portal-taskbar.in-seam .fixed-entry:not(.active):focus {
  background: #d7ebfa;
}

.portal-taskbar.in-seam .fixed-entry span,
.portal-taskbar.in-seam .all-apps span,
.portal-taskbar.in-seam .business-tab-main > span {
  line-height: 28px;
}

.portal-taskbar.in-seam .all-apps {
  color: #fff;
  background: #10233e;
  box-shadow: none;
}

.portal-taskbar.in-seam .business-tab {
  color: #1d3b58;
  background: #f5f9fc !important;
  box-shadow: inset 0 0 0 1px #c5d8ea;
}

.portal-taskbar.in-seam .business-tab:hover,
.portal-taskbar.in-seam .business-tab:focus-within {
  color: #075eb5;
  background: #e7f3fc !important;
  box-shadow: inset 0 0 0 1px #9ecaf0;
}

.portal-taskbar.in-seam .business-tab.active {
  color: #fff !important;
  background: #087ce5 !important;
  box-shadow: none;
}

.portal-taskbar.in-seam .taskbar-divider {
  height: 18px;
  background: #b7cbe0;
}
</style>
