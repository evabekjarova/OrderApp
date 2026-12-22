import { ChevronLeft, ChevronRight, ClipboardList, Copy, ListOrdered } from 'lucide-react'
import type { ReactNode } from 'react'

import { EmptyState } from '@/components/shared/page-state'
import { Button } from '@/components/ui/button'
import { Card, CardContent, CardHeader, CardTitle } from '@/components/ui/card'
import { Table, TableBody, TableCell, TableHead, TableHeader, TableRow } from '@/components/ui/table'
import { cn } from '@/lib/utils'
import type { PageResponse } from '@/types/api'

import { selectClass } from './order-fields'
import { OrderStatusBadge } from './order-status'
import type { OrderSummary } from './order-types'
import { formatDate, formatMoney } from './order-utils'

export function OrdersMaster({ page, selectedId, recent, onSelect, onCopy, onPage, onPageSize, pageSize, filters, state }: {
  page?: PageResponse<OrderSummary>
  selectedId: number | null
  recent: OrderSummary | null
  onSelect: (id: number) => void
  onCopy: (order: OrderSummary) => void
  onPage: (pageNumber: number) => void
  onPageSize: (size: number) => void
  pageSize: number
  filters: ReactNode
  state?: ReactNode
}) {
  const currentPage = page?.pageNumber ?? 0
  const pages = page?.totalPages ?? 0

  return (
    <Card aria-labelledby="order-list-title">
      <CardHeader>
        <ClipboardList aria-hidden="true" className="size-[18px] text-muted-foreground" />
        <CardTitle id="order-list-title">Order list</CardTitle>
      </CardHeader>
      {filters}
      {recent && (
        <p role="status" className="border-t bg-accent px-5 py-2 text-sm text-accent-foreground sm:px-6">
          Newly created order <strong>{recent.orderNumber}</strong> is selected. It is outside the current results page.
        </p>
      )}
      {state ?? (
        <>
          <div className="max-h-64 overflow-auto" role="region" aria-label="Scrollable order list" tabIndex={0}>
            <Table aria-labelledby="order-list-title" className="min-w-180">
              <TableHeader className="sticky top-0 z-10 bg-muted">
                <TableRow>
                  <TableHead>Order number</TableHead><TableHead>Order date</TableHead><TableHead>Customer</TableHead>
                  <TableHead>Status</TableHead><TableHead className="text-right">Items</TableHead>
                  <TableHead className="text-right">Total (EUR)</TableHead><TableHead className="text-right">Actions</TableHead>
                </TableRow>
              </TableHeader>
              <TableBody>
                {page?.content.map(order => {
                  const selected = order.id === selectedId
                  return (
                    <TableRow key={order.id} onClick={() => onSelect(order.id)}
                      className={cn('cursor-pointer hover:bg-muted/75', selected && 'bg-accent hover:bg-accent')}>
                      <TableCell className={cn('whitespace-nowrap', selected && 'shadow-[inset_3px_0_var(--primary)]')}>
                        <button type="button" aria-pressed={selected}
                          className="rounded text-left font-semibold text-accent-foreground hover:underline"
                          onClick={event => { event.stopPropagation(); onSelect(order.id) }}>
                          {order.orderNumber}
                        </button>
                      </TableCell>
                      <TableCell className="whitespace-nowrap">{formatDate(order.orderDate)}</TableCell>
                      <TableCell>{order.customerName}</TableCell>
                      <TableCell><OrderStatusBadge status={order.status} /></TableCell>
                      <TableCell className="text-right tabular-nums">{order.itemCount}</TableCell>
                      <TableCell className="text-right whitespace-nowrap tabular-nums">{formatMoney(order.totalAmount)}</TableCell>
                      <TableCell className="py-1 text-right">
                        <Button size="icon" variant="ghost" className="size-8" title="Copy order"
                          aria-label={'Copy ' + order.orderNumber}
                          onClick={event => { event.stopPropagation(); onCopy(order) }}><Copy aria-hidden="true" /></Button>
                      </TableCell>
                    </TableRow>
                  )
                })}
              </TableBody>
            </Table>
          </div>
          {!page?.content.length && <CardContent>
            <EmptyState icon={ListOrdered} title="No orders found" description="Change the filters or create a new order." />
          </CardContent>}
        </>
      )}
      <div className="flex flex-wrap items-center justify-between gap-3 border-t px-5 py-3 text-sm sm:px-6">
        <p className="text-muted-foreground" aria-live="polite">
          {page ? `${page.totalElements} ${page.totalElements === 1 ? 'order' : 'orders'} · Page ${pages ? currentPage + 1 : 0} of ${pages}` : 'Page results'}
        </p>
        <div className="flex flex-wrap items-center gap-2">
          <label className="flex items-center gap-2 text-muted-foreground">
            Rows per page
            <select className={cn(selectClass, 'h-8 w-auto text-foreground')} value={pageSize}
              onChange={event => onPageSize(Number(event.target.value))}>
              {[10, 20, 50, 100].map(size => <option key={size} value={size}>{size}</option>)}
            </select>
          </label>
          <Button className="h-8" variant="outline" disabled={!page || currentPage <= 0}
            onClick={() => onPage(currentPage - 1)}><ChevronLeft aria-hidden="true" />Previous</Button>
          <Button className="h-8" variant="outline" disabled={!page || currentPage + 1 >= pages}
            onClick={() => onPage(currentPage + 1)}>Next<ChevronRight aria-hidden="true" /></Button>
        </div>
      </div>
    </Card>
  )
}
