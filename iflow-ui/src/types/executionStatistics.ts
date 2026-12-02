export interface StatisticsMetrics {
  totalCount: number
  runningCount: number
  successCount: number
  failureCount: number
  durationCount: number
  avgDurationMs: number | null
  minDurationMs: number | null
  maxDurationMs: number | null
  successRate: number | null
}

export interface StatisticsFilters {
  startTime: number
  endTime: number
  workflowRoute?: string
}

export interface StatisticsOverviewParams extends StatisticsFilters {
  timeZone: string
}

export type StatisticsGroup = 'workflows' | 'tasks'
export type StatisticsGroupSort = 'totalCount' | 'avgDurationMs'

export interface StatisticsGroupParams extends StatisticsFilters {
  sort: StatisticsGroupSort
  pageNum: number
  pageSize: number
}

export interface StatisticsGroupRow {
  workflowRoute: string
  workflowName: string | null
  nodeRef: string | null
  taskName: string | null
  taskType: string | null
  metrics: StatisticsMetrics
}

export interface StatisticsGroupPage {
  rows: StatisticsGroupRow[]
  total: number
}

export type StatisticsGranularity = 'hour' | 'day' | 'month'

export interface StatisticsTrendPoint {
  startTime: number
  workflowCount: number
  taskCount: number
}

export interface StatisticsOverview {
  workflowCount: number
  taskCount: number
  runtime: {
    workflows: StatisticsMetrics
    tasks: StatisticsMetrics
    granularity: StatisticsGranularity
    trend: StatisticsTrendPoint[]
  }
}
