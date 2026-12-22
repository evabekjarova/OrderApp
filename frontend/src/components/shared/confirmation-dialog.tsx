import { Alert } from '@/components/ui/alert'
import { Button } from '@/components/ui/button'
import { useManagedSave } from '@/hooks/use-managed-save'

import { ManagementDialog } from './management-dialog'

export function ConfirmationDialog<T>({ title, description, confirm, success, execute, onSaved, onConflict, close, restoreFocus }: {
  title: string; description: string; confirm: string; success: string
  execute: () => Promise<T>; onSaved: (result: T) => void | Promise<void>; onConflict: () => void | Promise<void>
  close: () => void; restoreFocus: (event: Event) => void
}) {
  const mutation = useManagedSave({ execute, success, onSaved, refreshAfterConflict: onConflict })
  return (
    <ManagementDialog title={title} description={description} close={close} restoreFocus={restoreFocus} busy={mutation.busy}>
      {mutation.message && <Alert className="border-red-200 bg-red-50 text-destructive">{mutation.message}</Alert>}
      <div className="flex justify-end gap-2">
        <Button variant="outline" disabled={mutation.busy} onClick={close}>Cancel</Button>
        <Button disabled={mutation.busy || mutation.blocked} onClick={() => void mutation.save(undefined)}>
          {mutation.busy ? 'Saving…' : confirm}
        </Button>
      </div>
    </ManagementDialog>
  )
}
