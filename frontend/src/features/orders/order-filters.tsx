import { Search, X } from 'lucide-react'
import { useId } from 'react'

import { Button } from '@/components/ui/button'
import { FormField } from '@/components/ui/form-field'
import { Input } from '@/components/ui/input'

import { selectClass } from './order-fields'
import { orderSorts, orderStatuses, type OrderFilters } from './order-types'
import { statusLabels } from './order-utils'

const directions = {
  ORDER_DATE: { DESC: 'Newest first', ASC: 'Oldest first' },
  CUSTOMER_NAME: { ASC: 'A–Z', DESC: 'Z–A' },
  ITEM_COUNT: { ASC: 'Lowest first', DESC: 'Highest first' },
  TOTAL_AMOUNT: { ASC: 'Lowest first', DESC: 'Highest first' },
} as const

export function OrdersFilters({ filters, change, clear, latestDate, fromDateError, toDateError }: {
  filters: OrderFilters
  change: (update: Partial<OrderFilters>) => void
  clear: () => void
  latestDate: string
  fromDateError?: string
  toDateError?: string
}) {
  const id = useId()

  return (
    <div className="grid grid-cols-2 gap-2.5 border-t px-5 py-3 sm:grid-cols-3 sm:px-6 xl:grid-cols-[minmax(11rem,1.8fr)_repeat(5,minmax(6.75rem,1fr))_auto]">
      <div className="col-span-2 sm:col-span-1">
        <FormField id={id + '-search'} label="Search orders">
          <div className="relative">
            <Search aria-hidden="true" className="pointer-events-none absolute top-2.5 left-2.5 size-4 text-muted-foreground" />
            <Input id={id + '-search'} className="pl-8" placeholder="Order no. or customer" maxLength={200}
              value={filters.search} onChange={event => change({ search: event.target.value })} />
          </div>
        </FormField>
      </div>
      <FormField id={id + '-status'} label="Status">
        <select id={id + '-status'} className={selectClass} value={filters.status}
          onChange={event => change({ status: event.target.value as OrderFilters['status'] })}>
          <option value="">All statuses</option>
          {orderStatuses.map(status => <option key={status} value={status}>{statusLabels[status]}</option>)}
        </select>
      </FormField>
      <FormField id={id + '-from'} label="From date" error={fromDateError}>
        <Input id={id + '-from'} type="date" min="0001-01-01" max={latestDate} className="min-w-0" value={filters.fromDate}
          aria-invalid={Boolean(fromDateError)} aria-describedby={fromDateError ? id + '-from-error' : undefined}
          onChange={event => change({ fromDate: event.target.value })} />
      </FormField>
      <FormField id={id + '-to'} label="To date" error={toDateError}>
        <Input id={id + '-to'} type="date" min="0001-01-01" max={latestDate} className="min-w-0" value={filters.toDate}
          aria-invalid={Boolean(toDateError)} aria-describedby={toDateError ? id + '-to-error' : undefined}
          onChange={event => change({ toDate: event.target.value })} />
      </FormField>
      <FormField id={id + '-sort'} label="Sort by">
        <select id={id + '-sort'} className={selectClass} value={filters.sortBy}
          onChange={event => {
            const sortBy = event.target.value as OrderFilters['sortBy']
            change({ sortBy, direction: sortBy === 'ORDER_DATE' ? 'DESC' : 'ASC' })
          }}>
          {Object.entries(orderSorts).map(([value, label]) => <option key={value} value={value}>{label}</option>)}
        </select>
      </FormField>
      <FormField id={id + '-direction'} label="Direction">
        <select id={id + '-direction'} className={selectClass} value={filters.direction}
          onChange={event => change({ direction: event.target.value as OrderFilters['direction'] })}>
          {Object.entries(directions[filters.sortBy]).map(([value, label]) => (
            <option key={value} value={value}>{label}</option>
          ))}
        </select>
      </FormField>
      <Button variant="ghost" className="justify-self-start xl:self-end" onClick={clear}>
        <X aria-hidden="true" />Clear filters
      </Button>
      {filters.customerId !== null && (
        <p className="col-span-full text-xs text-muted-foreground">Filtered by customer ID {filters.customerId}.</p>
      )}
    </div>
  )
}
