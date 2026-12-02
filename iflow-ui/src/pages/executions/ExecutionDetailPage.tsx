import {
  useCallback,
  useEffect,
  useMemo,
  useRef,
  useState,
  type CSSProperties,
  type ReactNode,
} from 'react'
import { MenuItem, Select } from '@mui/material'
import { Helmet } from 'react-helmet'
import {
  ArrowClockwiseIcon,
  CopyIcon,
  EyeIcon,
  GridFourIcon,
  ListIcon,
  PlayCircleIcon,
  StopCircleIcon,
} from '@phosphor-icons/react'
import { Link, useNavigate, useParams, useSearchParams } from 'react-router-dom'
import { getWorkflowExecution, terminateWorkflow } from '@/api/workflowExecution'
import { ConductorFlowCanvas } from '@/components/flow/ConductorFlowCanvas'
import { useMessageContext } from '@/components/providers/messageContext'
import type { WorkflowTask } from '@/types/workflow'
import type { TaskExecution, WorkflowExecution } from '@/types/workflowExecution'
import { formatDuration, formatTime, statusText } from './ExecutionExplorerPage'
import {
  EmptyPane,
  JsonCard,
  KeyValueTable,
  StatusBadge,
  TaskRuntimeContent,
  TaskRuntimeHeader,
  statusTone,
  taskDuration,
  useCopyExecutionText,
  type KeyValueRow,
  type TaskTab,
} from './ExecutionDetailPanels'
import { indexTaskExecutions } from './taskExecutionIndex'
import styles from './ExecutionDetailPage.module.css'

type MainTab = 'diagram' | 'tasks' | 'timeline' | 'summary' | 'io' | 'json'
type JsonLayout = 'grid' | 'list'

const MAIN_TABS: Array<[MainTab, string]> = [
  ['diagram', '执行图'],
  ['tasks', '任务列表'],
  ['timeline', '时间线'],
  ['summary', '摘要'],
  ['io', '工作流输入/输出'],
  ['json', '运行时JSON'],
]

const TERMINAL_WORKFLOW_STATUSES = new Set(['COMPLETED', 'FAILED', 'TIMED_OUT', 'TERMINATED', 'INTERRUPTED'])

