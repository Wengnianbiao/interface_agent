import { useRef, useState, type ReactNode } from 'react'
import type { OnMount } from '@monaco-editor/react'
import { ArrowsOutIcon, CheckIcon, CopyIcon, MinusSquareIcon, PlusSquareIcon, XIcon } from '@phosphor-icons/react'
import { useMessageContext } from '@/components/providers/messageContext'
import { JsonViewer, serializeJson } from '@/components/ui/JsonViewer'
import { isXml } from '@/components/ui/jsonViewerContent'
import type { WorkflowTask } from '@/types/workflow'
import type { TaskExecution } from '@/types/workflowExecution'
import { formatDuration, formatTime, statusText } from './ExecutionExplorerPage'
import { focusedTaskData } from './taskInputOutput'
import styles from './ExecutionDetailPage.module.css'

export type TaskTab = 'summary' | 'input' | 'output' | 'json'

const TASK_TABS: Array<[TaskTab, string]> = [
  ['summary', '摘要'],
  ['input', '输入'],
  ['output', '输出'],
  ['json', '运行时JSON'],
]

export function TaskRuntimeHeader({
  title,
  status,
  onClose,
  children,
}: {
  title: string
  status?: TaskExecution['status']
  onClose: () => void
  children?: ReactNode
}) {
  return (
    <header className={styles.taskHeader}>
      <button type="button" className={styles.closeTaskPanel} aria-label="关闭任务详情" onClick={onClose}>
        <XIcon size={20} />
      </button>
      <div className={styles.taskHeaderContent}>
        <div className={styles.taskTitleLine}>
          <h2 title={title}>{title}</h2>
          <StatusBadge status={status || 'NOT_SCHEDULED'} />
        </div>
        {!status ? <span className={styles.notScheduled}>该任务尚未调度</span> : null}
        {children}
      </div>
    </header>
  )
}

export function TaskRuntimeContent({
  runtime,
  definition,
  taskRef,
  iteration,
  tab,
  onTabChange,
  onCopy,
}: {
  runtime?: TaskExecution
  definition?: WorkflowTask
  taskRef: string
  iteration?: number
  tab: TaskTab
  onTabChange: (tab: TaskTab) => void
  onCopy: (value: string, label: string) => Promise<boolean>
}) {
  return (
    <>
      <nav className={`${styles.contextTabs} ${styles.taskTabs}`} aria-label="任务详情">
        {TASK_TABS.map(([id, label]) => (
          <button
            key={id}
            type="button"
            disabled={!runtime && id !== 'summary'}
            aria-pressed={tab === id}
            className={tab === id ? styles.activeTab : ''}
            onClick={() => onTabChange(id)}
          >
            {label}
          </button>
        ))}
      </nav>
      <div className={styles.taskBody}>
        {tab === 'summary' ? (
          <KeyValueTable rows={taskSummaryRows(runtime, definition, taskRef, iteration)} compact />
        ) : null}
        {tab === 'input' || tab === 'output' ? (
          <JsonCard
            key={`${runtime?.taskId}-${tab}`}
            title={tab === 'input' ? '任务输入' : '任务输出'}
            value={tab === 'input' ? runtime?.inputData : runtime?.outputData}
            taskType={runtime?.taskType || definition?.type}
            taskDirection={tab}
            onCopy={onCopy}
            compact
          />
        ) : null}
        {tab === 'json' ? <JsonCard title="任务运行时JSON" value={runtime} onCopy={onCopy} compact /> : null}
      </div>
    </>
  )
}

