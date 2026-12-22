import { useQuery } from '@tanstack/react-query'
import { useId, useState, type ReactNode, type RefCallback } from 'react'

import { Combobox, type ComboboxValue } from '@/components/ui/combobox'
import { FormField } from '@/components/ui/form-field'
import { customerSelectionQuery, type CustomerOption } from '@/features/customers/customer-api'
import { productDetailQuery, productSelectionQuery, type ProductOption } from '@/features/products/product-api'
import { useDebouncedValue } from '@/hooks/use-debounced-value'

import { formatMoney, orderErrorMessage } from './order-utils'

export const selectClass = 'h-9 w-full rounded-md border border-input bg-card px-2.5 text-sm disabled:opacity-50 aria-invalid:border-destructive'

function useLookupSearch() {
  const [open, setOpen] = useState(false)
  const [search, setSearch] = useState('')
  const prefix = useDebouncedValue(search.trim())
  return {
    open, search, prefix,
    onSearchChange: setSearch,
    onOpenChange(next: boolean) {
      setOpen(next)
      if (!next) setSearch('')
    },
  }
}

export function CustomerLookup({ value, onChange, error, action, triggerRef }: {
  value: ComboboxValue | null
  onChange: (option: CustomerOption) => void
  error?: string
  action?: ReactNode
  triggerRef?: RefCallback<HTMLButtonElement>
}) {
  const id = useId()
  const { prefix, ...lookup } = useLookupSearch()
  const unsettled = lookup.search.trim() !== prefix
  const query = useQuery({ ...customerSelectionQuery(prefix), enabled: lookup.open && !unsettled })
  const searching = unsettled || query.isPending

  return (
    <FormField id={id} label="Customer" error={error} action={action}>
      <Combobox id={id} label="Customer" placeholder="Select a customer" value={value} onSelect={onChange} triggerRef={triggerRef}
        {...lookup} options={query.data ?? []} loading={searching}
        error={!searching && query.error ? orderErrorMessage(query.error) : undefined}
        onRetry={() => void query.refetch()} invalid={Boolean(error)} describedBy={error ? id + '-error' : undefined}
        renderOption={option => option.customerNumber + ' · ' + option.name}
      />
    </FormField>
  )
}

export function ProductLookup({ value, onChange, error, triggerRef, label = 'Product' }: {
  value: (ComboboxValue & Partial<Pick<ProductOption, 'stockQuantity'>>) | null
  onChange: (option: ProductOption) => void
  error?: string
  triggerRef?: RefCallback<HTMLButtonElement>
  label?: string
}) {
  const id = useId()
  const { prefix, ...lookup } = useLookupSearch()
  const unsettled = lookup.search.trim() !== prefix
  const query = useQuery({ ...productSelectionQuery(prefix), enabled: lookup.open && !unsettled })
  const searching = unsettled || query.isPending
  const stock = useQuery({ ...productDetailQuery(value?.id ?? 0), enabled: Boolean(value && value.stockQuantity === undefined) })
  const available = query.data?.find(product => product.id === value?.id)?.stockQuantity
    ?? stock.data?.stockQuantity ?? value?.stockQuantity

  return (
    <>
      <FormField id={id} label={label} error={error}>
        <Combobox id={id} label={label} placeholder="Select a product" value={value} onSelect={onChange} triggerRef={triggerRef}
          {...lookup} options={query.data ?? []} loading={searching}
          error={!searching && query.error ? orderErrorMessage(query.error) : undefined}
          onRetry={() => void query.refetch()} invalid={Boolean(error)} describedBy={error ? id + '-error' : undefined}
          renderOption={option => option.productNumber + ' · ' + option.name + ' · ' + formatMoney(option.unitPrice)}
        />
      </FormField>
      {available !== undefined && <p className="text-xs text-muted-foreground">Available stock: {available}</p>}
    </>
  )
}
