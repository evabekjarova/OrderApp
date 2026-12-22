import { queryOptions } from '@tanstack/react-query'

import { apiRequest, requireJson } from '@/lib/api-client'
import type { PageResponse } from '@/types/api'

export interface CustomerOption {
  id: number
  customerNumber: string
  name: string
}

export interface CustomerInput {
  name: string
  email: string
  phone: string
  billingAddress: string
}

export interface CustomerRow extends CustomerOption {
  email: string
  phone: string
  archivedAt: string | null
  version: number
}

export interface CustomerDetail extends CustomerRow {
  billingAddress: string
  createdAt: string
  updatedAt: string
}

export type CustomerSort = 'CUSTOMER_NUMBER' | 'NAME' | 'EMAIL' | 'PHONE'

interface CustomerListParams {
  search?: string
  archived?: boolean
  sortBy: CustomerSort
  direction: 'ASC' | 'DESC'
  pageNumber: number
  pageSize: number
}

export const customerKeys = {
  all: ['customers'] as const,
  list: (filters: CustomerListParams) => ['customers', 'list', filters] as const,
  detail: (id: number) => ['customers', 'detail', id] as const,
  selection: ['customers', 'selection'] as const,
}

export function customerSelectionQuery(prefix: string) {
  return queryOptions({
    queryKey: [...customerKeys.selection, prefix],
    queryFn: ({ signal }) => requireJson(apiRequest<CustomerOption[]>('/customers/selection', {
      query: { prefix: prefix || undefined }, signal,
    })),
  })
}

export function customerListQuery(filters: CustomerListParams) {
  return queryOptions({
    queryKey: customerKeys.list(filters),
    queryFn: ({ signal }) => requireJson(apiRequest<PageResponse<CustomerRow>>('/customers', { query: { ...filters }, signal })),
  })
}

export function customerDetailQuery(id: number) {
  return queryOptions({
    queryKey: customerKeys.detail(id),
    queryFn: ({ signal }) => requireJson(apiRequest<CustomerDetail>(`/customers/${id}`, { signal })),
  })
}

export function createCustomer(body: CustomerInput) {
  return requireJson(apiRequest<CustomerDetail>('/customers', { method: 'POST', body }))
}

export function editCustomer(id: number, body: CustomerInput & { expectedVersion: number }) {
  return requireJson(apiRequest<CustomerDetail>(`/customers/${id}`, { method: 'PUT', body }))
}

export function setCustomerArchived(id: number, archive: boolean, expectedVersion: number) {
  return requireJson(apiRequest<CustomerDetail>(`/customers/${id}/${archive ? 'archive' : 'reactivate'}`, {
    method: 'POST', body: { expectedVersion },
  }))
}