export function ExecutionDetailPage() {
  const { workflowId = '' } = useParams()
  const navigate = useNavigate()
  const [searchParams, setSearchParams] = useSearchParams()
  const { setMessage } = useMessageContext()
  const copyText = useCopyExecutionText()
  const [execution, setExecution] = useState<WorkflowExecution | null>(null)
  const [loading, setLoading] = useState(true)
  const [refreshing, setRefreshing] = useState(false)
  const [terminating, setTerminating] = useState(false)
  const [autoRefresh, setAutoRefresh] = useState(false)
  const [error, setError] = useState('')
  const [taskTab, setTaskTab] = useState<TaskTab>('summary')
  const [selectedTaskRef, setSelectedTaskRef] = useState('')
  const [selectedTaskId, setSelectedTaskId] = useState('')
  const [leftPanePercent, setLeftPanePercent] = useState(50)
  const [resizing, setResizing] = useState(false)
  const splitRef = useRef<HTMLDivElement>(null)

  const requestedTab = searchParams.get('tab')
  const mainTab: MainTab = isMainTab(requestedTab) ? requestedTab : 'diagram'

  const load = useCallback(async (background = false) => {
    if (!workflowId) return
    if (background) setRefreshing(true)
    else setLoading(true)
    setError('')
    try {
      setExecution(await getWorkflowExecution(workflowId, true))
    } catch (requestError) {
      if (!background) setExecution(null)
      const message = requestError instanceof Error ? requestError.message : '加载工作流实例失败'
      setError(message)
      if (background) setMessage({ severity: 'error', text: message })
    } finally {
      setLoading(false)
      setRefreshing(false)
    }
  }, [setMessage, workflowId])

  useEffect(() => {
    setSelectedTaskRef('')
    setSelectedTaskId('')
    setTaskTab('summary')
    setLeftPanePercent(50)
    void load()
  }, [load, workflowId])

  useEffect(() => {
    if (!autoRefresh || !execution || TERMINAL_WORKFLOW_STATUSES.has(execution.status)) return
    const timer = window.setInterval(() => void load(true), 10_000)
    return () => window.clearInterval(timer)
  }, [autoRefresh, execution, load])

  useEffect(() => {
    if (!resizing) return

    const handlePointerMove = (event: PointerEvent) => {
      const container = splitRef.current
      if (!container) return
      const rect = container.getBoundingClientRect()
      const minLeft = Math.min(400, rect.width * 0.45)
      const minRight = Math.min(260, rect.width * 0.35)
      const left = Math.min(Math.max(event.clientX - rect.left, minLeft), rect.width - minRight)
      setLeftPanePercent((left / rect.width) * 100)
    }
    const stopResizing = () => setResizing(false)
    const previousCursor = document.body.style.cursor
    const previousUserSelect = document.body.style.userSelect
    document.body.style.cursor = 'col-resize'
    document.body.style.userSelect = 'none'
    window.addEventListener('pointermove', handlePointerMove)
    window.addEventListener('pointerup', stopResizing, { once: true })
    return () => {
      document.body.style.cursor = previousCursor
      document.body.style.userSelect = previousUserSelect
      window.removeEventListener('pointermove', handlePointerMove)
      window.removeEventListener('pointerup', stopResizing)
    }
  }, [resizing])

  const taskRows = useMemo(
    () => [...(execution?.tasks ?? [])].sort((left, right) => (left.seq ?? 0) - (right.seq ?? 0)),
    [execution?.tasks],
  )
  const { taskDefinitionByRef, definitionRefByTaskId, iterationByTaskId, taskAttemptsByRef, latestTaskByRef } = useMemo(
    () => indexTaskExecutions(execution?.workflowDefinition?.tasks ?? [], taskRows),
    [execution?.workflowDefinition, taskRows],
  )
  const taskById = useMemo(
    () => new Map(taskRows.filter((task) => task.taskId).map((task) => [task.taskId, task])),
    [taskRows],
  )
  const requestedTaskId = searchParams.get('taskId')
  const appliedTaskLink = useRef('')
  useEffect(() => {
    if (!requestedTaskId) { appliedTaskLink.current = ''; return }
    const link = `${workflowId}/${requestedTaskId}`
    if (appliedTaskLink.current === link || !taskById.has(requestedTaskId)) return
    appliedTaskLink.current = link
    setSelectedTaskId(requestedTaskId)
    setSelectedTaskRef(definitionRefByTaskId.get(requestedTaskId) || taskById.get(requestedTaskId)!.referenceTaskName)
  }, [workflowId, requestedTaskId, taskById, definitionRefByTaskId])
  const taskStatuses = useMemo(() => {
    const result: Record<string, string | undefined> = {}
    latestTaskByRef.forEach((task, ref) => { result[ref] = task.status })
    return result
  }, [latestTaskByRef])
  const taskAttemptCounts = useMemo(
    () => Object.fromEntries(Array.from(taskAttemptsByRef, ([ref, attempts]) => [ref, attempts.length])),
    [taskAttemptsByRef],
  )

  const selectedRuntime = selectedTaskId
    ? taskById.get(selectedTaskId)
    : selectedTaskRef
      ? latestTaskByRef.get(selectedTaskRef)
      : undefined
  const activeTaskRef = selectedRuntime
    ? definitionRefByTaskId.get(selectedRuntime.taskId) || selectedRuntime.referenceTaskName
    : selectedTaskRef
  const selectedDefinition = activeTaskRef ? taskDefinitionByRef.get(activeTaskRef) : undefined
  const taskAttempts = taskAttemptsByRef.get(activeTaskRef) ?? []
  const selectedIteration = selectedRuntime ? iterationByTaskId.get(selectedRuntime.taskId) : undefined

  const displayName = execution?.workflowDefinition?.name?.trim() || '工作流实例'
  const duration = execution?.startTime
    ? formatDuration(((execution.endTime && execution.endTime > 0) ? execution.endTime : Date.now()) - execution.startTime)
    : '-'
  const failedTask = execution?.failedTaskId
    ? taskById.get(execution.failedTaskId)
    : taskRows.find((task) => isFailedStatus(task.status) && task.reasonForIncompletion)
  const taskPanelOpen = Boolean(activeTaskRef)

  const changeMainTab = (tab: MainTab) => {
    const next = new URLSearchParams(searchParams)
    if (tab === 'diagram') next.delete('tab')
    else next.set('tab', tab)
    setSearchParams(next, { replace: true })
  }

  const selectTaskByRef = (ref?: string) => {
    if (!ref) {
      setSelectedTaskRef('')
      setSelectedTaskId('')
      return
    }
    setSelectedTaskRef(ref)
    setSelectedTaskId(latestTaskByRef.get(ref)?.taskId || '')
    setTaskTab('summary')
  }

  const selectTaskExecution = (task: TaskExecution) => {
    setSelectedTaskRef(definitionRefByTaskId.get(task.taskId) || task.referenceTaskName)
    setSelectedTaskId(task.taskId)
    setTaskTab('summary')
  }

  const jumpToFailedTask = () => {
    if (!failedTask) return
    changeMainTab('diagram')
    selectTaskExecution(failedTask)
  }

  const terminate = async () => {
    if (!execution || !window.confirm('确定终止这个工作流实例吗？')) return
    setTerminating(true)
    try {
      await terminateWorkflow(execution.workflowId, '从 iFlow 控制台终止')
      setMessage({ severity: 'success', text: '工作流实例已终止' })
      await load(true)
    } catch (requestError) {
      setMessage({
        severity: 'error',
        text: requestError instanceof Error ? requestError.message : '终止工作流失败',
      })
    } finally {
      setTerminating(false)
    }
  }

  if (loading) return <div className={styles.centerState}>正在加载工作流实例…</div>
  if (error || !execution) {
    return (
      <div className={`${styles.centerState} ${styles.errorState}`}>
        <strong>{error || '找不到工作流实例'}</strong>
        <Link to="/executions">返回执行记录</Link>
      </div>
    )
  }

  const splitStyle = {
    '--execution-left-pane': `${leftPanePercent}%`,
  } as CSSProperties

  return (
    <main className={styles.page}>
      <Helmet><title>执行详情 - {displayName}</title></Helmet>

      <header className={styles.header}>
        <div className={styles.headerCopy}>
          <div className={styles.breadcrumb}>
            <Link to="/executions">工作流执行记录</Link>
            <span>/</span>
            <span title={displayName}>{displayName}</span>
            <CopyButton
              label="复制工作流名称"
              onClick={() => void copyText(displayName, '工作流名称')}
            />
          </div>
          <div className={styles.titleLine}>
            <h1 title={displayName}>{displayName}</h1>
            <CopyButton
              label="复制工作流名称"
              onClick={() => void copyText(displayName, '工作流名称')}
            />
            <StatusBadge status={execution.status} />
          </div>
        </div>

        <div className={styles.headerActions}>
          <button
            type="button"
            className={styles.textAction}
            disabled={!execution.workflowDefinition}
            onClick={() => {
              const definition = execution.workflowDefinition
              if (definition) navigate('/runWorkflow', {
                state: {
                  execution: {
                    workflowRoute: definition.route,
                    workflowVersion: definition.version,
                    input: execution.input,
                  },
                },
              })
            }}
          >
            <PlayCircleIcon size={16} />执行工作流
          </button>
          <button
            type="button"
            className={styles.textAction}
            disabled={!execution.workflowDefinition}
            onClick={() => {
              const definition = execution.workflowDefinition
              if (definition) navigate(`/workflowDef/edit?route=${encodeURIComponent(definition.route)}&version=${definition.version}`)
            }}
          >
            <EyeIcon size={16} />查看定义
          </button>
          <button type="button" className={styles.textAction} disabled={refreshing} onClick={() => void load(true)}>
            <ArrowClockwiseIcon size={16} className={refreshing ? styles.spinning : ''} />刷新
          </button>
          {!TERMINAL_WORKFLOW_STATUSES.has(execution.status) ? (
            <label className={styles.autoRefresh} title="每 10 秒刷新一次">
              <input type="checkbox" checked={autoRefresh} onChange={(event) => setAutoRefresh(event.target.checked)} />
              <span />自动刷新
            </label>
          ) : null}
          {execution.status === 'RUNNING' ? (
            <button type="button" className={styles.dangerAction} disabled={terminating} onClick={() => void terminate()}>
              <StopCircleIcon size={16} />{terminating ? '终止中…' : '终止'}
            </button>
          ) : null}
        </div>
      </header>

      {execution.reasonForIncompletion && execution.status !== 'COMPLETED' ? (
        <div className={styles.executionAlert} role="alert">
          <span title={execution.reasonForIncompletion}>{execution.reasonForIncompletion}</span>
          {mainTab === 'diagram' && failedTask ? (
            <button type="button" onClick={jumpToFailedTask}>跳转到任务</button>
          ) : null}
        </div>
      ) : null}

      <nav className={styles.contextTabs} aria-label="工作流实例详情">
        {MAIN_TABS.map(([id, label]) => (
          <button key={id} type="button" className={mainTab === id ? styles.activeTab : ''} onClick={() => changeMainTab(id)}>
            {label}
          </button>
        ))}
      </nav>

      <div ref={splitRef} className={`${styles.split} ${taskPanelOpen ? styles.panelOpen : ''}`} style={splitStyle}>
        <section className={styles.mainPane}>
          {mainTab === 'diagram' ? (
            execution.workflowDefinition ? (
              <ConductorFlowCanvas
                workflow={execution.workflowDefinition}
                selectedTaskRef={activeTaskRef}
                taskStatusByRef={taskStatuses}
                taskAttemptsByRef={taskAttemptCounts}
                readOnly
                onSelectTask={(task) => selectTaskByRef(task?.taskReferenceName)}
              />
            ) : <EmptyPane text="该实例没有工作流配置快照" />
          ) : null}

          {mainTab === 'tasks' ? (
            <TaskListView
              rows={taskRows}
              selectedTaskId={selectedRuntime?.taskId}
              definitionByRef={taskDefinitionByRef}
              definitionRefByTaskId={definitionRefByTaskId}
              onSelect={selectTaskExecution}
            />
          ) : null}

          {mainTab === 'timeline' ? (
            <TimelineView
              rows={taskRows}
              selectedTaskId={selectedRuntime?.taskId}
              definitionByRef={taskDefinitionByRef}
              definitionRefByTaskId={definitionRefByTaskId}
              onSelect={selectTaskExecution}
            />
          ) : null}

          {mainTab === 'summary' ? (
            <div className={styles.scrollPane}>
              <KeyValueTable rows={workflowSummaryRows(execution, displayName, duration, failedTask, selectTaskExecution)} />
            </div>
          ) : null}

          {mainTab === 'io' ? (
            <JsonPairView
              workflowName={displayName}
              input={execution.input}
              output={execution.output}
              onCopy={copyText}
            />
          ) : null}

          {mainTab === 'json' ? (
            <div className={styles.jsonSinglePane}>
              <JsonCard title="工作流运行时JSON" value={execution} onCopy={copyText} />
            </div>
          ) : null}
        </section>

        {taskPanelOpen ? (
          <>
            <div
              className={`${styles.resizer} ${resizing ? styles.resizing : ''}`}
              role="separator"
              aria-label="调整任务详情面板宽度"
              aria-orientation="vertical"
              onPointerDown={(event) => {
                event.preventDefault()
                setResizing(true)
              }}
            />
            <aside className={styles.taskPanel}>
              <TaskRuntimeHeader
                title={selectedDefinition?.name || selectedRuntime?.taskDefName || activeTaskRef}
                status={selectedRuntime?.status}
                onClose={() => selectTaskByRef()}
              >
                {taskAttempts.length > 1 || selectedIteration != null ? (
                  <div className={styles.attemptSelector}>
                    <span id="task-attempt-label">{selectedIteration != null ? '循环轮次' : '执行尝试'}</span>
                    <Select
                      labelId="task-attempt-label"
                      className={styles.attemptControl}
                      size="small"
                      value={selectedRuntime?.taskId ?? ''}
                      renderValue={() => selectedRuntime ? taskAttemptLabel(selectedRuntime, selectedIteration) : null}
                      onChange={(event) => setSelectedTaskId(event.target.value)}
                      MenuProps={{
                        elevation: 3,
                        anchorOrigin: { vertical: 'bottom', horizontal: 'left' },
                        transformOrigin: { vertical: 'top', horizontal: 'left' },
                        slotProps: {
                          paper: { sx: { maxHeight: 'min(280px, calc(100% - 32px))' } },
                          list: { dense: true },
                        },
                      }}
                    >
                      {taskAttempts.map((task) => (
                        <MenuItem key={task.taskId} value={task.taskId}>
                          <span className={styles.attemptOption}>
                            <span className={styles.attemptOptionLabel}>{taskAttemptLabel(task, iterationByTaskId.get(task.taskId))}</span>
                            <StatusBadge status={task.status} />
                          </span>
                        </MenuItem>
                      ))}
                    </Select>
                  </div>
                ) : null}
              </TaskRuntimeHeader>
              <TaskRuntimeContent
                runtime={selectedRuntime}
                definition={selectedDefinition}
                taskRef={activeTaskRef}
                iteration={selectedIteration}
                tab={taskTab}
                onTabChange={setTaskTab}
                onCopy={copyText}
              />
            </aside>
          </>
        ) : null}
      </div>
    </main>
  )
}

