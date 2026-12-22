import type { MoneyAmount } from '@/types/api'

export const orderStatuses = ['DRAFT', 'CONFIRMED', 'PROCESSING', 'SHIPPED', 'DELIVERED', 'CANCELLED'] as const
export type OrderStatus = typeof orderStatuses[number]

export const orderSorts = {
  ORDER_DATE: 'Order date',
  CUSTOMER_NAME: 'Customer',
  ITEM_COUNT: 'Item count',
  TOTAL_AMOUNT: 'Total amount',
}

export interface OrderFilters {
  search: string
  status: OrderStatus | ''
  customerId: number | null
  fromDate: string
  toDate: string
  sortBy: keyof typeof orderSorts
  direction: 'ASC' | 'DESC'
  pageNumber: number
  pageSize: number
}

export interface OrderSummary {
  id: number
  orderNumber: string
  orderDate: string
  customerName: string
  status: OrderStatus
  itemCount: number
  totalAmount: MoneyAmount
  version: number
}

export interface OrderItem {
  id: number
  productId: number
  productName: string
  quantity: number
  unitPrice: MoneyAmount
  lineTotal: MoneyAmount
}

export interface OrderDetail extends Omit<OrderSummary, 'itemCount'> {
  customerId: number
  customerEmail: string | null
  customerBillingAddress: string | null
  note: string | null
  currencyCode: 'EUR'
  confirmedAt: string | null
  createdAt: string
  updatedAt: string
  items: OrderItem[]
}

export interface OrderHistoryEntry {
  id: number
  orderId: number
  fromStatus: OrderStatus | null
  toStatus: OrderStatus
  reason: string | null
  changedAt: string
}

export interface OrderInput {
  customerId: number
  orderDate: string
  note: string | null
}

export interface ItemInput {
  productId: number
  quantity: number
  unitPrice: MoneyAmount | null
}

export type OrderCommand =
  | { kind: 'create'; body: OrderInput & { items?: ItemInput[] } }
  | { kind: 'update'; id: number; version: number; body: OrderInput }
  | { kind: 'delete'; id: number; version: number }
  | { kind: 'copy'; id: number; orderDate: string }
  | { kind: 'add-item'; id: number; version: number; body: ItemInput }
  | { kind: 'edit-item'; id: number; itemId: number; version: number; body: ItemInput }
  | { kind: 'delete-item'; id: number; itemId: number; version: number }
  | { kind: 'transition'; id: number; version: number; targetStatus: OrderStatus; reason: string | null }
