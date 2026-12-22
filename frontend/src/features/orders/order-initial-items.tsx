import { Plus, Trash2 } from 'lucide-react'
import { useFieldArray, useWatch, type Control, type UseFormReturn } from 'react-hook-form'

import { Button } from '@/components/ui/button'
import { FormField } from '@/components/ui/form-field'
import { Input } from '@/components/ui/input'

import { ProductLookup } from './order-fields'
import { validQuantity, validUnitPrice, type InitialOrderItem, type OrderDialogFields } from './order-schemas'
import { formatMoney } from './order-utils'

const emptyItem: InitialOrderItem = {
  productId: '', productName: '', quantity: '1', unitPrice: '', catalogPrice: '', stockQuantity: null,
}

function lineCents(item: InitialOrderItem): bigint | null {
  const price = item.unitPrice.trim() || item.catalogPrice
  const quantity = item.quantity.trim()
  if (!item.productId || !validQuantity(quantity) || !validUnitPrice(price)) return null

  const [whole, decimal = ''] = price.split('.')
  return (BigInt(whole) * 100n + BigInt(decimal.padEnd(2, '0'))) * BigInt(quantity)
}

function formatCents(cents: bigint) {
  return formatMoney(`${cents / 100n}.${String(cents % 100n).padStart(2, '0')}`)
}

export function InitialOrderTotal({ control }: { control: Control<OrderDialogFields> }) {
  const items = useWatch({ control, name: 'items' })
  const total = items.reduce<bigint | null>((sum, item) => {
    const cents = lineCents(item)
    return sum === null || cents === null ? null : sum + cents
  }, 0n)

  return (
    <p className="flex items-center gap-2 text-sm font-semibold">
      Order total <output className="tabular-nums" aria-label="Order total preview">{total === null ? '—' : formatCents(total)}</output>
    </p>
  )
}

export function InitialOrderItems({ form, id }: { form: UseFormReturn<OrderDialogFields>; id: string }) {
  const { fields, append, remove } = useFieldArray({ control: form.control, name: 'items' })
  const items = useWatch({ control: form.control, name: 'items' })
  const { errors } = form.formState

  return (
    <section aria-labelledby={id + '-items-title'} className="col-span-full grid gap-3 border-t pt-4">
      <div className="flex items-start justify-between gap-3">
        <div>
          <h3 id={id + '-items-title'} className="text-base font-semibold">Order items</h3>
          <p className="mt-1 text-xs text-muted-foreground">Stock is checked when the order is confirmed.</p>
        </div>
        <Button variant="outline" onClick={() => append(emptyItem, { shouldFocus: false })}>
          <Plus aria-hidden="true" />Add item
        </Button>
      </div>
      {!fields.length && <p className="rounded-md border px-3 py-3 text-sm text-muted-foreground">No items added. You can save an empty draft.</p>}
      {fields.map((field, index) => {
        const row = items[index] ?? emptyItem
        const line = lineCents(row)
        const number = index + 1
        const rowId = id + '-' + field.id
        const issues = errors.items?.[index]
        const selected = row.productId ? {
          id: Number(row.productId), name: row.productName, stockQuantity: row.stockQuantity ?? undefined,
        } : null

        return (
          <div key={field.id} role="group" aria-label={'Item ' + number}
            className="grid grid-cols-2 gap-2 rounded-md border p-3 sm:grid-cols-[minmax(0,2fr)_minmax(4rem,.65fr)_minmax(5.5rem,.9fr)_minmax(4rem,.8fr)_auto]">
            <div className="col-span-2 sm:col-span-1">
              <ProductLookup label={'Product ' + number} value={selected} error={issues?.productId?.message}
                onChange={option => {
                  if (option.id === selected?.id) return
                  form.setValue(`items.${index}`, {
                    ...row, productId: String(option.id), productName: option.name, catalogPrice: option.unitPrice,
                    unitPrice: option.unitPrice, stockQuantity: option.stockQuantity,
                  }, { shouldDirty: true, shouldValidate: form.formState.isSubmitted })
                }}
              />
            </div>
            <FormField id={rowId + '-quantity'} label="Quantity" error={issues?.quantity?.message}>
              <Input id={rowId + '-quantity'} inputMode="numeric" aria-invalid={Boolean(issues?.quantity)}
                aria-describedby={issues?.quantity ? rowId + '-quantity-error' : undefined}
                {...form.register(`items.${index}.quantity`)} />
            </FormField>
            <FormField id={rowId + '-unit-price'} label="Unit price (EUR)" error={issues?.unitPrice?.message}>
              <Input id={rowId + '-unit-price'} inputMode="decimal" aria-invalid={Boolean(issues?.unitPrice)}
                aria-describedby={issues?.unitPrice ? rowId + '-unit-price-error' : undefined}
                placeholder={row.catalogPrice || 'Catalog price'} {...form.register(`items.${index}.unitPrice`)} />
            </FormField>
            <div className="min-w-0 text-sm">
              <p className="font-semibold">Line total</p>
              <output aria-label={'Line total ' + number} className="mt-2 block wrap-anywhere tabular-nums">
                {line === null ? '—' : formatCents(line)}
              </output>
            </div>
            <Button variant="ghost" size="icon" className="justify-self-end text-destructive sm:mt-5"
              aria-label={'Remove item ' + number} onClick={() => remove(index)}>
              <Trash2 aria-hidden="true" />
            </Button>
          </div>
        )
      })}
    </section>
  )
}