function TaskListView({
  rows,
  selectedTaskId,
  definitionByRef,
  definitionRefByTaskId,
  onSelect,
}: {
  rows: TaskExecution[]
  selectedTaskId?: string
  definitionByRef: Map<string, WorkflowTask>
  definitionRefByTaskId: Map<string, string>
  onSelect: (task: TaskExecution) => void
}) {
  return (
    <div className={styles.tablePane}>
      <div className={styles.tableToolbar}>
        <span>共 {rows.length} 个任务</span>
      </div>
      <div className={styles.tableScroll}>
        <table className={styles.taskTable}>
          <thead>
            <tr>
              <th title="任务的执行序号">序号</th>
              <th>任务名称</th>
              <th>任务类型</th>
              <th>调度时间</th>
              <th>开始时间</th>
              <th>结束时间</th>
              <th>执行耗时</th>
              <th>状态</th>
            </tr>
          </thead>
          <tbody>
            {rows.map((task) => (
              <tr
                key={task.taskId || `${task.referenceTaskName}-${task.seq ?? 'task'}`}
                className={selectedTaskId === task.taskId ? styles.selectedRow : ''}
                onClick={() => onSelect(task)}
              >
                <td>{task.seq ?? '-'}</td>
                <td>{task.taskDefName || definitionByRef.get(definitionRefByTaskId.get(task.taskId) || task.referenceTaskName)?.name || '-'}</td>
                <td>{task.taskType || definitionByRef.get(definitionRefByTaskId.get(task.taskId) || task.referenceTaskName)?.type || '-'}</td>
                <td>{formatTime(task.scheduledTime, true)}</td>
                <td>{formatTime(task.startTime, true)}</td>
                <td>{formatTime(task.endTime, true)}</td>
                <td>{taskDuration(task)}</td>
                <td><StatusBadge status={task.status} /></td>
              </tr>
            ))}
            {!rows.length ? <tr><td colSpan={8} className={styles.emptyTable}>暂无任务</td></tr> : null}
          </tbody>
        </table>
      </div>
    </div>
  )
}

