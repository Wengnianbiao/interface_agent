import { useEffect, useState } from 'react'
import { useQuery, useQueryClient } from '@tanstack/react-query'
import { Helmet } from 'react-helmet'
import { useSearchParams } from 'react-router-dom'
import { Alert, Button, LinearProgress, Paper, TextField, useTheme } from '@mui/material'
import { ArrowClockwiseIcon, GitBranchIcon, StackIcon } from '@phosphor-icons/react'
import {
  Area, AreaChart, CartesianGrid, ResponsiveContainer, Tooltip, XAxis, YAxis,
} from 'recharts'
import { getStatisticsOverview } from '@/api/executionStatistics'
import { listWorkflowDefinitions } from '@/api/workflowDefinition'
import { SectionHeader } from '@/components/layout/SectionHeader'
import { SectionContainer } from '@/components/layout/SectionContainer'
import type { StatisticsGranularity, StatisticsMetrics, StatisticsOverviewParams, StatisticsTrendPoint } from '@/types/executionStatistics'
import {
  localDateTime, statisticsCount as count, statisticsDistribution, statisticsDuration, statisticsRate, statisticsSelection, type TimePreset,
} from './statisticsState'
import { ExecutionBreakdown, STATISTICS_GROUPS_KEY } from './ExecutionBreakdown'
import styles from './ExecutionStatisticsPage.module.css'

const GRANULARITY_LABELS = { hour: '小时', day: '天', month: '月' }
const TIME_PRESETS: { value: TimePreset; label: string }[] = [
  { value: 'today', label: '今天' },
  { value: 'yesterday', label: '昨天' },
  { value: 'last7Days', label: '最近 7 天' },
  { value: 'custom', label: '自定义' },
]
const TREND_SERIES = [
  { key: 'workflowCount', label: '工作流', color: 'var(--iflow-color-primary)' },
  { key: 'taskCount', label: '任务', color: 'var(--statistics-task)' },
] as const

