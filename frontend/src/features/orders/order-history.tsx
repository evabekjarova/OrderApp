import { useQuery } from '@tanstack/react-query'
import { History } from 'lucide-react'

import { EmptyState, ErrorState, LoadingState } from '@/components/shared/page-state'
import { Dialog, DialogContent, DialogDescription, DialogTitle } from '@/components/ui/dialog'

import { orderHistoryQuery } from './order-api'
import { OrderStatusBadge } from './order-status'
import type { OrderDetail } from './order-types'
import { formatTimestamp, orderErrorMessage, statusLabels } from './order-utils'

export function OrderHistory({ order, close, restoreFocus }: {
  order: OrderDetail; close: () => void; restoreFocus: (event: Event) => void
}) {
  const query = useQuery(orderHistoryQuery(order.id))

  return (
    <Dialog open onOpenChange={open => { if (!open) close() }}>
      <DialogContent onCloseAutoFocus={restoreFocus}>
        <div>
          <DialogTitle className="text-lg font-semibold">Status history</DialogTitle>
          <DialogDescription className="mt-1 text-sm text-muted-foreground">{order.orderNumber}</DialogDescription>
        </div>
        {query.isPending && <LoadingState label="Loading status history" />}
        {query.isError && <ErrorState message={orderErrorMessage(query.error)} onRetry={() => void query.refetch()} />}
        {query.isSuccess && (query.data.length ? (
          <ol className="divide-y rounded-lg border">
            {query.data.map(entry => (
              <li key={entry.id} className="grid gap-1 px-4 py-3">
                <div className="flex flex-wrap items-center justify-between gap-2">
                  <span className="flex items-center gap-2 text-sm">
                    {entry.fromStatus && <span className="text-muted-foreground">{statusLabels[entry.fromStatus]} →</span>}
                    <OrderStatusBadge status={entry.toStatus} />
                  </span>
                  <time className="text-xs text-muted-foreground" dateTime={entry.changedAt + 'Z'}>{formatTimestamp(entry.changedAt)}</time>
                </div>
                {entry.reason && <p className="text-sm break-words">{entry.reason}</p>}
              </li>
            ))}
          </ol>
        ) : <EmptyState icon={History} title="No status changes recorded" />)}
      </DialogContent>
    </Dialog>
  )
}
