import { useQuery } from '@tanstack/react-query'
import { Boxes, Pencil, Plus } from 'lucide-react'
import { useRef, useState } from 'react'

import { PageHeader } from '@/components/layout/page-header'
import { FreshRecord, RowActions } from '@/components/shared/management-dialog'
import { ListControls, PagedTable, selectStyle, type SortChoices } from '@/components/shared/management-table'
import { EmptyState } from '@/components/shared/page-state'
import { Card } from '@/components/ui/card'
import { TableCell, TableRow } from '@/components/ui/table'
import { productDetailQuery, productListQuery, type ProductSort } from '@/features/products/product-api'
import { ProductStockBadge } from '@/features/products/product-stock-badge'
import { useDialogFocus } from '@/hooks/use-dialog-focus'
import { useManagementList } from '@/hooks/use-management-list'
import { managementError } from '@/lib/management-error'
import { cn } from '@/lib/utils'

import { MovementHistory } from './movement-history'
import { StockDialog } from './stock-dialog'

const sorts: SortChoices<Exclude<ProductSort, 'UNIT_PRICE'>> = {
  STOCK_QUANTITY: { label: 'Available stock', asc: 'Lowest first', desc: 'Highest first' },
  NAME: { label: 'Product name', asc: 'A–Z', desc: 'Z–A' },
  PRODUCT_NUMBER: { label: 'Product number', asc: 'Lowest first', desc: 'Highest first' },
  LOW_STOCK_THRESHOLD: { label: 'Low-stock threshold', asc: 'Lowest first', desc: 'Highest first' },
}
type InventorySort = keyof typeof sorts
type Action = { id: number; kind: 'restock' | 'adjust' }

export function InventoryPage() {
  const list = useManagementList<InventorySort>('STOCK_QUANTITY', 'ASC', 'active')
  const [lowOnly, setLowOnly] = useState(false)
  const [selectedId, setSelectedId] = useState<number>()
  const [action, setAction] = useState<Action>()
  const viewSelect = useRef<HTMLSelectElement>(null)
  const focus = useDialogFocus(viewSelect)
  const waiting = !lowOnly && list.waiting
  const query = useQuery({ ...productListQuery(list.query, lowOnly), enabled: !waiting })
  const rows = waiting ? [] : query.data?.content ?? []
  const selected = rows.find(product => product.id === selectedId) ?? rows[0]

  function show(id: number, kind: Action['kind'], trigger: HTMLElement | null) {
    focus.remember(trigger)
    setSelectedId(id)
    setAction({ id, kind })
  }

  function changeView(value: boolean) {
    setLowOnly(value)
    setSelectedId(undefined)
    list.change({ pageNumber: 0 })
  }

  return (
    <>
      <PageHeader title="Inventory" description="Monitor available stock, record corrections and review movement history." />
      <div className="grid gap-5">
        <Card aria-label="Inventory overview">
          <ListControls {...list} sorts={sorts} searchLabel={lowOnly ? undefined : 'Search products'}
            searchPlaceholder="Search by product name or number..." maxSearch={200}
            clear={() => { list.clear(); setLowOnly(false); setSelectedId(undefined) }}
            view={<label className="grid gap-1.5 text-sm font-semibold">Stock level
              <select ref={viewSelect} className={selectStyle} value={lowOnly ? 'low' : 'catalog'}
                onChange={event => changeView(event.target.value === 'low')}>
                <option value="catalog">All stock levels</option><option value="low">Low stock only</option>
              </select>
            </label>} />
          {lowOnly && <p className="border-b px-5 py-2 text-xs text-muted-foreground">
            Active products at or below their low-stock thresholds.
          </p>}
          <PagedTable label="Inventory products" columns={[
            'Product number', 'Product', { label: 'Available stock', align: 'right' },
            { label: 'Low-stock threshold', align: 'right' }, 'Stock status', { label: 'Actions', align: 'right' },
          ]}
            page={waiting ? undefined : query.data} pending={waiting || query.isPending}
            error={query.isError ? managementError(query.error) : undefined} retry={() => void query.refetch()}
            empty={lowOnly ? 'No low-stock products' : 'No inventory products found'}
            pageNumber={list.state.pageNumber} pageSize={list.state.pageSize}
            changePage={pageNumber => { setSelectedId(undefined); list.change({ pageNumber }) }}
            changeSize={pageSize => { setSelectedId(undefined); list.change({ pageSize }) }}
            row={product => {
              const active = selected?.id === product.id
              return <TableRow key={product.id} className={cn(active && 'bg-accent')} onClick={() => setSelectedId(product.id)}>
                <TableCell className="whitespace-nowrap text-muted-foreground">{product.productNumber}</TableCell>
                <TableCell className="min-w-36 wrap-anywhere">
                  <button type="button" className="rounded text-left font-semibold text-accent-foreground hover:underline"
                    aria-pressed={active} onClick={() => setSelectedId(product.id)}>{product.name}</button>
                </TableCell>
                <TableCell className="text-right tabular-nums">{product.stockQuantity.toLocaleString('en-GB')}</TableCell>
                <TableCell className="text-right tabular-nums">{product.lowStockThreshold.toLocaleString('en-GB')}</TableCell>
                <TableCell className="whitespace-nowrap"><ProductStockBadge product={product} /></TableCell>
                <TableCell className="py-1 text-right">
                  {product.archivedAt === null ? <RowActions name={product.name} items={[
                    { label: 'Restock', icon: Plus, select: trigger => show(product.id, 'restock', trigger) },
                    { label: 'Adjust stock', icon: Pencil, select: trigger => show(product.id, 'adjust', trigger) },
                  ]} /> : <span className="text-xs text-muted-foreground">Archived</span>}
                </TableCell>
              </TableRow>
            }} />
        </Card>
        {selected ? <MovementHistory key={selected.id} productId={selected.id} name={selected.name} />
          : <Card aria-label="Stock movements"><EmptyState icon={Boxes} title="Select a product to view stock movements." /></Card>}
      </div>
      {action && <StockAction {...action} close={() => setAction(undefined)} restoreFocus={event => focus.restore(event)} />}
    </>
  )
}

function StockAction({ id, kind, close, restoreFocus }: Action & { close: () => void; restoreFocus: (event: Event) => void }) {
  const query = useQuery({ ...productDetailQuery(id), staleTime: 0 })
  return <FreshRecord query={query} loadingLabel="Loading product" close={close} restoreFocus={restoreFocus}>
    {product => <StockDialog product={product} kind={kind} close={close} restoreFocus={restoreFocus} />}
  </FreshRecord>
}