export function ExecutionStatisticsPage() {
  const [url, setUrl] = useSearchParams()
  const { preset, range, validRange, workflowRoute } = statisticsSelection(url)
  const filters = { ...range, workflowRoute }
  const params: StatisticsOverviewParams = {
    ...filters, timeZone: Intl.DateTimeFormat().resolvedOptions().timeZone,
  }
  const queryClient = useQueryClient()
  const [workflowDraft, setWorkflowDraft] = useState(workflowRoute ?? '')
  const [startDraft, setStartDraft] = useState(localDateTime(range.startTime))
  const [endDraft, setEndDraft] = useState(localDateTime(range.endTime))
  const definitions = useQuery({ queryKey: ['statistics-workflow-options'], queryFn: listWorkflowDefinitions })
  const query = useQuery({
    queryKey: ['statistics-overview', params],
    queryFn: ({ signal }) => getStatisticsOverview(params, signal),
    enabled: validRange, retry: false,
  })
  const data = validRange && !query.isError ? query.data : undefined
  const runtime = data?.runtime
  const pending = validRange && query.isPending
  const unavailable = pending ? '正在加载统计…' : '统计暂不可用'

  useEffect(() => { setWorkflowDraft(workflowRoute ?? '') }, [workflowRoute])
  useEffect(() => {
    setStartDraft(localDateTime(range.startTime))
    setEndDraft(localDateTime(range.endTime))
  }, [range.startTime, range.endTime])

  const refreshStatistics = () => {
    if (!validRange) return
    void query.refetch()
    void queryClient.refetchQueries({ queryKey: [STATISTICS_GROUPS_KEY, filters], type: 'active' })
  }
  const update = (changes: Record<string, string>) => {
    const next = new URLSearchParams()
    for (const key of ['range', 'startTime', 'endTime', 'workflowRoute']) {
      const value = changes[key] ?? url.get(key)
      if (value) next.set(key, value)
    }
    if (next.toString() === url.toString()) refreshStatistics()
    else setUrl(next)
  }
  const changePreset = (value: TimePreset) => {
    if (value === preset) return
    update(value === 'custom'
      ? { range: value, startTime: String(range.startTime), endTime: String(range.endTime) }
      : { range: value, startTime: '', endTime: '' })
  }
  const applyFilters = () => {
    const changes: Record<string, string> = { workflowRoute: workflowDraft.trim() }
    if (preset === 'custom') {
      changes.startTime = String(new Date(startDraft).getTime())
      changes.endTime = String(new Date(endDraft).getTime() + 59_999)
    }
    update(changes)
  }
  const refresh = () => {
    refreshStatistics()
    void definitions.refetch()
  }

  return <>
    <Helmet><title>调度看板</title></Helmet>
    <SectionContainer header={<SectionHeader title="调度看板" actions={
      <Button variant="outlined" startIcon={<ArrowClockwiseIcon size={16} aria-hidden />} disabled={query.isFetching || !validRange}
        onClick={refresh}>刷新</Button>
    } />}>
      <div className={styles.dashboard} aria-busy={query.isFetching}>
        <Paper variant="outlined" className={`${styles.panel} ${styles.filterPanel}`}>
          <form aria-label="统计筛选" className={styles.filters} onSubmit={(event) => { event.preventDefault(); applyFilters() }}>
            <div className={styles.periods} role="group" aria-label="时间范围">
              {TIME_PRESETS.map(({ value, label }) => <button key={value} type="button"
                aria-pressed={preset === value} onClick={() => changePreset(value)}>{label}</button>)}
            </div>
            <TextField label="工作流" placeholder="全部工作流" size="small" value={workflowDraft}
              className={styles.workflowFilter} onChange={(event) => setWorkflowDraft(event.target.value)}
              slotProps={{ inputLabel: { shrink: true }, htmlInput: { list: 'statistics-workflows' } }} />
            <datalist id="statistics-workflows">{definitions.data?.map((def) =>
              <option key={def.route} value={def.route}>{def.name}</option>)}</datalist>
            {preset === 'custom' && <div className={styles.dates}>
              <TextField label="开始时间" type="datetime-local" size="small" value={startDraft}
                onChange={(event) => setStartDraft(event.target.value)} slotProps={{ inputLabel: { shrink: true } }} required />
              <TextField label="结束时间" type="datetime-local" size="small" value={endDraft}
                onChange={(event) => setEndDraft(event.target.value)} slotProps={{ inputLabel: { shrink: true } }} required />
            </div>}
            <Button className={styles.applyButton} variant="contained" type="submit">查询</Button>
          </form>
          {query.isFetching && <LinearProgress className={styles.progress} aria-label="加载统计" />}
        </Paper>
        {!validRange && <Alert severity="error">请选择有效的统计时间范围，结束时间不能早于开始时间。</Alert>}
        {query.isError && validRange && <Alert severity="error">{query.error.message}</Alert>}
        {definitions.isError && <Alert severity="warning">工作流选项加载失败，可直接输入工作流 route 查询。</Alert>}
        <div className={styles.runtime}>
          <RuntimeMetrics title="工作流运行" metrics={runtime?.workflows} />
          <RuntimeMetrics title="任务运行" metrics={runtime?.tasks} task />
        </div>
        <ExecutionBreakdown filters={filters} validRange={validRange} />
        <div className={styles.analysis}>
          <ExecutionTrend points={runtime?.trend} granularity={runtime?.granularity} unavailable={unavailable} />
          <Paper component="section" variant="outlined" className={styles.panel}>
            <div className={styles.panelHeading}>
              <div>
                <h2>状态分布</h2>
                <p className={styles.hint}>占各自执行总次数的比例</p>
              </div>
            </div>
            <div className={styles.distributions}>
              <StatusDistribution label="工作流" metrics={runtime?.workflows} unavailable={unavailable} />
              <StatusDistribution label="任务" metrics={runtime?.tasks} unavailable={unavailable} />
            </div>
          </Paper>
        </div>
        <Paper component="section" variant="outlined" className={`${styles.panel} ${styles.configuration}`} aria-label="全局配置">
          <h2>全局配置</h2>
          <div className={styles.configurationMetric} title="当前已配置工作流，按 route 计数">
            <div className={styles.cardLabel}>工作流总数</div><div className={styles.configurationValue}>{count(data?.workflowCount)}</div>
          </div>
          <div className={styles.configurationMetric} title="各工作流当前使用版本，包含分支、循环体和控制节点">
            <div className={styles.cardLabel}>任务节点总数</div><div className={styles.configurationValue}>{count(data?.taskCount)}</div>
          </div>
        </Paper>
        <p className={styles.hint}>按执行开始时间筛选，各版本合并统计。成功率以已结束实例为分母。平均耗时含执行与等待，仅计入时间有效的已结束实例。</p>
      </div>
    </SectionContainer>
  </>
}

