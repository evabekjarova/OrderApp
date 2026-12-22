import { createBrowserRouter, Navigate } from 'react-router'

import { AppLayout } from '@/components/layout/app-layout'
import { LoadingState } from '@/components/shared/page-state'

import { navigation } from './navigation'
import { NotFoundPage } from './not-found-page'

const pages = {
  orders: { lazy: async () => ({ Component: (await import('@/features/orders/orders-page')).OrdersPage }) },
  customers: { lazy: async () => ({ Component: (await import('@/features/customers/customers-page')).CustomersPage }) },
  products: { lazy: async () => ({ Component: (await import('@/features/products/products-page')).ProductsPage }) },
  inventory: { lazy: async () => ({ Component: (await import('@/features/inventory/inventory-page')).InventoryPage }) },
}

export const router = createBrowserRouter([
  {
    path: '/',
    Component: AppLayout,
    hydrateFallbackElement: <LoadingState label="Opening workspace" />,
    children: [
      { index: true, element: <Navigate to="/orders" replace /> },
      ...navigation.map(({ path, title }) => ({ path, ...pages[path], handle: title })),
      { path: '*', Component: NotFoundPage, handle: 'Page not found' },
    ],
  },
])
