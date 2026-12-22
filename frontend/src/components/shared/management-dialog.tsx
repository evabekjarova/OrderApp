import type { UseQueryResult } from '@tanstack/react-query'
import { Ellipsis, type LucideIcon } from 'lucide-react'
import { useRef, useState, type ReactNode } from 'react'

import { Button } from '@/components/ui/button'
import { Dialog, DialogContent, DialogDescription, DialogTitle } from '@/components/ui/dialog'
import { DropdownMenu, DropdownMenuContent, DropdownMenuItem, DropdownMenuTrigger } from '@/components/ui/dropdown-menu'
import { managementError } from '@/lib/management-error'

import { ErrorState, LoadingState } from './page-state'

export function RowActions({ name, items }: {
  name: string
  items: { label: string; icon: LucideIcon; select: (trigger: HTMLButtonElement | null) => void }[]
}) {
  const trigger = useRef<HTMLButtonElement>(null)
  const selected = useRef(false)
  if (!items.length) return null
  return (
    <DropdownMenu modal={false}>
      <DropdownMenuTrigger asChild>
        <Button variant="ghost" size="icon" className="size-8" ref={trigger} aria-label={`Actions for ${name}`}>
          <Ellipsis aria-hidden="true" />
        </Button>
      </DropdownMenuTrigger>
      <DropdownMenuContent align="end" onCloseAutoFocus={event => {
        if (selected.current) event.preventDefault()
        selected.current = false
      }}>
        {items.map(({ label, icon: Icon, select }) => (
          <DropdownMenuItem key={label} className="flex items-center gap-2"
            onSelect={() => { selected.current = true; select(trigger.current) }}>
            <Icon aria-hidden="true" className="size-4" />{label}
          </DropdownMenuItem>
        ))}
      </DropdownMenuContent>
    </DropdownMenu>
  )
}

export function ManagementDialog({ title, description, close, restoreFocus, children, busy = false }: {
  title: string; description: string; close: () => void; restoreFocus?: (event: Event) => void
  children: ReactNode; busy?: boolean
}) {
  return (
    <Dialog open onOpenChange={open => { if (!open && !busy) close() }}>
      <DialogContent onCloseAutoFocus={restoreFocus} onEscapeKeyDown={event => { if (busy) event.preventDefault() }}
        onInteractOutside={event => { if (busy) event.preventDefault() }}>
        <div className="pr-6">
          <DialogTitle className="text-lg font-semibold">{title}</DialogTitle>
          <DialogDescription className="mt-1 text-sm text-muted-foreground">{description}</DialogDescription>
        </div>
        {children}
      </DialogContent>
    </Dialog>
  )
}

export function FreshRecord<T>({ query, loadingLabel, close, restoreFocus, children }: {
  query: UseQueryResult<T>; loadingLabel: string; close: () => void; restoreFocus: (event: Event) => void
  children: (record: T) => ReactNode
}) {
  const [record, setRecord] = useState<T>()
  if (record === undefined && query.isFetchedAfterMount && query.isSuccess) setRecord(query.data)
  if (record !== undefined) return children(record)
  return (
    <ManagementDialog title={loadingLabel} description="Retrieving the latest record." close={close} restoreFocus={restoreFocus}>
      {query.isError ? <ErrorState message={managementError(query.error)} onRetry={() => void query.refetch()} />
        : <LoadingState label={loadingLabel} />}
    </ManagementDialog>
  )
}

