import { useQueries, useQuery, useQueryClient } from '@tanstack/react-query'
import { Archive, Eye, Pencil, Plus, RotateCcw } from 'lucide-react'
import { useRef, useState } from 'react'

import { PageHeader } from '@/components/layout/page-header'
import { ConfirmationDialog } from '@/components/shared/confirmation-dialog'
import { FreshRecord, ManagementDialog, RowActions } from '@/components/shared/management-dialog'
import { ArchiveBadge, ListControls, PagedTable, type SortChoices } from '@/components/shared/management-table'
import { Button } from '@/components/ui/button'
import { Card } from '@/components/ui/card'
import { Skeleton } from '@/components/ui/skeleton'
import { TableCell, TableRow } from '@/components/ui/table'
import { useDialogFocus } from '@/hooks/use-dialog-focus'
import { useManagementList } from '@/hooks/use-management-list'
import { managementError } from '@/lib/management-error'

import { customerDetailQuery, customerKeys, customerListQuery, setCustomerArchived,
  type CustomerDetail, type CustomerSort } from './customer-api'
import { CustomerFormDialog } from './customer-create-dialog'

const sorts: SortChoices<CustomerSort> = {
  NAME: { label: 'Customer name', asc: 'A–Z', desc: 'Z–A' },
  CUSTOMER_NUMBER: { label: 'Customer number', asc: 'Lowest first', desc: 'Highest first' },
  EMAIL: { label: 'Email', asc: 'A–Z', desc: 'Z–A' },
  PHONE: { label: 'Phone', asc: 'Lowest first', desc: 'Highest first' },
}

type CustomerAction = 'view' | 'edit' | 'archive' | 'reactivate'

export function CustomersPage() {
  const list = useManagementList<CustomerSort>('NAME')
  const query = useQuery({ ...customerListQuery(list.query), enabled: !list.waiting })
  const [selection, setSelection] = useState<{ id: number; action: CustomerAction }>()
  const [creating, setCreating] = useState(false)
  const createButton = useRef<HTMLButtonElement>(null)
  const focus = useDialogFocus(createButton)
  const rows = list.waiting ? [] : query.data?.content ?? []
  const details = useQueries({ queries: rows.map(row => customerDetailQuery(row.id)) })

  const show = (id: number, action: CustomerAction, trigger: HTMLElement | null) => {
    focus.remember(trigger)
    setSelection({ id, action })
  }

  return (
    <>
      <PageHeader title="Customers" description="Manage customer contact and billing information."
        actions={<Button ref={createButton} onClick={event => {
          focus.remember(event.currentTarget)
          setCreating(true)
        }}><Plus aria-hidden="true" />New customer</Button>} />
      <Card aria-label="Customer directory">
        <ListControls {...list} sorts={sorts} searchLabel="Search customers"
          searchPlaceholder="Search by name, number, email or phone..." maxSearch={254} />
        <PagedTable
          label="Customers" columns={['Customer number', 'Name', 'Email', 'Phone', 'Billing address', 'Status', { label: 'Actions', align: 'right' }]}
          page={list.waiting ? undefined : query.data} pending={list.waiting || query.isPending}
          error={query.isError ? managementError(query.error) : undefined} retry={() => void query.refetch()}
          empty="No customers found" pageNumber={list.state.pageNumber} pageSize={list.state.pageSize}
          changePage={pageNumber => list.change({ pageNumber })} changeSize={pageSize => list.change({ pageSize })}
          row={row => {
            const detail = details[rows.indexOf(row)]
            const archived = row.archivedAt !== null
            const emailAt = row.email.lastIndexOf('@')
            return <TableRow key={row.id}>
              <TableCell className="whitespace-nowrap text-muted-foreground">{row.customerNumber}</TableCell>
              <TableCell className="min-w-36 wrap-anywhere font-semibold">{row.name}</TableCell>
              <TableCell className="min-w-32 wrap-anywhere">
                {emailAt > 0 ? <>{row.email.slice(0, emailAt)}<wbr />{row.email.slice(emailAt)}</> : row.email}
              </TableCell>
              <TableCell className="whitespace-nowrap">{row.phone}</TableCell>
              <TableCell>
                {detail?.isPending ? <Skeleton className="h-4 w-24" /> : (
                  <button type="button" className="block max-w-48 truncate rounded text-left text-accent-foreground hover:underline"
                    title={detail?.data?.billingAddress} onClick={event => show(row.id, 'view', event.currentTarget)}>
                    {detail?.data?.billingAddress ?? 'View address'}
                  </button>
                )}
              </TableCell>
              <TableCell><ArchiveBadge archived={archived} /></TableCell>
              <TableCell className="py-1 text-right">
                <RowActions name={row.name} items={[
                  { label: 'View details', icon: Eye, select: trigger => show(row.id, 'view', trigger) },
                  { label: 'Edit customer', icon: Pencil, select: trigger => show(row.id, 'edit', trigger) },
                  { label: archived ? 'Reactivate customer' : 'Archive customer', icon: archived ? RotateCcw : Archive,
                    select: trigger => show(row.id, archived ? 'reactivate' : 'archive', trigger) },
                ]} />
              </TableCell>
            </TableRow>
          }}
        />
      </Card>
      {creating && <CustomerFormDialog close={() => setCreating(false)} restoreFocus={event => focus.restore(event)} />}
      {selection && <CustomerRecordAction {...selection} close={() => setSelection(undefined)} restoreFocus={event => focus.restore(event)} />}
    </>
  )
}

