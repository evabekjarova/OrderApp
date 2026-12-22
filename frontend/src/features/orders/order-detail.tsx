import { Copy, FileText, History, Pencil, Plus, Trash2 } from 'lucide-react'
import type { ReactNode } from 'react'

import { EmptyState } from '@/components/shared/page-state'
import { Button } from '@/components/ui/button'
import { Card, CardContent, CardHeader, CardTitle } from '@/components/ui/card'
import { Separator } from '@/components/ui/separator'
import { Table, TableBody, TableCell, TableHead, TableHeader, TableRow } from '@/components/ui/table'

import type { OrderAction } from './order-dialog'
import { OrderStatusBadge } from './order-status'
import type { OrderDetail } from './order-types'
import { formatDate, formatMoney, statusTransitions, transitionLabels } from './order-utils'

export function OrderDetailPanel({ order, state, onAction, showHistory }: {
  order?: OrderDetail
  state?: ReactNode
  onAction: (action: OrderAction) => void
  showHistory: () => void
}) {
  const draft = order?.status === 'DRAFT'

  return (
    <Card aria-labelledby="order-details-title">
      <CardHeader className="flex-wrap justify-between gap-y-2">
        <div className="flex items-center gap-3">
          <FileText aria-hidden="true" className="size-[18px] text-muted-foreground" />
          <CardTitle id="order-details-title">Order details</CardTitle>
        </div>
        {order && (
          <div className="flex flex-wrap gap-2">
            <Button variant="outline" onClick={showHistory}><History aria-hidden="true" />Status history</Button>
            <Button variant="outline" onClick={() => onAction({ kind: 'copy', order })}><Copy aria-hidden="true" />Copy order</Button>
            {draft && <>
              <Button variant="outline" onClick={() => onAction({ kind: 'update', order })}><Pencil aria-hidden="true" />Edit order</Button>
              <Button variant="ghost" className="text-destructive" onClick={() => onAction({ kind: 'delete', order })}>
                <Trash2 aria-hidden="true" />Delete draft
              </Button>
            </>}
          </div>
        )}
      </CardHeader>
      <Separator />
      {state ?? (order ? (
        <>
          <CardContent className="grid gap-4 py-4 sm:grid-cols-2 lg:grid-cols-4">
            <dl className="contents text-sm">
              <div>
                <dt className="text-xs font-semibold text-muted-foreground">Order number</dt>
                <dd className="mt-1 font-semibold">{order.orderNumber}</dd>
                <dd className="mt-2"><OrderStatusBadge status={order.status} /></dd>
              </div>
              <div>
                <dt className="text-xs font-semibold text-muted-foreground">Customer</dt>
                <dd className="mt-1 font-semibold">{order.customerName}</dd>
                {order.customerEmail && <dd className="break-words text-muted-foreground">{order.customerEmail}</dd>}
                {order.customerBillingAddress && <dd className="text-muted-foreground">{order.customerBillingAddress}</dd>}
              </div>
              <div>
                <dt className="text-xs font-semibold text-muted-foreground">Order date</dt>
                <dd className="mt-1"><time dateTime={order.orderDate}>{formatDate(order.orderDate)}</time></dd>
              </div>
              <div>
                <dt className="text-xs font-semibold text-muted-foreground">Note</dt>
                <dd className="mt-1 wrap-anywhere whitespace-pre-wrap">{order.note || '—'}</dd>
              </div>
            </dl>
            {statusTransitions[order.status].length > 0 && (
              <div className="flex flex-wrap items-center gap-2 sm:col-span-2 lg:col-span-4">
                {statusTransitions[order.status].map(target => (
                  <Button key={target} variant={target === 'CANCELLED' ? 'outline' : 'default'}
                    disabled={target === 'CONFIRMED' && !order.items.length}
                    onClick={() => onAction({ kind: 'transition', order, target })}>
                    {transitionLabels[target]}
                  </Button>
                ))}
                {draft && order.items.length === 0 && <p className="text-xs text-muted-foreground">Add an item before confirming.</p>}
              </div>
            )}
          </CardContent>
          <div className="flex items-center justify-between gap-3 border-t px-5 py-3 sm:px-6">
            <h3 id="order-items-title" className="text-sm font-semibold">Order items</h3>
            {draft && <Button variant="outline" onClick={() => onAction({ kind: 'add-item', order })}>
              <Plus aria-hidden="true" />Add item
            </Button>}
          </div>
          <div className="overflow-x-auto">
            <Table aria-labelledby="order-items-title" className="min-w-140">
              <TableHeader>
                <TableRow>
                  <TableHead>Product</TableHead><TableHead className="text-right">Quantity</TableHead>
                  <TableHead className="text-right">Unit price</TableHead><TableHead className="text-right">Line total</TableHead>
                  {draft && <TableHead className="text-right">Actions</TableHead>}
                </TableRow>
              </TableHeader>
              <TableBody>
                {order.items.map(item => (
                  <TableRow key={item.id}>
                    <TableCell>{item.productName}</TableCell>
                    <TableCell className="text-right tabular-nums">{item.quantity}</TableCell>
                    <TableCell className="text-right whitespace-nowrap tabular-nums">{formatMoney(item.unitPrice)}</TableCell>
                    <TableCell className="text-right whitespace-nowrap tabular-nums">{formatMoney(item.lineTotal)}</TableCell>
                    {draft && <TableCell className="py-1 text-right whitespace-nowrap">
                      <Button variant="ghost" size="icon" className="size-8" title="Edit item" aria-label={'Edit ' + item.productName}
                        onClick={() => onAction({ kind: 'edit-item', order, item })}><Pencil aria-hidden="true" /></Button>
                      <Button variant="ghost" size="icon" className="size-8 text-destructive" title="Remove item"
                        aria-label={'Remove ' + item.productName} onClick={() => onAction({ kind: 'delete-item', order, item })}>
                        <Trash2 aria-hidden="true" />
                      </Button>
                    </TableCell>}
                  </TableRow>
                ))}
              </TableBody>
            </Table>
          </div>
          {!order.items.length && <p className="px-5 py-4 text-sm text-muted-foreground sm:px-6">This order has no items.</p>}
          <div className="flex justify-end gap-5 border-t px-5 py-3 text-sm font-semibold sm:px-6">
            <span>Order total</span><span className="tabular-nums">{formatMoney(order.totalAmount)}</span>
          </div>
        </>
      ) : <CardContent><EmptyState icon={FileText} title="No order selected" description="Select an order to view its information and items." /></CardContent>)}
    </Card>
  )
}
