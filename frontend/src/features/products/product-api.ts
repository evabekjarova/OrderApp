import { queryOptions } from '@tanstack/react-query'

import { apiRequest, requireJson } from '@/lib/api-client'
import type { MoneyAmount, PageResponse } from '@/types/api'

export interface ProductRow {
  id: number
  productNumber: string
  name: string
  unitPrice: MoneyAmount
  stockQuantity: number
  lowStockThreshold: number
  archivedAt: string | null
  version: number
}

export interface ProductDetail extends ProductRow {
  createdAt: string
  updatedAt: string
}

export type ProductOption = Pick<ProductRow, 'id' | 'productNumber' | 'name' | 'unitPrice' | 'stockQuantity'>
export type ProductSort = 'NAME' | 'PRODUCT_NUMBER' | 'UNIT_PRICE' | 'STOCK_QUANTITY' | 'LOW_STOCK_THRESHOLD'

export interface ProductListParams {
  search?: string
  archived?: boolean
  sortBy: ProductSort
  direction: 'ASC' | 'DESC'
  pageNumber: number
  pageSize: number
}

interface ProductInput {
  name: string
  unitPrice: MoneyAmount
  lowStockThreshold: number
}

export const productKeys = {
  all: ['products'] as const,
  detail: (id: number) => ['products', 'detail', id] as const,
  selection: ['products', 'selection'] as const,
}

export function productListQuery(filters: ProductListParams, lowOnly = false) {
  const { search, archived, ...paging } = filters
  const query = lowOnly ? paging : { ...paging, search, archived }
  const path = lowOnly ? '/products/low-stock' : '/products'
  return queryOptions({
    queryKey: [...productKeys.all, lowOnly ? 'low-stock' : 'list', query],
    queryFn: ({ signal }) => requireJson(apiRequest<PageResponse<ProductRow>>(path, { query, signal })),
  })
}

export function productDetailQuery(id: number) {
  return queryOptions({
    queryKey: productKeys.detail(id),
    queryFn: ({ signal }) => requireJson(apiRequest<ProductDetail>(`/products/${id}`, { signal })),
  })
}

export function productSelectionQuery(prefix: string) {
  return queryOptions({
    queryKey: [...productKeys.selection, prefix],
    queryFn: ({ signal }) => requireJson(apiRequest<ProductOption[]>('/products/selection', {
      query: { prefix: prefix || undefined }, signal,
    })),
  })
}

export function createProduct(body: ProductInput & { initialStock: number }) {
  return requireJson(apiRequest<ProductDetail>('/products', { method: 'POST', body }))
}

export function editProduct(id: number, body: ProductInput & { expectedVersion: number }) {
  return requireJson(apiRequest<ProductDetail>(`/products/${id}`, { method: 'PUT', body }))
}

export function setProductArchived(id: number, archive: boolean, expectedVersion: number) {
  return requireJson(apiRequest<ProductDetail>(`/products/${id}/${archive ? 'archive' : 'reactivate'}`, {
    method: 'POST', body: { expectedVersion },
  }))
}