export function JsonCard({
  title,
  value,
  onCopy,
  onToggleFullScreen,
  fullScreen = false,
  compact = false,
  taskType,
  taskDirection,
}: {
  title: string
  value: unknown
  onCopy: (value: string, label: string) => Promise<boolean>
  onToggleFullScreen?: () => void
  fullScreen?: boolean
  compact?: boolean
  taskType?: string
  taskDirection?: 'input' | 'output'
}) {
  const [showFull, setShowFull] = useState(false)
  const focused = taskDirection != null && !showFull
  const displayed = focused ? focusedTaskData(taskType || '', taskDirection, value) ?? null : value
  const missingSql = focused && taskType === 'JDBC' && taskDirection === 'input' && displayed == null
  const language = focused && taskType === 'JDBC' && taskDirection === 'input' ? 'sql'
    : !showFull && isXml(displayed) ? 'xml'
    : focused && typeof displayed === 'string' ? 'plaintext' : 'json'
  const content = language === 'json' ? serializeJson(displayed) : String(displayed ?? '')
  const editorRef = useRef<Parameters<OnMount>[0] | null>(null)
  const [editorReady, setEditorReady] = useState(false)
  const [copied, setCopied] = useState(false)
  const copy = async () => {
    const ok = await onCopy(content, title)
    if (!ok) return
    setCopied(true)
    window.setTimeout(() => setCopied(false), 1500)
  }
  return (
    <section className={`${styles.jsonCard} ${compact ? styles.compactJsonCard : ''}`}>
      <header>
        <h3>{title}</h3>
        <div>
          {taskDirection ? (
            <label className={styles.autoRefresh}>
              <input type="checkbox" role="switch" aria-label={`${title}显示全量`} checked={showFull}
                onChange={(event) => setShowFull(event.target.checked)} />
              <span />显示全量
            </label>
          ) : null}
          <button type="button" aria-label={`折叠全部${title}`} title="折叠全部" disabled={!editorReady} onClick={() => editorRef.current?.trigger('toolbar', 'editor.foldAll', undefined)}>
            <MinusSquareIcon size={16} />
          </button>
          <button type="button" aria-label={`展开全部${title}`} title="展开全部" disabled={!editorReady} onClick={() => editorRef.current?.trigger('toolbar', 'editor.unfoldAll', undefined)}>
            <PlusSquareIcon size={16} />
          </button>
          <button type="button" aria-label={`复制${title}`} title={`复制${title}`} disabled={missingSql} onClick={() => void copy()}>
            {copied ? <CheckIcon size={16} /> : <CopyIcon size={16} />}
          </button>
          {onToggleFullScreen ? (
            <button type="button" aria-label={fullScreen ? '退出全屏' : '全屏显示'} title={fullScreen ? '退出全屏' : '全屏显示'} onClick={onToggleFullScreen}>
              {fullScreen ? <XIcon size={16} /> : <ArrowsOutIcon size={16} />}
            </button>
          ) : null}
        </div>
      </header>
      {missingSql ? <EmptyPane text="该次执行未记录实际 SQL，可切换查看全量数据" compact /> : (
        <JsonViewer key={`${title}-${showFull}-${language}`} content={content} language={language} ariaLabel={`${title} ${language.toUpperCase()}`} onMount={(editor) => {
          editorRef.current = editor
          setEditorReady(true)
          editor.onDidDispose(() => {
            if (editorRef.current === editor) {
              editorRef.current = null
              setEditorReady(false)
            }
          })
        }} />
      )}
    </section>
  )
}

export function KeyValueTable({ rows, compact = false }: { rows: KeyValueRow[]; compact?: boolean }) {
  return (
    <dl className={`${styles.keyValueTable} ${compact ? styles.compactKeyValue : ''}`}>
      {rows.map((row, index) => (
        <div key={`${row.label}-${index}`}>
          <dt>{row.label}</dt>
          <dd className={row.monospace ? styles.monospace : ''}>{row.value ?? '-'}</dd>
        </div>
      ))}
    </dl>
  )
}

export type KeyValueRow = { label: string; value: ReactNode; monospace?: boolean }

