import axios from 'axios'
import type {
  StatisticsGroup, StatisticsGroupPage, StatisticsGroupParams, StatisticsOverview, StatisticsOverviewParams,
} from '@/types/executionStatistics'

export function getStatisticsOverview(params: StatisticsOverviewParams, signal?: AbortSignal) {
  return getStatistics<StatisticsOverview>('overview', params, signal)
}

export function getStatisticsGroups(group: StatisticsGroup, params: StatisticsGroupParams, signal?: AbortSignal) {
  return getStatistics<StatisticsGroupPage>(group, { ...params, asyncOnly: false }, signal)
}

async function getStatistics<T>(path: string, params: object, signal?: AbortSignal): Promise<T> {
  try {
    const { data } = await axios.get<{ code: number; message: string; data: T }>(
      `/api/workflow/statistics/${path}`, { params, signal },
    )
    if (data.code !== 200 || data.data == null) throw new Error(data.message || '加载调度统计失败')
    return data.data
  } catch (error) {
    if (axios.isAxiosError(error)) throw new Error(error.response?.data?.message || '加载调度统计失败，请检查服务连接')
    throw error
  }
}
