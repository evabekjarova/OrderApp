import { useMutation, useQueryClient } from '@tanstack/react-query'
import { toast } from 'sonner'

import { refreshInventory } from '@/features/inventory/inventory-api'
import { ApiError } from '@/lib/api-client'
import type { PageResponse } from '@/types/api'

import { orderKeys, submitOrder } from './order-api'
import type { OrderCommand, OrderDetail, OrderSummary } from './order-types'
import { orderErrorMessage } from './order-utils'

const successMessages: Record<OrderCommand['kind'], string> = {
  create: 'Draft created.', update: 'Order updated.', copy: 'Order copied as a draft.', delete: 'Draft deleted.',
  'add-item': 'Item added.', 'edit-item': 'Item updated.', 'delete-item': 'Item removed.',
  transition: 'Order status updated.',
}

export function useOrderMutation(onSaved: (command: OrderCommand, saved?: OrderDetail) => void) {
  const cache = useQueryClient()

  return useMutation({
    mutationFn: submitOrder,
    retry: false,
    onSuccess: async (saved, command) => {
      const id = saved?.id ?? (command.kind === 'delete' ? command.id : undefined)
      if (id !== undefined) {
        await cache.cancelQueries({ queryKey: orderKeys.detail(id), exact: true })
        if (saved) {
          cache.setQueryData(orderKeys.detail(id), saved)
        } else {
          await cache.cancelQueries({ queryKey: orderKeys.lists })
          cache.setQueriesData<PageResponse<OrderSummary>>({ queryKey: orderKeys.lists }, previous => {
            if (!previous?.content.some(order => order.id === id)) return previous
            const totalElements = previous.totalElements - 1
            return { ...previous, content: previous.content.filter(order => order.id !== id),
              totalElements, totalPages: Math.ceil(totalElements / previous.pageSize) }
          })
          cache.removeQueries({ queryKey: orderKeys.detail(id), exact: true })
          cache.removeQueries({ queryKey: orderKeys.history(id), exact: true })
        }
      }
      onSaved(command, saved)
      if (id !== undefined && saved) void cache.invalidateQueries({ queryKey: orderKeys.history(id), exact: true })
      const refresh = [cache.invalidateQueries({ queryKey: orderKeys.lists })]
      if (command.kind === 'transition' && ['CONFIRMED', 'CANCELLED'].includes(command.targetStatus)) {
        refresh.push(refreshInventory(cache))
      }
      await Promise.all(refresh)
      toast.success(successMessages[command.kind])
    },
    onError: async (error, command) => {
      if (error instanceof ApiError && (error.code === 'VERSION_CONFLICT' || error.status === 404)) {
        const refresh = [cache.invalidateQueries({ queryKey: orderKeys.lists })]
        if ('id' in command) {
          refresh.push(cache.invalidateQueries({ queryKey: orderKeys.detail(command.id), exact: true }))
          refresh.push(cache.invalidateQueries({ queryKey: orderKeys.history(command.id), exact: true }))
        }
        if (error.code === 'VERSION_CONFLICT') toast.warning('The order changed. Review the latest version before retrying.')
        await Promise.all(refresh)
      } else if (!(error instanceof ApiError) || error.kind === 'network' || (error.status ?? 0) >= 500) {
        toast.error(orderErrorMessage(error))
      }
    },
  })
}