function RuntimeMetrics({ title, metrics, task = false }: { title: string; metrics?: StatisticsMetrics; task?: boolean }) {
  return <Paper component="section" variant="outlined" className={`${styles.panel} ${styles.runtimePanel} ${task ? styles.task : ''}`} aria-label={title}>
    <div className={styles.runtimeHeading}>
      <span className={styles.runtimeIcon}>{task ? <StackIcon size={18} aria-hidden /> : <GitBranchIcon size={18} aria-hidden />}</span>
      <h2>{title}</h2>
    </div>
    <div className={styles.metrics}>
      <div title={task ? '每次重试、循环尝试分别计数' : '每个工作流实例计一次'}>
        <div className={styles.cardLabel}>执行次数</div><div className={styles.cardValue}>{count(metrics?.totalCount)}</div>
      </div>
      <div>
        <div className={styles.cardLabel}>成功率</div><div className={styles.cardValue}>{statisticsRate(metrics?.successRate)}</div>
      </div>
    </div>
    <div className={styles.metricFooter}>
      <div title={metrics ? `有效终态样本 ${count(metrics.durationCount)}` : undefined}>
        <div className={styles.cardLabel}>平均耗时</div><div className={styles.secondaryValue}>{statisticsDuration(metrics?.avgDurationMs)}</div>
      </div>
      <div>
        <div className={styles.cardLabel}>未结束</div><div className={styles.secondaryValue}>{count(metrics?.runningCount)}</div>
      </div>
    </div>
  </Paper>
}