function TimelineView({
  rows,
  selectedTaskId,
  definitionByRef,
  definitionRefByTaskId,
  onSelect,
}: {
  rows: TaskExecution[]
  selectedTaskId?: string
  definitionByRef: Map<string, WorkflowTask>
  definitionRefByTaskId: Map<string, string>
  onSelect: (task: TaskExecution) => void
}) {
  const now = Date.now()
  const timedRows = rows.filter((task) => task.scheduledTime || task.startTime)
  const minTime = Math.min(...timedRows.map((task) => task.scheduledTime || task.startTime || now), now)
  const maxTaskTime = Math.max(...timedRows.map((task) => task.endTime || task.updateTime || task.startTime || task.scheduledTime || now), minTime + 1)
  const maxTime = maxTaskTime <= minTime ? minTime + 1 : maxTaskTime
  const span = maxTime - minTime
  const ticks = Array.from({ length: 5 }, (_, index) => minTime + (span * index) / 4)

  if (!timedRows.length) return <EmptyPane text="暂无任务时间线" />

  const position = (time: number) => Math.max(0, Math.min(100, ((time - minTime) / span) * 100))
  const width = (start: number, end: number) => Math.max(0.6, position(end) - position(start))

  return (
    <div className={styles.timelinePane}>
      <div className={styles.timelineCard}>
        <div className={styles.timelineAxis}>
          <span />
          <div>{ticks.map((tick) => <time key={tick}>{formatTimelineTick(tick)}</time>)}</div>
        </div>
        <div className={styles.timelineRows}>
          {timedRows.map((task) => {
            const scheduled = task.scheduledTime || task.startTime || minTime
            const started = task.startTime || scheduled
            const ended = task.endTime || task.updateTime || now
            return (
              <button
                key={task.taskId || `${task.referenceTaskName}-${task.seq ?? 'timeline'}`}
                type="button"
                className={`${styles.timelineRow} ${selectedTaskId === task.taskId ? styles.selectedTimelineRow : ''}`}
                onClick={() => onSelect(task)}
              >
                <span className={styles.timelineLabel}>
                  <strong>{task.taskDefName || definitionByRef.get(definitionRefByTaskId.get(task.taskId) || task.referenceTaskName)?.name || '-'}</strong>
                  <small>{task.taskType || '-'} · {statusText(task.status)}</small>
                </span>
                <span className={styles.timelineTrack}>
                  {started > scheduled ? (
                    <span
                      className={styles.queueBar}
                      style={{ left: `${position(scheduled)}%`, width: `${width(scheduled, started)}%` }}
                      title={`排队 ${formatDuration(started - scheduled)}`}
                    />
                  ) : null}
                  <span
                    className={`${styles.executionBar} ${styles[statusTone(task.status)] || ''}`}
                    style={{ left: `${position(started)}%`, width: `${width(started, Math.max(started + 1, ended))}%` }}
                    title={`执行 ${taskDuration(task)}`}
                  />
                </span>
              </button>
            )
          })}
        </div>
      </div>
      <div className={styles.timelineLegend}>
        <span><i className={styles.queueLegend} />任务排队时间</span>
        <span><i className={styles.executionLegend} />任务执行耗时</span>
        <span><i className={styles.failedLegend} />失败 / 超时</span>
      </div>
    </div>
  )
}

