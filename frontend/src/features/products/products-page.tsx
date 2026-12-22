import { useQuery, useQueryClient } from '@tanstack/react-query'
import { Archive, Pencil, Plus, RotateCcw } from 'lucide-react'
import { useRef, useState } from 'react'

import { PageHeader } from '@/components/layout/page-header'
import { ConfirmationDialog } from '@/components/shared/confirmation-dialog'
import { FreshRecord, RowActions } from '@/components/shared/management-dialog'
import { ArchiveBadge, ListControls, PagedTable, type SortChoices } from '@/components/shared/management-table'
import { Button } from '@/components/ui/button'
import { Card } from '@/components/ui/card'
import { TableCell, TableRow } from '@/components/ui/table'
import { useDialogFocus } from '@/hooks/use-dialog-focus'
import { useManagementList } from '@/hooks/use-management-list'
import { formatMoney } from '@/lib/format'
import { managementError } from '@/lib/management-error'

import { productDetailQuery, productKeys, productListQuery, setProductArchived, type ProductSort } from './product-api'
import { ProductFormDialog } from './product-form-dialog'
import { ProductStockBadge } from './product-stock-badge'

const sorts: SortChoices<ProductSort> = {
  NAME: { label: 'Product name', asc: 'A–Z', desc: 'Z–A' },
  PRODUCT_NUMBER: { label: 'Product number', asc: 'Lowest first', desc: 'Highest first' },
  UNIT_PRICE: { label: 'Unit price', asc: 'Lowest first', desc: 'Highest first' },
  STOCK_QUANTITY: { label: 'Available stock', asc: 'Lowest first', desc: 'Highest first' },
  LOW_STOCK_THRESHOLD: { label: 'Low-stock threshold', asc: 'Lowest first', desc: 'Highest first' },
}

type ProductAction = 'edit' | 'archive' | 'reactivate'

export function ProductsPage() {
  const list = useManagementList<ProductSort>('NAME')
  const query = useQuery({ ...productListQuery(list.query), enabled: !list.waiting })
  const [selection, setSelection] = useState<{ id: number; action: ProductAction }>()
  const [creating, setCreating] = useState(false)
  const createButton = useRef<HTMLButtonElement>(null)
  const focus = useDialogFocus(createButton)

  function show(id: number, action: ProductAction, trigger: HTMLElement | null) {
    focus.remember(trigger)
    setSelection({ id, action })
  }

  return (
    <>
      <PageHeader title="Products" description="Manage the medical supply catalog, prices and stock thresholds."
        actions={<Button ref={createButton} onClick={event => {
          focus.remember(event.currentTarget)
          setCreating(true)
        }}><Plus aria-hidden="true" />New product</Button>} />
      <Card aria-label="Product catalog">
        <ListControls {...list} sorts={sorts} searchLabel="Search products"
          searchPlaceholder="Search by product name or number..." maxSearch={200} />
        <PagedTable label="Products" columns={[
          'Product number', 'Name', { label: 'Unit price (EUR)', align: 'right' },
          { label: 'Available stock', align: 'right' }, { label: 'Low-stock threshold', align: 'right' },
          'Stock status', 'Status', { label: 'Actions', align: 'right' },
        ]}
          page={list.waiting ? undefined : query.data} pending={list.waiting || query.isPending}
          error={query.isError ? managementError(query.error) : undefined} retry={() => void query.refetch()}
          empty="No products found" pageNumber={list.state.pageNumber} pageSize={list.state.pageSize}
          changePage={pageNumber => list.change({ pageNumber })} changeSize={pageSize => list.change({ pageSize })}
          row={product => {
            const archived = product.archivedAt !== null
            return <TableRow key={product.id}>
              <TableCell className="whitespace-nowrap text-muted-foreground">{product.productNumber}</TableCell>
              <TableCell className="min-w-36 wrap-anywhere font-semibold sm:min-w-28">{product.name}</TableCell>
              <TableCell className="text-right whitespace-nowrap tabular-nums">{formatMoney(product.unitPrice)}</TableCell>
              <TableCell className="text-right tabular-nums">{product.stockQuantity.toLocaleString('en-GB')}</TableCell>
              <TableCell className="text-right tabular-nums">{product.lowStockThreshold.toLocaleString('en-GB')}</TableCell>
              <TableCell className="whitespace-nowrap"><ProductStockBadge product={product} /></TableCell>
              <TableCell><ArchiveBadge archived={archived} /></TableCell>
              <TableCell className="py-1 text-right">
                <RowActions name={product.name} items={[
                  { label: 'Edit product', icon: Pencil, select: trigger => show(product.id, 'edit', trigger) },
                  { label: archived ? 'Reactivate product' : 'Archive product', icon: archived ? RotateCcw : Archive,
                    select: trigger => show(product.id, archived ? 'reactivate' : 'archive', trigger) },
                ]} />
              </TableCell>
            </TableRow>
          }}
        />
      </Card>
      {creating && <ProductFormDialog close={() => setCreating(false)} restoreFocus={event => focus.restore(event)} />}
      {selection && <ProductRecordAction {...selection} close={() => setSelection(undefined)} restoreFocus={event => focus.restore(event)} />}
    </>
  )
}

function ProductRecordAction({ id, action, close, restoreFocus }: {
  id: number; action: ProductAction; close: () => void; restoreFocus: (event: Event) => void
}) {
  const query = useQuery({ ...productDetailQuery(id), staleTime: 0 })
  const cache = useQueryClient()
  const refresh = () => cache.invalidateQueries({ queryKey: productKeys.all })
  return (
    <FreshRecord query={query} loadingLabel="Loading product" close={close} restoreFocus={restoreFocus}>
      {product => {
        if (action === 'edit') return <ProductFormDialog initial={product} close={close} restoreFocus={restoreFocus} />
        const archive = action === 'archive'
        const label = archive ? 'Archive product' : 'Reactivate product'
        return <ConfirmationDialog title={label} confirm={label}
          description={archive
            ? `Archive ${product.name}? Archived products are unavailable for new order items. Historical orders and stock movements are preserved.`
            : `Make ${product.name} available for new order items and inventory operations again?`}
          success={archive ? 'Product archived.' : 'Product reactivated.'}
          execute={() => setProductArchived(product.id, archive, product.version)}
          onSaved={() => { void refresh(); close() }} onConflict={refresh} close={close} restoreFocus={restoreFocus} />
      }}
    </FreshRecord>
  )
}
