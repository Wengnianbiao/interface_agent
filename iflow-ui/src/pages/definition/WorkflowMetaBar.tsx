import { useEffect, useRef, useState } from 'react'
import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query'
import { useSelector } from '@xstate/react'
import { Link } from 'react-router-dom'
import { Alert, Button, Dialog, DialogActions, DialogContent, DialogContentText, DialogTitle, Menu, MenuItem } from '@mui/material'
import {
  ArrowClockwiseIcon,
  CaretDownIcon,
  CaretCircleDownIcon,
  DownloadSimpleIcon,
  FloppyDiskIcon,
  TagIcon,
  TrashIcon,
} from '@phosphor-icons/react'
import { listWorkflowVersionDetails, setLatestWorkflowVersion, type WorkflowVersion } from '@/api/workflowDefinition'
import { useMessageContext } from '@/components/providers/messageContext'
import { queryKeys, useInvalidateWorkflowDefs } from '@/utils/query'
import { downloadWorkflowDefinition } from '@/utils/workflowDraft'
import {
  hasWorkflowChanges,
  type WorkflowDefinitionActor,
} from './state'

const versionTimeFormat = new Intl.DateTimeFormat('sv-SE', {
  year: 'numeric', month: '2-digit', day: '2-digit',
  hour: '2-digit', minute: '2-digit', second: '2-digit', hourCycle: 'h23',
})

function VersionCreationTime({ value }: { value?: WorkflowVersion['createTime'] }) {
  const created = value == null ? null : new Date(value)
  return <span className="version-headbar-time">
    {created && Number.isFinite(created.getTime())
      ? <time dateTime={created.toISOString()}>{versionTimeFormat.format(created)}</time>
      : '—'}
  </span>
}

function VersionHeadBarSelect({
  versions,
  details,
  currentVersion,
  currentCreateTime,
  disabled,
  showCreationTime,
  onChange,
}: {
  versions: number[]
  details?: WorkflowVersion[]
  currentVersion?: number
  currentCreateTime?: number | string
  disabled?: boolean
  showCreationTime: boolean
  onChange: (version: number) => void
}) {
  const [open, setOpen] = useState(false)
  const rootRef = useRef<HTMLDivElement>(null)
  const items = details ?? versions.map((version) => ({
    version,
    createTime: version === currentVersion ? currentCreateTime : undefined,
  }))
  const displayValue = currentVersion != null ? `版本 ${currentVersion}` : '选择版本'
  const hasOptions = items.length > 0

  useEffect(() => {
    if (!open) return
    const handlePointerDown = (event: PointerEvent) => {
      if (!rootRef.current?.contains(event.target as Node)) setOpen(false)
    }
    const handleKeyDown = (event: KeyboardEvent) => {
      if (event.key === 'Escape') setOpen(false)
    }
    document.addEventListener('pointerdown', handlePointerDown)
    document.addEventListener('keydown', handleKeyDown)
    return () => {
      document.removeEventListener('pointerdown', handlePointerDown)
      document.removeEventListener('keydown', handleKeyDown)
    }
  }, [open])

  return (
    <div className="version-headbar-select" ref={rootRef}>
      <button
        type="button"
        className={`version-headbar-button ${open ? 'open' : ''}`}
        disabled={disabled || !hasOptions}
        aria-haspopup="menu"
        aria-expanded={open}
        onClick={() => hasOptions && setOpen((value) => !value)}
      >
        <span className="version-headbar-icon" aria-hidden="true">
          <TagIcon size={16} weight="bold" />
        </span>
        <span>{displayValue}</span>
        {hasOptions ? (
          <CaretDownIcon className="version-headbar-chevron" size={18} weight="bold" />
        ) : null}
      </button>
      {open ? (
        <div className="version-headbar-menu" role="menu">
          {showCreationTime && <div className="version-headbar-labels" aria-hidden="true"><span>版本</span><span>创建时间</span></div>}
          {items.map((item) => {
            const selected = item.version === currentVersion
            return (
              <button
                type="button"
                className={`version-headbar-item ${selected ? 'selected' : ''}`}
                key={item.version}
                role="menuitemradio"
                aria-checked={selected}
                onClick={() => {
                  setOpen(false)
                  onChange(item.version)
                }}
              >
                <span>版本 {item.version}</span>
                {showCreationTime && <VersionCreationTime value={item.createTime} />}
              </button>
            )
          })}
        </div>
      ) : null}
    </div>
  )
}