function JsonPairView({
  workflowName,
  input,
  output,
  onCopy,
}: {
  workflowName: string
  input?: Record<string, unknown>
  output?: unknown
  onCopy: (value: string, label: string) => Promise<boolean>
}) {
  const [layout, setLayout] = useState<JsonLayout>('grid')
  const [fullScreen, setFullScreen] = useState<'input' | 'output' | null>(null)
  const cards = [
    { id: 'input' as const, title: '输入', value: input },
    { id: 'output' as const, title: '输出', value: output },
  ].filter((item) => !fullScreen || item.id === fullScreen)

  return (
    <div className={styles.ioPane}>
      <div className={styles.jsonLayoutActions} aria-label="JSON 布局">
        <span>{workflowName}</span>
        <button type="button" className={layout === 'list' ? styles.activeLayout : ''} aria-label="列表布局" onClick={() => setLayout('list')}><ListIcon size={18} /></button>
        <button type="button" className={layout === 'grid' ? styles.activeLayout : ''} aria-label="网格布局" onClick={() => setLayout('grid')}><GridFourIcon size={18} /></button>
      </div>
      <div className={`${styles.jsonPair} ${layout === 'list' ? styles.jsonList : ''}`}>
        {cards.map((item) => (
          <JsonCard
            key={item.id}
            title={item.title}
            value={item.value}
            onCopy={onCopy}
            onToggleFullScreen={() => setFullScreen(fullScreen ? null : item.id)}
            fullScreen={fullScreen === item.id}
          />
        ))}
      </div>
    </div>
  )
}

