import { ApiError } from '@/lib/api-client'
export { formatDate, formatMoney, formatTimestamp } from '@/lib/format'

import type { OrderDetail, OrderFilters, OrderStatus, OrderSummary } from './order-types'

export const initialFilters: OrderFilters = {
  search: '', status: '', customerId: null, fromDate: '', toDate: '', sortBy: 'ORDER_DATE',
  direction: 'DESC', pageNumber: 0, pageSize: 20,
}

export const statusLabels: Record<OrderStatus, string> = {
  DRAFT: 'Draft', CONFIRMED: 'Confirmed', PROCESSING: 'Processing', SHIPPED: 'Shipped',
  DELIVERED: 'Delivered', CANCELLED: 'Cancelled',
}

export const transitionLabels: Record<OrderStatus, string> = {
  DRAFT: 'Create draft', CONFIRMED: 'Confirm order', PROCESSING: 'Start processing',
  SHIPPED: 'Mark as shipped', DELIVERED: 'Mark as delivered', CANCELLED: 'Cancel order',
}

export const statusTransitions: Record<OrderStatus, readonly OrderStatus[]> = {
  DRAFT: ['CONFIRMED', 'CANCELLED'],
  CONFIRMED: ['PROCESSING', 'CANCELLED'],
  PROCESSING: ['SHIPPED', 'CANCELLED'],
  SHIPPED: ['DELIVERED'],
  DELIVERED: [],
  CANCELLED: [],
}

const orderDateFormat = new Intl.DateTimeFormat('en-GB', {
  timeZone: 'Europe/Skopje', calendar: 'iso8601', numberingSystem: 'latn',
  year: 'numeric', month: '2-digit', day: '2-digit',
})

export function orderBusinessDate(now = new Date()) {
  const parts = Object.fromEntries(orderDateFormat.formatToParts(now).map(({ type, value }) => [type, value]))
  return [parts.year.padStart(4, '0'), parts.month, parts.day].join('-')
}

export function orderSummary(detail: OrderDetail): OrderSummary {
  return { ...detail, itemCount: detail.items.length }
}

export function orderErrorMessage(error: unknown) {
  if (!(error instanceof ApiError)) return 'Something went wrong. Please try again.'
  if (error.code === 'VERSION_CONFLICT') {
    return 'This order changed while you were working. The latest data has been requested. Close and reopen this action to review the changes.'
  }
  if (error.status === 404) return 'This order or related record is no longer available.'
  if (error.code === 'TRANSIENT_LOCK_CONFLICT') return 'This order is busy. Please try again shortly.'
  if (error.code === 'DATA_INTEGRITY_CONFLICT') return 'The change conflicts with existing data. Check for a duplicate product or a changed record.'
  if (error.kind === 'network') return 'Could not connect to the server. Check your connection and try again.'
  if (error.detail && (error.code === 'VALIDATION_ERROR' || error.code === 'BUSINESS_RULE_VIOLATION'
    || error.code === 'INSUFFICIENT_STOCK' || error.code === 'INVALID_INVENTORY_OPERATION')) return error.detail
  return 'The server could not complete this request. Please try again.'
}
