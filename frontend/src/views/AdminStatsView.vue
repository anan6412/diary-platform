<template>
  <div class="stats">
    <header class="stats__head">
      <div>
        <h1>运营看板</h1>
        <p class="stats__hint">全站存量与近 N 天新增趋势，数据来自后端实时聚合。</p>
      </div>
      <div class="stats__days">
        <button
          v-for="d in dayOptions"
          :key="d"
          type="button"
          :class="{ active: days === d }"
          @click="setDays(d)"
        >近 {{ d }} 天</button>
      </div>
    </header>

    <p v-if="loading" class="stats__state">加载中…</p>
    <p v-else-if="error" class="stats__state stats__state--error">{{ error }}</p>

    <template v-else>
      <section class="stats__cards">
        <div class="card">
          <span class="card__label">日记总数</span>
          <strong class="card__value">{{ data.diaryTotal }}</strong>
        </div>
        <div class="card">
          <span class="card__label">已发布</span>
          <strong class="card__value card__value--accent">{{ data.diaryPublished }}</strong>
        </div>
        <div class="card">
          <span class="card__label">待审核</span>
          <strong class="card__value">{{ data.diaryPending }}</strong>
        </div>
        <div class="card">
          <span class="card__label">草稿</span>
          <strong class="card__value">{{ data.diaryDraft }}</strong>
        </div>
        <div class="card">
          <span class="card__label">已驳回</span>
          <strong class="card__value">{{ data.diaryRejected }}</strong>
        </div>
        <div class="card">
          <span class="card__label">用户总数</span>
          <strong class="card__value">{{ data.userTotal }}</strong>
        </div>
        <div class="card">
          <span class="card__label">已禁用用户</span>
          <strong class="card__value">{{ data.userDisabled }}</strong>
        </div>
        <div class="card">
          <span class="card__label">举报总数</span>
          <strong class="card__value">{{ data.reportTotal }}</strong>
        </div>
        <div class="card">
          <span class="card__label">待处理举报</span>
          <strong class="card__value">{{ data.reportPending }}</strong>
        </div>
        <div class="card">
          <span class="card__label">已发布公告</span>
          <strong class="card__value">{{ data.announcementPublished }}</strong>
        </div>
      </section>

      <section class="stats__panel">
        <h2>日记新增趋势</h2>
        <div v-if="trend.length === 0" class="stats__empty">近 {{ days }} 天暂无数据</div>
        <svg v-else class="stats__chart" :viewBox="`0 0 ${W} ${H}`" role="img" aria-label="每日新增日记柱状图">
          <line
            v-for="line in gridLines"
            :key="line.y"
            :x1="PAD.l" :y1="line.y" :x2="W - PAD.r" :y2="line.y"
            class="stats__grid"
          />
          <text
            v-for="line in gridLines"
            :key="'lb' + line.y"
            :x="PAD.l - 8" :y="line.y + 4"
            class="stats__axis-label" text-anchor="end"
          >{{ line.value }}</text>

          <g v-for="bar in bars" :key="bar.date">
            <rect
              :x="bar.x" :y="bar.y" :width="bar.w" :height="bar.h"
              rx="3" class="stats__bar"
            >
              <title>{{ bar.date }}：{{ bar.count }} 篇</title>
            </rect>
            <text
              v-if="bar.showLabel"
              :x="bar.x + bar.w / 2" :y="H - 12"
              class="stats__axis-label" text-anchor="middle"
            >{{ bar.shortDate }}</text>
          </g>
        </svg>
      </section>
    </template>
  </div>
</template>

<script setup>
import { computed, onMounted, ref } from 'vue'
import { fetchStatsOverview } from '@/api/admin'

const dayOptions = [7, 14, 30]
const days = ref(7)
const data = ref(null)
// 初始即为加载中：data 首帧还是 null，若 loading 为 false 会走 v-else 分支读 data.diaryTotal 报错
const loading = ref(true)
const error = ref('')

// SVG 画布参数（不依赖任何图表库）
const W = 720
const H = 240
const PAD = { l: 36, r: 16, t: 16, b: 34 }

const trend = computed(() => data.value?.diaryTrend || [])

const bars = computed(() => {
  const list = trend.value
  const n = list.length
  if (!n) return []
  const max = Math.max(1, ...list.map((p) => Number(p.count) || 0))
  const plotW = W - PAD.l - PAD.r
  const plotH = H - PAD.t - PAD.b
  const slot = plotW / n
  const bw = Math.max(2, slot * 0.6)
  const labelEvery = Math.ceil(n / 8)

  return list.map((p, i) => {
    const count = Number(p.count) || 0
    const h = Math.round((count / max) * plotH)
    const date = String(p.date)
    return {
      date,
      shortDate: date.slice(5),
      count,
      x: PAD.l + i * slot + (slot - bw) / 2,
      y: PAD.t + plotH - h,
      w: bw,
      h,
      showLabel: i % labelEvery === 0 || i === n - 1
    }
  })
})

const gridLines = computed(() => {
  const list = trend.value
  const max = Math.max(1, ...list.map((p) => Number(p.count) || 0))
  const plotH = H - PAD.t - PAD.b
  return [0, 0.5, 1].map((ratio) => ({
    y: PAD.t + plotH * (1 - ratio),
    value: Math.round(max * ratio)
  }))
})

async function load() {
  loading.value = true
  error.value = ''
  try {
    data.value = await fetchStatsOverview(days.value)
  } catch (e) {
    error.value = e.message || '统计加载失败'
  } finally {
    loading.value = false
  }
}

function setDays(d) {
  if (days.value === d) return
  days.value = d
  load()
}

onMounted(load)
</script>

<style scoped>
.stats { max-width: 1100px; }
.stats__head { display: flex; align-items: flex-start; justify-content: space-between; gap: 20px; margin-bottom: 24px; }
.stats__head h1 { font-size: 20px; }
.stats__hint { margin-top: 6px; color: #999; font-size: 12px; }
.stats__days { display: flex; gap: 6px; }
.stats__days button { padding: 6px 12px; border: 1px solid #ddd; border-radius: 6px; color: #666; background: #fff; font-size: 12px; }
.stats__days button.active { color: #2c7a5b; border-color: #2c7a5b; background: #eef6f1; }
.stats__state { padding: 40px 0; color: #999; text-align: center; }
.stats__state--error { color: #c0392b; }
.stats__cards { display: grid; grid-template-columns: repeat(5, minmax(0, 1fr)); gap: 12px; margin-bottom: 28px; }
.card { display: flex; flex-direction: column; gap: 8px; padding: 16px; border: 1px solid #eee; border-radius: 10px; background: #fff; }
.card__label { color: #999; font-size: 12px; }
.card__value { color: #333; font-size: 24px; font-weight: 600; }
.card__value--accent { color: #2c7a5b; }
.stats__panel { padding: 24px; border: 1px solid #eee; border-radius: 10px; background: #fff; }
.stats__panel h2 { margin-bottom: 16px; font-size: 15px; }
.stats__empty { padding: 40px 0; color: #aaa; font-size: 13px; text-align: center; }
.stats__chart { width: 100%; height: auto; }
.stats__grid { stroke: #eee; stroke-width: 1; }
.stats__axis-label { fill: #aaa; font-size: 11px; }
.stats__bar { fill: #2c7a5b; }
.stats__bar:hover { fill: #1f5e45; }
@media (max-width: 900px) {
  .stats__cards { grid-template-columns: repeat(2, minmax(0, 1fr)); }
}
</style>
