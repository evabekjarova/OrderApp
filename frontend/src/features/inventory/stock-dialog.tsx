import { zodResolver } from '@hookform/resolvers/zod'
import { useQueryClient } from '@tanstack/react-query'
import { useId, useState } from 'react'
import { useForm, useWatch } from 'react-hook-form'
import { z } from 'zod'

import { ManagementDialog } from '@/components/shared/management-dialog'
import { Alert } from '@/components/ui/alert'
import { Button } from '@/components/ui/button'
import { FormField } from '@/components/ui/form-field'
import { Input } from '@/components/ui/input'
import type { ProductDetail } from '@/features/products/product-api'
import { setApiFieldErrors, useManagedSave } from '@/hooks/use-managed-save'

import { changeProductStock, refreshInventory } from './inventory-api'

type StockAction = 'restock' | 'adjust'

const fields = z.object({ quantity: z.string().trim(), reason: z.string().trim().max(500, 'Enter up to 500 characters.') })
type Values = z.infer<typeof fields>

export function StockDialog({ product, kind, close, restoreFocus }: {
  product: ProductDetail; kind: StockAction; close: () => void; restoreFocus: (event: Event) => void
}) {
  const id = useId()
  const cache = useQueryClient()
  const restock = kind === 'restock'
  const [review, setReview] = useState<Values>()
  const supportedBalance = Number.isSafeInteger(product.stockQuantity)

  function preview(value: string) {
    const amount = Number(value)
    if (!/^-?\d+$/.test(value.trim()) || !Number.isSafeInteger(amount) || !supportedBalance) return undefined
    return BigInt(product.stockQuantity) + BigInt(amount)
  }

  const schema = fields.superRefine((values, context) => {
    const result = preview(values.quantity)
    const amount = Number(values.quantity)
    const feedback = result === undefined ? 'Enter a whole quantity within the supported range.'
      : restock && amount <= 0 ? 'Enter a positive quantity.'
      : amount === 0 ? 'Enter a nonzero adjustment.'
      : result < 0n ? 'Resulting stock cannot be negative.'
      : result > BigInt(Number.MAX_SAFE_INTEGER) ? 'Resulting stock exceeds the supported display range.' : undefined
    if (feedback) context.addIssue({ code: 'custom', path: ['quantity'], message: feedback })
    if (!restock && !values.reason) context.addIssue({ code: 'custom', path: ['reason'], message: 'Enter a reason for the correction.' })
  })
  const form = useForm<Values>({ resolver: zodResolver(schema), defaultValues: { quantity: '', reason: '' } })
  const { errors, isSubmitting } = form.formState
  const quantity = useWatch({ control: form.control, name: 'quantity' })
  const expected = preview(quantity)
  const refresh = () => refreshInventory(cache, product.id)
  const mutation = useManagedSave({
    execute: (values: Values) => changeProductStock(product.id, product.version, restock
      ? { kind: 'restock', quantity: Number(values.quantity) }
      : { kind: 'adjust', quantityDelta: Number(values.quantity), reason: values.reason }),
    success: restock ? 'Stock replenished.' : 'Stock adjusted.',
    onSaved: () => { void refresh(); close() },
    refreshAfterConflict: refresh,
    onFields: error => {
      setReview(undefined)
      setApiFieldErrors(error, fields.shape, form.setError, { quantityDelta: 'quantity' })
    },
  })
  const busy = isSubmitting || mutation.busy
  const archived = product.archivedAt !== null
  const disabled = busy || mutation.blocked || archived || !supportedBalance

  return (
    <ManagementDialog title={restock ? 'Restock product' : 'Adjust stock'}
      description={`${product.productNumber} · ${product.name}`} close={close} restoreFocus={restoreFocus} busy={busy}>
      {mutation.message && <Alert className="border-red-200 bg-red-50 text-destructive">{mutation.message}</Alert>}
      {archived && <Alert>Archived products must be reactivated before changing stock.</Alert>}
      {!supportedBalance && <Alert>This quantity exceeds the supported display range.</Alert>}
      <dl className="flex flex-wrap justify-between gap-3 rounded-lg bg-muted p-3 text-sm">
        <div><dt className="text-muted-foreground">Current stock</dt><dd className="font-semibold">{supportedBalance ? product.stockQuantity.toLocaleString('en-GB') : '—'}</dd></div>
        <div><dt className="text-muted-foreground">Expected stock</dt><dd className="font-semibold"><output aria-label="Expected stock">
          {expected !== undefined && expected >= 0n && expected <= BigInt(Number.MAX_SAFE_INTEGER) ? expected.toLocaleString('en-GB') : '—'}
        </output></dd></div>
      </dl>
      {review ? (
        <div className="grid gap-4">
          <Alert>Confirm this manual correction of {Number(review.quantity) > 0 ? '+' : ''}{review.quantity} units. The change and reason will be recorded in movement history.</Alert>
          <p className="text-sm wrap-anywhere">{review.reason}</p>
          <div className="flex justify-end gap-2">
            <Button variant="outline" disabled={busy} onClick={() => setReview(undefined)}>Back to edit</Button>
            <Button disabled={disabled} onClick={() => void mutation.save(review)}>{busy ? 'Saving…' : 'Confirm adjustment'}</Button>
          </div>
        </div>
      ) : (
        <form noValidate className="grid gap-4" onSubmit={form.handleSubmit(values => restock ? mutation.save(values) : setReview(values))}>
          <fieldset disabled={busy || archived} className="grid min-w-0 gap-3">
            <FormField id={id + '-quantity'} label={restock ? 'Quantity to add' : 'Adjustment amount'} required error={errors.quantity?.message}>
              <Input id={id + '-quantity'} inputMode={restock ? 'numeric' : 'text'}
                aria-invalid={Boolean(errors.quantity)} aria-describedby={errors.quantity ? id + '-quantity-error' : undefined}
                placeholder={restock ? undefined : 'Use a minus sign to remove units'} {...form.register('quantity')} />
            </FormField>
            {!restock && <FormField id={id + '-reason'} label="Reason" required error={errors.reason?.message}>
              <textarea id={id + '-reason'} maxLength={500} aria-invalid={Boolean(errors.reason)}
                aria-describedby={errors.reason ? id + '-reason-error' : undefined}
                className="min-h-20 resize-y rounded-md border border-input px-3 py-2 text-sm" {...form.register('reason')} />
            </FormField>}
          </fieldset>
          <div className="flex justify-end gap-2">
            <Button variant="outline" disabled={busy} onClick={close}>Cancel</Button>
            <Button type="submit" disabled={disabled}>{busy ? 'Saving…' : restock ? 'Restock' : 'Review adjustment'}</Button>
          </div>
        </form>
      )}
    </ManagementDialog>
  )
}
