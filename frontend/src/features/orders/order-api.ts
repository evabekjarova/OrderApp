import { queryOptions } from '@tanstack/react-query'

import { apiRequest, requireJson } from '@/lib/api-client'
import type { PageResponse } from '@/types/api'

import type { OrderCommand, OrderDetail, OrderFilters, OrderHistoryEntry, OrderSummary } from './order-types'

export const orderKeys = {
  lists: ['orders', 'list'] as const,
  list: (filters: OrderFilters) => ['orders', 'list', filters] as const,
  detail: (id: number) => ['orders', 'detail', id] as const,
  history: (id: number) => ['orders', 'history', id] as const,
}

export function orderListQuery(filters: OrderFilters) {
  return queryOptions({
    queryKey: orderKeys.list(filters),
    queryFn: ({ signal }) => requireJson(apiRequest<PageResponse<OrderSummary>>('/orders', {
      query: { ...filters, search: filters.search || undefined, status: filters.status || undefined,
        fromDate: filters.fromDate || undefined, toDate: filters.toDate || undefined },
      signal,
    })),
  })
}

export function orderDetailQuery(id: number) {
  return queryOptions({
    queryKey: orderKeys.detail(id),
    staleTime: 0,
    queryFn: ({ signal }) => requireJson(apiRequest<OrderDetail>(`/orders/${id}`, { signal })),
  })
}

export function orderHistoryQuery(id: number) {
  return queryOptions({
    queryKey: orderKeys.history(id),
    queryFn: ({ signal }) => requireJson(apiRequest<OrderHistoryEntry[]>(`/orders/${id}/status-history`, { signal })),
  })
}

export async function submitOrder(command: OrderCommand): Promise<OrderDetail | undefined> {
  switch (command.kind) {
    case 'create':
      return requireJson(apiRequest<OrderDetail>('/orders', { method: 'POST', body: command.body }))
    case 'update':
      return requireJson(apiRequest<OrderDetail>(`/orders/${command.id}`, {
        method: 'PUT', body: { ...command.body, expectedVersion: command.version },
      }))
    case 'delete':
      await apiRequest(`/orders/${command.id}`, { method: 'DELETE', query: { expectedVersion: command.version } })
      return undefined
    case 'copy':
      return requireJson(apiRequest<OrderDetail>(`/orders/${command.id}/copy`, {
        method: 'POST', body: { orderDate: command.orderDate },
      }))
    case 'add-item':
    case 'edit-item': {
      const path = `/orders/${command.id}/items` as const
      return requireJson(apiRequest<OrderDetail>(command.kind === 'add-item' ? path : `${path}/${command.itemId}`, {
        method: command.kind === 'add-item' ? 'POST' : 'PUT',
        body: { ...command.body, expectedOrderVersion: command.version },
      }))
    }
    case 'delete-item':
      return requireJson(apiRequest<OrderDetail>(`/orders/${command.id}/items/${command.itemId}`, {
        method: 'DELETE', query: { expectedOrderVersion: command.version },
      }))
    case 'transition':
      return requireJson(apiRequest<OrderDetail>(`/orders/${command.id}/status-transitions`, {
        method: 'POST', body: {
          targetStatus: command.targetStatus, expectedVersion: command.version, reason: command.reason,
        },
      }))
  }
}
