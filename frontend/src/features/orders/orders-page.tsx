import { useQuery, useQueryClient } from '@tanstack/react-query'
import { Plus } from 'lucide-react'
import { lazy, Suspense, useEffect, useRef, useState } from 'react'
import { useSearchParams } from 'react-router'

import { PageHeader } from '@/components/layout/page-header'
import { ErrorState, LoadingState } from '@/components/shared/page-state'
import { Button } from '@/components/ui/button'
import { useDebouncedValue } from '@/hooks/use-debounced-value'
import { ApiError } from '@/lib/api-client'

import { orderDetailQuery, orderKeys, orderListQuery } from './order-api'
import { OrderDetailPanel } from './order-detail'
import type { OrderAction } from './order-dialog'
import { OrdersFilters } from './order-filters'
import { OrderHistory } from './order-history'
import { orderFilterDateError } from './order-schemas'
import type { OrderDetail, OrderFilters, OrderSummary } from './order-types'
import { initialFilters, orderBusinessDate, orderErrorMessage, orderSummary } from './order-utils'
import { OrdersMaster } from './orders-master'
import { useOrderMutation } from './use-order-mutation'

const OrderDialog = lazy(() => import('./order-dialog').then(module => ({ default: module.OrderDialog })))

function chooseOrder(
  requested: number | null, recent: OrderSummary | null, orders: OrderSummary[],
): number | null {
  if (requested !== null && (recent?.id === requested || orders.some(order => order.id === requested))) return requested
  return orders[0]?.id ?? null
}

export function OrdersPage() {
  const cache = useQueryClient()
  const [params, setParams] = useSearchParams()
  const rawCustomerId = params.get('customerId') ?? ''
  const parsedCustomerId = Number(rawCustomerId)
  const customerId = /^\d+$/.test(rawCustomerId) && Number.isSafeInteger(parsedCustomerId) && parsedCustomerId > 0
    ? parsedCustomerId : null
  const [filters, setFilters] = useState(() => ({ ...initialFilters, customerId }))
  const [requested, setRequested] = useState<number | null>(null)
  const [recent, setRecent] = useState<OrderSummary | null>(null)
  const [action, setAction] = useState<OrderAction | null>(null)
  const [history, setHistory] = useState<OrderDetail | null>(null)
  const createButton = useRef<HTMLButtonElement>(null)
  const opener = useRef<HTMLElement | null>(null)

  if (filters.customerId !== customerId) {
    setFilters({ ...filters, customerId, pageNumber: 0 })
    setRequested(null)
    setRecent(null)
  }

  const search = useDebouncedValue(filters.search.trim())
  const searchPending = filters.search.trim() !== search
  const latestDate = orderBusinessDate()
  const fromDateError = orderFilterDateError(filters.fromDate, latestDate, 'From date')
  const toDateError = orderFilterDateError(filters.toDate, latestDate, 'To date')
    ?? (!fromDateError && filters.fromDate && filters.toDate && filters.fromDate > filters.toDate
      ? 'To date must be on or after From date.' : undefined)
  const invalidRange = Boolean(fromDateError || toDateError)
  const list = useQuery({ ...orderListQuery({ ...filters, search }), enabled: !invalidRange && !searchPending })
  const page = invalidRange || searchPending ? undefined : list.data
  const orders = page?.content ?? []
  const selectedId = chooseOrder(requested, recent, orders)
  const detail = useQuery({ ...orderDetailQuery(selectedId ?? 0), enabled: selectedId !== null })
  const missing = detail.error instanceof ApiError && detail.error.status === 404
  const order = selectedId !== null && !missing ? detail.data : undefined
  const pinned = recent?.id === selectedId && !orders.some(row => row.id === selectedId) ? recent : null

  useEffect(() => {
    if (missing) void cache.invalidateQueries({ queryKey: orderKeys.lists })
  }, [cache, missing, selectedId])

  if (page && page.pageNumber === filters.pageNumber && filters.pageNumber > 0 && filters.pageNumber >= page.totalPages) {
    // A concurrent removal can leave the currently requested page outside the result range.
    setFilters({ ...filters, pageNumber: Math.max(0, page.totalPages - 1) })
  }

  const mutation = useOrderMutation((command, saved) => {
    if (saved && (command.kind === 'create' || command.kind === 'copy')) {
      setRecent(orderSummary(saved))
      setRequested(saved.id)
    }
    if (command.kind === 'delete') {
      setRecent(current => current?.id === command.id ? null : current)
      setRequested(current => current === command.id ? null : current)
    }
  })

  function changeFilters(update: Partial<OrderFilters>) {
    setFilters(current => ({ ...current, pageNumber: 0, ...update }))
    setRequested(null)
    setRecent(null)
  }

  function rememberOpener() {
    opener.current = document.activeElement instanceof HTMLElement ? document.activeElement : null
  }

  function showAction(next: OrderAction) {
    rememberOpener()
    setAction(next)
  }

  function restoreFocus(event: Event) {
    event.preventDefault()
    const target = opener.current
    if (target?.isConnected && !target.matches(':disabled')) target.focus()
    else createButton.current?.focus()
  }

  const masterState = invalidRange ? <p className="px-5 py-5 text-sm text-muted-foreground">Correct the date range to view orders.</p>
    : searchPending || list.isPending ? <LoadingState label="Loading orders" />
    : list.isError && !page ? <div className="p-5"><ErrorState message={orderErrorMessage(list.error)} onRetry={() => void list.refetch()} /></div>
    : undefined

  const detailState = selectedId !== null && (detail.isPending
    ? <LoadingState label="Loading order details" />
    : detail.isError && (!order || missing) ? <div className="p-5">
        <ErrorState message={orderErrorMessage(detail.error)} onRetry={() => {
          if (missing && pinned) { setRecent(null); setRequested(null) }
          else void detail.refetch()
        }} />
      </div> : undefined)

  return (
    <>
      <PageHeader title="Orders" description="Review customer orders and their line items."
        actions={<Button ref={createButton} onClick={() => showAction({ kind: 'create' })}><Plus aria-hidden="true" />New order</Button>} />
      <div className="grid gap-5">
        <OrdersMaster
          page={page} selectedId={selectedId} recent={pinned} pageSize={filters.pageSize} state={masterState}
          onSelect={id => { setRequested(id); setRecent(null) }}
          onCopy={row => showAction({ kind: 'copy', order: row })}
          onPage={pageNumber => changeFilters({ pageNumber })}
          onPageSize={pageSize => changeFilters({ pageSize })}
          filters={<OrdersFilters
            filters={filters} latestDate={latestDate} fromDateError={fromDateError} toDateError={toDateError}
            change={changeFilters}
            clear={() => {
              if (params.has('customerId')) {
                const next = new URLSearchParams(params)
                next.delete('customerId')
                setParams(next, { replace: true })
              }
              changeFilters({ ...initialFilters, pageSize: filters.pageSize })
            }}
          />}
        />
        <OrderDetailPanel order={order} state={detailState || undefined} onAction={showAction}
          showHistory={() => { if (order) { rememberOpener(); setHistory(order) } }} />
      </div>
      {action && (
        <Suspense fallback={<span role="status" className="sr-only">Opening order form</span>}>
          <OrderDialog action={action} close={() => setAction(null)} restoreFocus={restoreFocus}
            submit={async command => { await mutation.mutateAsync(command) }} />
        </Suspense>
      )}
      {history && <OrderHistory order={history} close={() => setHistory(null)} restoreFocus={restoreFocus} />}
    </>
  )
}
