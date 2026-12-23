import { queryOptions, type QueryClient } from '@tanstack/react-query'

import { productKeys, type ProductDetail } from '@/features/products/product-api'
import { apiRequest, requireJson } from '@/lib/api-client'
import type { PageResponse } from '@/types/api'

export const movementLabels = {
  INITIAL_STOCK: 'Initial stock',
  RESTOCK: 'Restock',
  ORDER_DEDUCTION: 'Order deduction',
  ORDER_RESTORE: 'Order restoration',
  ADJUSTMENT: 'Manual adjustment',
}

export type MovementType = keyof typeof movementLabels

export interface StockMovement {
  id: number
  productId: number
  orderId: number | null
  movementType: MovementType
  quantityDelta: number
  balanceBefore: number
  balanceAfter: number
  reason: string | null
  occurredAt: string
}

interface MovementFilters {
  movementType: MovementType | ''
  fromTime: string
  toTime: string
  timeZone?: string
  direction: 'ASC' | 'DESC'
  pageNumber: number
  pageSize: number
}

export const movementKeys = {
  all: ['inventory', 'movements'] as const,
  product: (id: number) => ['inventory', 'movements', id] as const,
}

export function movementQuery(productId: number, filters: MovementFilters) {
  return queryOptions({
    queryKey: [...movementKeys.product(productId), filters],
    queryFn: ({ signal }) => requireJson(apiRequest<PageResponse<StockMovement>>('/stock-movements', {
      query: { ...filters, productId, sortBy: 'OCCURRED_AT', movementType: filters.movementType || undefined,
        fromTime: filters.fromTime || undefined, toTime: filters.toTime || undefined },
      signal,
    })),
  })
}

export type StockOperation =
  | { kind: 'restock'; quantity: number }
  | { kind: 'adjust'; quantityDelta: number; reason: string }

export function changeProductStock(id: number, expectedVersion: number, operation: StockOperation) {
  const endpoint = operation.kind === 'restock' ? 'restock' : 'stock-adjustments'
  const fields = operation.kind === 'restock' ? { quantity: operation.quantity }
    : { quantityDelta: operation.quantityDelta, reason: operation.reason }
  return requireJson(apiRequest<ProductDetail>(`/products/${id}/${endpoint}`, {
    method: 'POST', body: { ...fields, expectedVersion },
  }))
}

export async function refreshInventory(cache: QueryClient, productId?: number) {
  await Promise.all([
    cache.invalidateQueries({ queryKey: productKeys.all }),
    cache.invalidateQueries({ queryKey: productId === undefined ? movementKeys.all : movementKeys.product(productId) }),
  ])
}