function CustomerRecordAction({ id, action, close, restoreFocus }: {
  id: number; action: CustomerAction; close: () => void; restoreFocus: (event: Event) => void
}) {
  const query = useQuery({ ...customerDetailQuery(id), staleTime: 0 })
  const cache = useQueryClient()
  const refresh = () => cache.invalidateQueries({ queryKey: customerKeys.all })
  return (
    <FreshRecord query={query} loadingLabel="Loading customer" close={close} restoreFocus={restoreFocus}>
      {customer => {
        if (action === 'view') return <CustomerDetails customer={customer} close={close} restoreFocus={restoreFocus} />
        if (action === 'edit') return <CustomerFormDialog initial={customer} close={close} restoreFocus={restoreFocus} />
        const archive = action === 'archive'
        const label = archive ? 'Archive customer' : 'Reactivate customer'
        return (
          <ConfirmationDialog title={label} confirm={label}
            description={archive
              ? `Archive ${customer.name}? Customers in the archive are unavailable for new order selection. Historical orders retain their customer information.`
              : `Make ${customer.name} available for new orders again?`}
            success={archive ? 'Customer archived.' : 'Customer reactivated.'}
            execute={() => setCustomerArchived(customer.id, archive, customer.version)}
            onSaved={() => { void refresh(); close() }} onConflict={refresh} close={close} restoreFocus={restoreFocus}
          />
        )
      }}
    </FreshRecord>
  )
}

function CustomerDetails({ customer, close, restoreFocus }: {
  customer: CustomerDetail; close: () => void; restoreFocus: (event: Event) => void
}) {
  return (
    <ManagementDialog title={customer.name} description={customer.customerNumber} close={close} restoreFocus={restoreFocus}>
      <dl className="grid gap-3 text-sm">
        <div><dt className="font-semibold">Email</dt><dd className="wrap-anywhere">{customer.email}</dd></div>
        <div><dt className="font-semibold">Phone</dt><dd>{customer.phone}</dd></div>
        <div><dt className="font-semibold">Billing address</dt><dd className="wrap-anywhere whitespace-pre-wrap">{customer.billingAddress}</dd></div>
        <div><dt className="mb-1 font-semibold">Status</dt><dd><ArchiveBadge archived={customer.archivedAt !== null} /></dd></div>
      </dl>
      <Button className="justify-self-end" variant="outline" onClick={close}>Close</Button>
    </ManagementDialog>
  )
}