function ExecutionTrend({ points, granularity, unavailable }: {
  points?: StatisticsTrendPoint[]; granularity?: StatisticsGranularity; unavailable: string
}) {
  const theme = useTheme()
  const [series, setSeries] = useState<'all' | typeof TREND_SERIES[number]['key']>('all')
  const hasActivity = points?.some((point) => point.workflowCount > 0 || point.taskCount > 0)
  const firstPoint = points?.[0]
  const lastPoint = points?.[points.length - 1]
  const spansYears = firstPoint && lastPoint && new Date(firstPoint.startTime).getFullYear() !== new Date(lastPoint.startTime).getFullYear()
  const axisLabel = (value: number) => new Date(value).toLocaleString('zh-CN', granularity === 'hour'
    ? { hour: '2-digit', minute: '2-digit' }
    : granularity === 'day' ? { month: 'numeric', day: 'numeric' } : { month: 'short', ...(spansYears && { year: 'numeric' }) })
  const tooltipLabel = (value: number) => new Date(value).toLocaleString('zh-CN', granularity === 'month'
    ? { year: 'numeric', month: 'long' }
    : { year: 'numeric', month: 'numeric', day: 'numeric', ...(granularity === 'hour' && { hour: '2-digit', minute: '2-digit' }) })
  return <Paper component="section" variant="outlined" className={`${styles.panel} ${styles.trendPanel}`}>
    <div className={styles.panelHeading}>
      <div>
        <h2>执行次数趋势</h2>
        {granularity && <p className={styles.hint}>按{GRANULARITY_LABELS[granularity]}汇总</p>}
      </div>
      {hasActivity && <div className={styles.series} role="group" aria-label="趋势数据系列">
        <button type="button" aria-pressed={series === 'all'} onClick={() => setSeries('all')}>全部</button>
        {TREND_SERIES.map(({ key, label, color }) => <button key={key} type="button"
          aria-pressed={series === key} onClick={() => setSeries(key)}><i style={{ backgroundColor: color }} />{label}</button>)}
      </div>}
    </div>
    {hasActivity ? <div className={styles.trend}>
      <ResponsiveContainer width="100%" height={248}>
        <AreaChart accessibilityLayer data={points} title="执行次数趋势" margin={{ left: 0, right: 20, top: 12, bottom: 0 }}>
          <CartesianGrid stroke="var(--statistics-border)" vertical={false} />
          <XAxis dataKey="startTime" tickFormatter={axisLabel} axisLine={false} tickLine={false}
            tick={{ fontSize: 11, fill: 'var(--iflow-color-text-muted)' }} tickMargin={10} minTickGap={20} padding={{ left: 8, right: 8 }} />
          <YAxis allowDecimals={false} axisLine={false} tickLine={false} tickFormatter={count}
            tick={{ fontSize: 11, fill: 'var(--iflow-color-text-muted)' }} tickMargin={8} width={56} />
          <Tooltip labelFormatter={tooltipLabel} formatter={(value) => count(Number(value))}
            cursor={{ stroke: theme.palette.divider, strokeDasharray: '4 3' }}
            contentStyle={{ backgroundColor: theme.palette.background.paper, borderColor: theme.palette.divider, borderRadius: 8 }} />
          {TREND_SERIES.map(({ key, label, color }) => <Area key={key} dataKey={key} name={label}
            type="linear" stroke={color} fill={color} fillOpacity={0.1} strokeWidth={2} activeDot={{ r: 4 }}
            hide={series !== 'all' && series !== key} dot={points?.length === 1} isAnimationActive={false} />)}
        </AreaChart>
      </ResponsiveContainer>
    </div> : <div className={`${styles.placeholder} ${styles.trendPlaceholder}`}>{points ? '所选范围内暂无执行趋势' : unavailable}</div>}
  </Paper>
}

function StatusDistribution({ label, metrics, unavailable }: { label: string; metrics?: StatisticsMetrics; unavailable: string }) {
  const colors = ['var(--statistics-success)', 'var(--iflow-color-danger)', 'var(--statistics-running)']
  const totalCount = metrics?.totalCount ?? 0
  const segments = metrics && totalCount > 0 ? statisticsDistribution(metrics) : []
  return <div className={styles.distribution}>
    <h3>{label}</h3>
    {segments.length ? <>
      <div className={styles.statusBar} role="img" aria-label={`${label}状态分布：${segments.map((item) => `${item.name} ${count(item.value)}`).join('，')}`}>
        {segments.map((item, index) => item.value > 0 && <span key={item.name}
          style={{ flexGrow: item.value, backgroundColor: colors[index] }} />)}
      </div>
      <ul className={styles.statusLegend}>
        {segments.map((item, index) => <li key={item.name}>
          <span className={styles.legendLabel}><i style={{ backgroundColor: colors[index] }} />{item.name}</span>
          <div className={styles.statusValue}><strong>{count(item.value)}</strong><span>{statisticsRate(item.value / totalCount)}</span></div>
        </li>)}
      </ul>
    </> : <div className={`${styles.placeholder} ${styles.statusPlaceholder}`}>{metrics ? '暂无执行数据' : unavailable}</div>}
  </div>
}