function taskSummaryRows(runtime: TaskExecution | undefined, definition: WorkflowTask | undefined, ref: string, iteration?: number): KeyValueRow[] {
  const rows: KeyValueRow[] = [
    { label: '任务类型', value: definition?.type || runtime?.taskType || '-' },
    { label: '状态', value: <StatusBadge status={runtime?.status || 'NOT_SCHEDULED'} /> },
  ]
  if (runtime?.reasonForIncompletion) {
    rows.push({ label: '未完成原因', value: <span className={styles.errorValue}>{runtime.reasonForIncompletion}</span> })
  }
  rows.push(
    { label: '任务名称', value: definition?.name || runtime?.taskDefName || ref },
    { label: '任务引用', value: ref, monospace: true },
  )
  if (!runtime) return rows
  if (iteration != null) rows.push({ label: '循环轮次', value: iteration })
  rows.push({ label: '重试次数', value: runtime.retryCount ?? 0 })
  if (runtime.scheduledTime) rows.push({ label: '调度时间', value: formatTime(runtime.scheduledTime) })
  if (runtime.startTime) rows.push({ label: '开始时间', value: formatTime(runtime.startTime) })
  if (runtime.endTime) rows.push({ label: '结束时间', value: formatTime(runtime.endTime) })
  if (runtime.startTime || runtime.scheduledTime) rows.push({ label: '耗时', value: taskDuration(runtime) })
  if (runtime.workerId) rows.push({ label: '执行节点', value: runtime.workerId })
  if (runtime.seq != null) rows.push({ label: '执行序号', value: runtime.seq })
  const output = runtime.outputData
  const evaluatedCase = output && typeof output === 'object' && !Array.isArray(output)
    && 'caseOutput' in output ? output.caseOutput : undefined
  if (['DECISION', 'SWITCH'].includes(runtime.taskType || definition?.type || '') && Array.isArray(evaluatedCase)) {
    rows.push({ label: '匹配分支', value: String(evaluatedCase[0] ?? '-') })
  }
  return rows
}

export function StatusBadge({ status }: { status?: string }) {
  return <span className={`${styles.statusBadge} ${styles[statusTone(status)] || ''}`}>{statusText(status)}</span>
}

export function EmptyPane({ text, compact = false }: { text: string; compact?: boolean }) {
  return <div className={`${styles.emptyPane} ${compact ? styles.compactEmptyPane : ''}`}>{text}</div>
}

export function taskDuration(task: TaskExecution) {
  const start = task.startTime || task.scheduledTime
  if (!start) return '-'
  return formatDuration(Math.max(0, ((task.endTime && task.endTime > 0) ? task.endTime : Date.now()) - start))
}

export function statusTone(status?: string) {
  if (status === 'COMPLETED') return 'statusCompleted'
  if (status === 'COMPLETED_WITH_ERRORS') return 'statusWarning'
  if (status === 'RUNNING' || status === 'IN_PROGRESS') return 'statusRunning'
  if (status === 'FAILED' || status === 'FAILED_WITH_TERMINAL_ERROR' || status === 'TIMED_OUT' || status === 'INTERRUPTED') return 'statusFailed'
  if (status === 'TERMINATED' || status === 'CANCELED' || status === 'SKIPPED') return 'statusStopped'
  return 'statusPending'
}

export function useCopyExecutionText() {
  const { setMessage } = useMessageContext()
  return async (value: string, label: string) => {
    const notify = (ok: boolean) => {
      setMessage({ severity: ok ? 'success' : 'error', text: ok ? `${label}已复制` : `无法复制${label}` })
      return ok
    }
    // Clipboard API 只在 HTTPS / localhost 可用。局域网 HTTP 要在这次点击里同步走 execCommand。
    if (!window.isSecureContext || !navigator.clipboard?.writeText) {
      return notify(copyWithExecCommand(value))
    }
    try {
      await navigator.clipboard.writeText(value)
      return notify(true)
    } catch {
      return notify(copyWithExecCommand(value))
    }
  }
}

function copyWithExecCommand(value: string) {
  const textarea = document.createElement('textarea')
  textarea.value = value
  textarea.setAttribute('readonly', '')
  textarea.style.position = 'fixed'
  textarea.style.top = '0'
  textarea.style.left = '0'
  textarea.style.opacity = '0'
  const container = document.activeElement?.closest('[role="dialog"]') ?? document.body
  container.appendChild(textarea)
  try {
    textarea.focus()
    textarea.select()
    textarea.setSelectionRange(0, textarea.value.length)
    return document.execCommand('copy')
  } finally {
    textarea.remove()
  }
}