export function WorkflowMetaBar({ actor }: { actor: WorkflowDefinitionActor }) {
  const [saveMenuAnchor, setSaveMenuAnchor] = useState<HTMLElement | null>(null)
  const [promoteTarget, setPromoteTarget] = useState<{ route: string; version: number } | null>(null)
  const queryClient = useQueryClient()
  const invalidateWorkflowDefs = useInvalidateWorkflowDefs()
  const { setMessage } = useMessageContext()
  const state = useSelector(actor, (snapshot) => snapshot)
  const {
    workflow,
    baseline,
    workflowRoute,
    workflowVersion,
    versions,
    isNewWorkflow,
    error,
  } = state.context
  const dirty = hasWorkflowChanges(state.context)
  const preparingNewVersion = state.matches('ready.lifecycle.preparingNewVersion')
  const saving = preparingNewVersion || state.matches('ready.lifecycle.saving') || state.matches('ready.lifecycle.savingBeforeLeave')
  const deleting = state.matches('ready.lifecycle.deleting')
  const saveDisabled = !workflow || !dirty || !state.matches('ready.lifecycle.editing')
  const savedRoute = !isNewWorkflow ? baseline?.route : undefined
  const versionDetails = useQuery({
    queryKey: [...queryKeys.workflowVersionDetails, savedRoute],
    queryFn: ({ signal }) => listWorkflowVersionDetails(savedRoute!, signal),
    enabled: Boolean(savedRoute),
  })
  const promote = useMutation({
    mutationFn: ({ route, version }: { route: string; version: number }) => setLatestWorkflowVersion(route, version),
    onSuccess: async (_, { route, version }) => {
      await Promise.all([
        invalidateWorkflowDefs(),
        queryClient.invalidateQueries({ queryKey: [...queryKeys.workflowVersionDetails, route] }),
      ])
      setPromoteTarget(null)
      setMessage({ text: `版本 ${version} 已设为当前使用版本`, severity: 'success' })
    },
  })
  const selectedVersion = versionDetails.data?.versions.find((item) => item.version === baseline?.version)
  const activeVersion = versionDetails.data?.versions.find((item) => item.latest)?.version
    ?? (workflowVersion == null ? baseline?.version : undefined)
  const canPromote = savedRoute && selectedVersion && !selectedVersion.latest && workflowVersion != null
    && versionDetails.data?.canPromote && !versionDetails.isError && state.matches('ready.lifecycle.editing')

  return (
    <header className="workflow-editor-header">
      <div className="workflow-title-block">
        <div className="workflow-breadcrumbs">
          <Link to="/workflowDef">工作流配置</Link>
          <span>/</span>
          <span>{workflow?.name || workflow?.route || workflowRoute}</span>
        </div>
        <div className="workflow-title-row">
          <h1>{workflow?.name || workflow?.route || workflowRoute}</h1>
          {savedRoute && <button
            type="button"
            className="workflow-active-version"
            title="查看当前使用版本"
            disabled={workflowVersion == null && activeVersion === baseline?.version}
            onClick={() => actor.send({
              type: 'REQUEST_VERSION_CHANGE',
              version: workflowVersion == null && activeVersion != null ? activeVersion : 'latest',
            })}
          >
            当前使用版本{activeVersion != null && <strong>{activeVersion}</strong>}
          </button>}
          {dirty ? <span className="unsaved-badge">未保存</span> : null}
        </div>
      </div>

      <div className="workflow-editor-actions">
        <div className="workflow-version-actions">
          <VersionHeadBarSelect
            versions={versions.length ? versions : workflow ? [workflow.version] : []}
            details={versionDetails.data?.versions}
            currentVersion={isNewWorkflow ? workflow?.version : baseline?.version}
            currentCreateTime={baseline?.createTime}
            disabled={!workflow}
            showCreationTime={!isNewWorkflow}
            onChange={(version) => actor.send({ type: 'REQUEST_VERSION_CHANGE', version })}
          />
          {canPromote && <button
            type="button"
            className="ghost-action version-promote-action"
            aria-haspopup="dialog"
            onClick={() => {
              promote.reset()
              setPromoteTarget({ route: savedRoute, version: selectedVersion.version })
            }}
          >
            设为当前使用版本
          </button>}
        </div>
        <button
          type="button"
          className="danger-action"
          disabled={!workflow || isNewWorkflow || saving || deleting}
          onClick={() => actor.send({ type: 'REQUEST_DELETE' })}
        >
          <TrashIcon size={20} />
          删除
        </button>
        <button
          type="button"
          className="ghost-action"
          disabled={!dirty || saving}
          onClick={() => actor.send({ type: 'REQUEST_RESET' })}
        >
          <ArrowClockwiseIcon size={20} />
          重置
        </button>
        <button
          type="button"
          className="ghost-action"
          disabled={!workflow}
          onClick={() => workflow && downloadWorkflowDefinition(workflow)}
        >
          <DownloadSimpleIcon size={20} />
          下载
        </button>
        <div className={`workflow-save-button-group ${!isNewWorkflow ? 'has-save-menu' : ''}`}>
          <button
            type="button"
            className="save-action"
            disabled={saveDisabled}
            onClick={() => actor.send({ type: 'REQUEST_SAVE' })}
          >
            <FloppyDiskIcon size={20} />
            {preparingNewVersion ? '准备中...' : saving ? '保存中...' : '保存'}
          </button>
          {!isNewWorkflow ? <button
            type="button"
            className="save-action save-menu-toggle"
            disabled={saveDisabled}
            aria-label="更多保存选项"
            aria-haspopup="menu"
            aria-expanded={Boolean(saveMenuAnchor)}
            aria-controls={saveMenuAnchor ? 'workflow-save-menu' : undefined}
            onClick={(event) => setSaveMenuAnchor(event.currentTarget)}
          >
            <CaretCircleDownIcon size={18} />
          </button> : null}
        </div>
        <Menu
          id="workflow-save-menu"
          anchorEl={saveMenuAnchor}
          open={Boolean(saveMenuAnchor)}
          onClose={() => setSaveMenuAnchor(null)}
          anchorOrigin={{ vertical: 'bottom', horizontal: 'right' }}
          transformOrigin={{ vertical: 'top', horizontal: 'right' }}
          slotProps={{ paper: { sx: {
            minWidth: 156,
            border: '1px solid #1976d2',
            borderRadius: '6px',
            boxShadow: '4px 4px 10px rgba(89, 89, 89, 0.41)',
          } } }}
        >
          <MenuItem
            disabled={saveDisabled}
            sx={{ minHeight: 34, fontSize: 14, fontWeight: 500 }}
            onClick={() => {
              setSaveMenuAnchor(null)
              actor.send({ type: 'REQUEST_SAVE', saveCurrentVersion: true })
            }}
          >
            保存为当前版本
          </MenuItem>
        </Menu>
      </div>

      <Dialog open={promoteTarget != null} onClose={() => { if (!promote.isPending) setPromoteTarget(null) }}
        aria-labelledby="workflow-promote-title">
        <DialogTitle id="workflow-promote-title">设为当前使用版本</DialogTitle>
        <DialogContent>
          <DialogContentText>
            确认后，路由 {promoteTarget?.route} 后续未指定版本的调用将使用已保存的版本 {promoteTarget?.version}。
          </DialogContentText>
          {dirty && <DialogContentText>当前未保存的修改会保留为草稿。</DialogContentText>}
          {promote.error && <Alert severity="error" sx={{ mt: 2 }}>{promote.error.message}</Alert>}
        </DialogContent>
        <DialogActions>
          <Button disabled={promote.isPending} onClick={() => setPromoteTarget(null)}>取消</Button>
          <Button variant="contained" disabled={promote.isPending || !promoteTarget}
            onClick={() => { if (promoteTarget) promote.mutate(promoteTarget) }}>
            {promote.isPending ? '设置中…' : '确认设置'}
          </Button>
        </DialogActions>
      </Dialog>
      {error ? <div className="workflow-toast error">{error}</div> : null}
    </header>
  )
}