function workflowSummaryRows(
  execution: WorkflowExecution,
  title: string,
  duration: string,
  failedTask: TaskExecution | undefined,
  onSelectTask: (task: TaskExecution) => void,
): KeyValueRow[] {
  const rows: KeyValueRow[] = [
    { label: '状态', value: <StatusBadge status={execution.status} /> },
  ]
  if (execution.reasonForIncompletion) {
    rows.push({ label: '未完成原因', value: <span className={styles.errorValue}>{execution.reasonForIncompletion}</span> })
  }
  rows.push(
    { label: '工作流名称', value: title },
    { label: '版本', value: execution.workflowDefinition?.version ?? '-' },
    { label: '开始时间', value: formatTime(execution.startTime) },
    { label: '结束时间', value: formatTime(execution.endTime) },
    { label: '耗时', value: duration },
  )
  if (execution.correlationId) rows.push({ label: '关键字', value: execution.correlationId, monospace: true })
  if (failedTask) {
    rows.push({
      label: '失败任务 ID',
      value: <button type="button" className={styles.inlineLink} onClick={() => onSelectTask(failedTask)}>{failedTask.taskId}</button>,
      monospace: true,
    })
  }
  return rows
}

function taskAttemptLabel(task: TaskExecution, iteration?: number) {
  return iteration != null
    ? `第 ${iteration} 轮${task.retryCount ? ` · 重试 #${task.retryCount}` : ''}`
    : `#${task.retryCount ?? 0}`
}

function CopyButton({ label, onClick }: { label: string; onClick: (event: React.MouseEvent<HTMLButtonElement>) => void }) {
  return <button type="button" className={styles.copyButton} aria-label={label} title={label} onClick={onClick}><CopyIcon size={14} /></button>
}

function isMainTab(value: string | null): value is MainTab {
  return MAIN_TABS.some(([tab]) => tab === value)
}

function formatTimelineTick(value: number) {
  const date = new Date(value)
  const pad = (part: number, length = 2) => String(part).padStart(length, '0')
  return `${pad(date.getHours())}:${pad(date.getMinutes())}:${pad(date.getSeconds())}.${pad(date.getMilliseconds(), 3)}`
}

function isFailedStatus(status?: string) {
  return status?.includes('FAILED') || status === 'TIMED_OUT' || status === 'INTERRUPTED'
}
