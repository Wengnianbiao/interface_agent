import { useEffect, useState } from 'react'
import { useQuery } from '@tanstack/react-query'
import { Alert, Pagination, Paper } from '@mui/material'
import { CaretDownIcon } from '@phosphor-icons/react'
import { getStatisticsGroups } from '@/api/executionStatistics'
import type { StatisticsFilters, StatisticsGroup, StatisticsGroupSort } from '@/types/executionStatistics'
import { statisticsCount, statisticsDuration } from './statisticsState'
import styles from './ExecutionStatisticsPage.module.css'

export const STATISTICS_GROUPS_KEY = 'statistics-groups'

const PAGE_SIZE = 8
const GROUPS = [
  { value: 'workflows', label: '工作流' },
  { value: 'tasks', label: '任务' },
] as const
const COLUMNS = [
  { key: 'totalCount', label: '调用次数' },
  { key: 'avgDurationMs', label: '平均耗时' },
] as const

export function ExecutionBreakdown({ filters, validRange }: { filters: StatisticsFilters; validRange: boolean }) {
  const [group, setGroup] = useState<StatisticsGroup>('workflows')
  const [sort, setSort] = useState<StatisticsGroupSort>('totalCount')
  const [pagination, setPagination] = useState<{ filterKey: string; page: number }>()
  const filterKey = JSON.stringify([filters.startTime, filters.endTime, filters.workflowRoute])
  const page = pagination?.filterKey === filterKey ? pagination.page : 1
  const query = useQuery({
    queryKey: [STATISTICS_GROUPS_KEY, filters, group, sort, page],
    queryFn: ({ signal }) => getStatisticsGroups(group, { ...filters, sort, pageNum: page, pageSize: PAGE_SIZE }, signal),
    enabled: validRange, retry: false,
  })
  const data = validRange && !query.isError ? query.data : undefined
  const lastPage = data && Math.max(1, Math.ceil(data.total / PAGE_SIZE))
  useEffect(() => {
    if (lastPage !== undefined && page > lastPage) setPagination({ filterKey, page: lastPage })
  }, [filterKey, lastPage, page])

  const isTask = group === 'tasks'
  const groupLabel = isTask ? '任务' : '工作流'
  const maxCount = data?.rows.reduce((max, { metrics }) => Math.max(max, metrics.totalCount), 0) ?? 0
  const maxDuration = data?.rows.reduce((max, { metrics }) => Math.max(max, metrics.avgDurationMs ?? 0), 0) ?? 0
  const isLoading = validRange && (query.isPending || (lastPage !== undefined && page > lastPage))
  const emptyMessage = validRange ? `所选范围内暂无${groupLabel}调用` : '调用汇总暂不可用'

  return <Paper component="section" variant="outlined" className={styles.panel} aria-labelledby="statistics-groups-heading" aria-busy={query.isFetching}>
    <div className={styles.panelHeading}>
      <div>
        <h2 id="statistics-groups-heading">调用汇总</h2>
        {data && data.rows.length > 0 && <p className={styles.hint}>条形按当前页各指标的最大值缩放</p>}
      </div>
      <div className={styles.series} role="group" aria-label="汇总维度">
        {GROUPS.map(({ value, label }) => <button key={value} type="button" aria-pressed={group === value}
          onClick={() => {
            if (group === value) return
            setGroup(value)
            setPagination(undefined)
          }}>{label}</button>)}
      </div>
    </div>
    {data && data.rows.length > 0 ? <>
      <table className={styles.breakdownTable} aria-label={`${groupLabel}调用汇总图`}>
        <colgroup><col className={styles.breakdownNames} /><col /><col /></colgroup>
        <thead>
          <tr>
            <th scope="col">{isTask ? '任务节点' : '工作流'}</th>
            {COLUMNS.map(({ key, label }) => <th key={key} scope="col" aria-sort={sort === key ? 'descending' : undefined}>
              <button type="button" className={styles.breakdownSort} title={`按${label}从高到低排序`} onClick={() => {
                if (sort === key) return
                setSort(key)
                setPagination(undefined)
              }}>{label}<CaretDownIcon size={12} aria-hidden /></button>
            </th>)}
          </tr>
        </thead>
        <tbody>
          {data.rows.map(({ workflowRoute, workflowName, nodeRef, taskName, taskType, metrics }) => {
            const name = isTask ? taskName || nodeRef || taskType : workflowName || workflowRoute
            const identity = isTask
              ? [workflowRoute, nodeRef !== name ? nodeRef : null, taskType].filter(Boolean).join(' · ')
              : workflowRoute !== name ? workflowRoute : ''
            return <tr key={JSON.stringify([workflowRoute, nodeRef, taskType])}>
              <th scope="row">
                <div className={styles.breakdownName} title={name ?? undefined}>{name ?? '—'}</div>
                {identity && <div className={styles.breakdownIdentity} title={identity}>{identity}</div>}
              </th>
              <td><MetricBar value={metrics.totalCount} max={maxCount} /></td>
              <td><MetricBar value={metrics.avgDurationMs} max={maxDuration} duration
                title={`有效样本 ${statisticsCount(metrics.durationCount)} · 最短 ${statisticsDuration(metrics.minDurationMs)} · 最长 ${statisticsDuration(metrics.maxDurationMs)}`} /></td>
            </tr>
          })}
        </tbody>
      </table>
      <div className={styles.breakdownFooter}>
        <span>共 {statisticsCount(data.total)} 个{isTask ? '任务节点分组' : '工作流'}</span>
        {lastPage && lastPage > 1 && <Pagination size="small" color="primary" count={lastPage} page={page} siblingCount={0}
          aria-label={`${groupLabel}汇总分页`} getItemAriaLabel={(type, item) => {
            if (type === 'previous') return '上一页'
            if (type === 'next') return '下一页'
            return `第 ${item} 页`
          }} onChange={(_, next) => setPagination({ filterKey, page: next })} />}
      </div>
    </> : <div className={styles.breakdownFeedback}>
      {validRange && query.isError ? <Alert severity="error">{query.error.message}</Alert>
        : <div className={`${styles.placeholder} ${styles.breakdownPlaceholder}`}>
          {isLoading ? '正在加载调用汇总…' : emptyMessage}
        </div>}
    </div>}
  </Paper>
}

function MetricBar({ value, max, duration, title }: { value: number | null; max: number; duration?: boolean; title?: string }) {
  return <div className={`${styles.breakdownMetric} ${duration ? styles.breakdownDuration : ''}`} title={title}>
    <span>{duration ? statisticsDuration(value) : statisticsCount(value ?? undefined)}</span>
    <div className={styles.breakdownTrack} aria-hidden="true">
      {value != null && max > 0 && <i style={{ width: `${100 * value / max}%` }} />}
    </div>
  </div>
}
