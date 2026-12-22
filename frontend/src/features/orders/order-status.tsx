import { Badge } from '@/components/ui/badge'

import type { OrderStatus } from './order-types'
import { statusLabels } from './order-utils'

const variants = {
  DRAFT: 'neutral', CONFIRMED: 'default', PROCESSING: 'warning',
  SHIPPED: 'default', DELIVERED: 'success', CANCELLED: 'destructive',
} as const

export function OrderStatusBadge({ status }: { status: OrderStatus }) {
  return <Badge variant={variants[status]}>{statusLabels[status]}</Badge>
}
