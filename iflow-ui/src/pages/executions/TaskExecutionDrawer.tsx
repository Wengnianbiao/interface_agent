import { useMemo, useState } from 'react'
import { Alert, Box, Button, Drawer, LinearProgress } from '@mui/material'
import { useQuery } from '@tanstack/react-query'
import { getWorkflowExecution } from '@/api/workflowExecution'
import type { TaskExecutionSummary } from '@/types/workflowExecution'
import { TaskRuntimeContent, TaskRuntimeHeader, useCopyExecutionText, type TaskTab } from './ExecutionDetailPanels'
import { indexTaskExecutions } from './taskExecutionIndex'

export function TaskExecutionDrawer({ task, onClose }: { task: TaskExecutionSummary; onClose: () => void }) {
  const [tab, setTab] = useState<TaskTab>('summary')
  const copyText = useCopyExecutionText()
  const { data: execution, isFetching, error, refetch } = useQuery({
    queryKey: ['workflowExecution', task.workflowId],
    queryFn: () => getWorkflowExecution(task.workflowId),
  })
  const details = useMemo(() => {
    const runtime = execution?.tasks?.find((item) => item.taskId === task.taskId)
    if (!runtime) return undefined
    const { taskDefinitionByRef, definitionRefByTaskId, iterationByTaskId } =
      indexTaskExecutions(execution?.workflowDefinition?.tasks ?? [], [runtime])
    const taskRef = definitionRefByTaskId.get(runtime.taskId) || runtime.referenceTaskName
    return {
      runtime,
      taskRef,
      definition: taskDefinitionByRef.get(taskRef),
      iteration: iterationByTaskId.get(runtime.taskId),
    }
  }, [execution, task.taskId])

  return (
    <Drawer
      anchor="right"
      open
      onClose={onClose}
      slotProps={{ paper: { 'aria-label': '任务运行时详情', sx: { width: 'min(840px, 100vw)' } } }}
    >
      <TaskRuntimeHeader
        title={details?.definition?.name || details?.runtime.taskDefName || task.taskName || '未命名任务'}
        status={details?.runtime.status ?? task.status}
        onClose={onClose}
      />
      {details ? (
        <TaskRuntimeContent {...details} tab={tab} onTabChange={setTab} onCopy={copyText} />
      ) : (
        <Box sx={{ p: 3 }}>
          {isFetching ? <LinearProgress aria-label="正在加载任务详情" /> : (
            <Alert severity="error" action={<Button color="inherit" onClick={() => void refetch()}>重试</Button>}>
              {error?.message || '找不到该任务的执行详情'}
            </Alert>
          )}
        </Box>
      )}
    </Drawer>
  )
}
