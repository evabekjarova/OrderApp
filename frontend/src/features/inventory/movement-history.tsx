import { useQuery } from '@tanstack/react-query'
import { X } from 'lucide-react'
import { useId, useState } from 'react'

import { PagedTable, selectStyle } from '@/components/shared/management-table'
import { Button } from '@/components/ui/button'
import { Card, CardHeader, CardTitle } from '@/components/ui/card'
import { FormField } from '@/components/ui/form-field'
import { Input } from '@/components/ui/input'
import { TableCell, TableRow } from '@/components/ui/table'
import { formatTimestamp } from '@/lib/format'
import { managementError } from '@/lib/management-error'

import { movementLabels, movementQuery, type MovementType } from './inventory-api'
import { localCalendarDate, movementDateBoundary } from './movement-dates'

const initial = { movementType: '' as MovementType | '', fromDate: '', toDate: '', direction: 'DESC' as 'ASC' | 'DESC', pageNumber: 0, pageSize: 10 }

export function MovementHistory({ productId, name }: { productId: number; name: string }) {
  const id = useId()
  const [filters, setFilters] = useState(initial)
  const { fromDate, toDate, ...movementFilters } = filters
  const today = localCalendarDate()
  const fromTime = movementDateBoundary(fromDate)
  const toTime = movementDateBoundary(toDate, true)
  const fromError = fromDate && !fromTime ? 'Enter a valid start date.'
    : fromDate > today ? 'From date cannot be in the future.' : undefined
  const toError = toDate && !toTime ? 'Enter a valid end date.'
    : toDate > today ? 'To date cannot be in the future.'
    : !fromError && fromDate && toDate && toDate < fromDate ? 'To date must be on or after From date.'
    : fromTime && toTime && toTime <= fromTime ? 'The selected range has no local time.' : undefined
  const invalid = Boolean(fromError || toError)
  const query = useQuery({
    ...movementQuery(productId, {
      ...movementFilters,
      fromTime: fromTime ?? '',
      toTime: toTime ?? '',
      timeZone: fromTime || toTime ? Intl.DateTimeFormat().resolvedOptions().timeZone : undefined,
    }),
    enabled: !invalid,
  })
  const change = (patch: Partial<typeof initial>) => setFilters(previous => ({ ...previous, pageNumber: 0, ...patch }))

  return (
    <Card aria-labelledby={id + '-heading'}>
      <CardHeader className="flex-wrap gap-2">
        <CardTitle id={id + '-heading'}>Stock movements</CardTitle>
        <p className="text-sm text-muted-foreground">{name}</p>
      </CardHeader>
      <div className="flex flex-wrap items-end gap-3 border-y px-4 py-3 sm:px-5">
        <FormField id={id + '-type'} label="Movement type">
          <select id={id + '-type'} className={selectStyle} value={filters.movementType}
            onChange={event => change({ movementType: event.target.value as MovementType | '' })}>
            <option value="">All movements</option>
            {Object.entries(movementLabels).map(([value, label]) => <option key={value} value={value}>{label}</option>)}
          </select>
        </FormField>
        <FormField id={id + '-from'} label="From date" error={fromError}>
          <Input id={id + '-from'} type="date" min="0001-01-01" max={today} value={fromDate}
            aria-invalid={Boolean(fromError)} aria-describedby={fromError ? id + '-from-error' : undefined}
            onChange={event => change({ fromDate: event.target.value })} />
        </FormField>
        <FormField id={id + '-to'} label="To date" error={toError}>
          <Input id={id + '-to'} type="date" min="0001-01-01" max={today} value={toDate}
            aria-invalid={Boolean(toError)} aria-describedby={toError ? id + '-to-error' : undefined}
            onChange={event => change({ toDate: event.target.value })} />
        </FormField>
        <FormField id={id + '-order'} label="Sort by date">
          <select id={id + '-order'} className={selectStyle} value={filters.direction}
            onChange={event => change({ direction: event.target.value as 'ASC' | 'DESC' })}>
            <option value="DESC">Newest first</option><option value="ASC">Oldest first</option>
          </select>
        </FormField>
        <Button variant="ghost" onClick={() => change({ ...initial, pageSize: filters.pageSize })}>
          <X aria-hidden="true" />Clear filters
        </Button>
      </div>
      {!invalid && <PagedTable label="Stock movements" columns={[
        'Date (UTC)', 'Movement', { label: 'Quantity change', align: 'right' },
        { label: 'Previous stock', align: 'right' }, { label: 'New stock', align: 'right' }, 'Reason', 'Order reference',
      ]}
        page={query.data} pending={query.isPending} error={query.isError ? managementError(query.error) : undefined}
        retry={() => void query.refetch()} empty="No stock movements found"
        pageNumber={filters.pageNumber} pageSize={filters.pageSize} changePage={pageNumber => change({ pageNumber })}
        changeSize={pageSize => change({ pageSize })}
        row={entry => <TableRow key={entry.id}>
          <TableCell className="whitespace-nowrap">{formatTimestamp(entry.occurredAt)}</TableCell>
          <TableCell className="whitespace-nowrap">{movementLabels[entry.movementType]}</TableCell>
          <TableCell className={entry.quantityDelta < 0
            ? 'text-right font-semibold text-destructive tabular-nums' : 'text-right font-semibold text-emerald-800 tabular-nums'}>
            {entry.quantityDelta > 0 ? '+' : ''}{entry.quantityDelta.toLocaleString('en-GB')}
          </TableCell>
          <TableCell className="text-right tabular-nums">{entry.balanceBefore.toLocaleString('en-GB')}</TableCell>
          <TableCell className="text-right tabular-nums">{entry.balanceAfter.toLocaleString('en-GB')}</TableCell>
          <TableCell className="min-w-36 wrap-anywhere">{entry.reason ?? '—'}</TableCell>
          <TableCell className="whitespace-nowrap">{entry.orderId === null ? '—' : `#${entry.orderId}`}</TableCell>
        </TableRow>}
      />}
    </Card>
  )
}
