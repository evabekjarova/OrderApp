import { zodResolver } from '@hookform/resolvers/zod'
import { useQueryClient } from '@tanstack/react-query'
import { useId } from 'react'
import { useForm } from 'react-hook-form'
import { z } from 'zod'

import { ManagementDialog } from '@/components/shared/management-dialog'
import { Alert } from '@/components/ui/alert'
import { Button } from '@/components/ui/button'
import { FormField } from '@/components/ui/form-field'
import { Input } from '@/components/ui/input'
import { setApiFieldErrors, useManagedSave } from '@/hooks/use-managed-save'

import { createProduct, editProduct, productKeys, type ProductDetail } from './product-api'

const validPrice = /^\d{1,10}(\.\d{1,2})?$/
const wholeNumber = z.string().trim().refine(value => !value || (/^\d+$/.test(value) && Number.isSafeInteger(Number(value))),
  'Enter a non-negative whole number within the supported range.')
const productSchema = z.object({
  name: z.string().trim().min(1, 'Enter a product name.').max(200, 'Enter up to 200 characters.'),
  unitPrice: z.string().trim().refine(value => validPrice.test(value), 'Enter a non-negative price with up to 10 whole digits and 2 decimals.'),
  initialStock: wholeNumber,
  lowStockThreshold: wholeNumber,
})
type ProductForm = z.infer<typeof productSchema>

export function ProductFormDialog({ initial, close, restoreFocus }: {
  initial?: ProductDetail; close: () => void; restoreFocus: (event: Event) => void
}) {
  const id = useId()
  const cache = useQueryClient()
  const form = useForm<ProductForm>({
    resolver: zodResolver(productSchema.superRefine((values, context) => {
      if (initial && !values.lowStockThreshold) {
        context.addIssue({ code: 'custom', path: ['lowStockThreshold'], message: 'Enter a low-stock threshold.' })
      }
    })),
    defaultValues: { name: initial?.name ?? '', unitPrice: initial?.unitPrice ?? '', initialStock: '',
      lowStockThreshold: initial ? String(initial.lowStockThreshold) : '' },
  })
  const { errors, isSubmitting } = form.formState
  const refresh = () => cache.invalidateQueries({ queryKey: productKeys.all })
  const mutation = useManagedSave({
    execute: (values: ProductForm) => {
      const body = { name: values.name, unitPrice: values.unitPrice, lowStockThreshold: Number(values.lowStockThreshold) }
      return initial ? editProduct(initial.id, { ...body, expectedVersion: initial.version })
        : createProduct({ ...body, initialStock: Number(values.initialStock) })
    },
    success: initial ? 'Product updated.' : 'Product created.',
    onSaved: () => { void refresh(); close() },
    refreshAfterConflict: initial ? refresh : undefined,
    onFields: error => setApiFieldErrors(error, productSchema.shape, form.setError),
  })
  const input = (field: keyof ProductForm) => ({
    id: id + '-' + field, 'aria-invalid': Boolean(errors[field]),
    'aria-describedby': errors[field] ? id + '-' + field + '-error' : undefined, ...form.register(field),
  })
  return (
    <ManagementDialog title={initial ? 'Edit product' : 'New product'}
      description={initial ? 'Update the catalog details. Use Inventory to change stock.'
        : 'The product number is generated automatically. Positive initial stock creates an inventory movement.'}
      close={close} restoreFocus={restoreFocus} busy={isSubmitting}>
      <form noValidate className="grid gap-4" onSubmit={form.handleSubmit(mutation.save)}>
        {mutation.message && <Alert className="border-red-200 bg-red-50 text-destructive">{mutation.message}</Alert>}
        <fieldset disabled={isSubmitting} className="grid min-w-0 gap-3">
          <FormField id={id + '-name'} label="Product name" required error={errors.name?.message}>
            <Input required maxLength={200} {...input('name')} />
          </FormField>
          <FormField id={id + '-unitPrice'} label="Unit price (EUR)" required error={errors.unitPrice?.message}>
            <Input required inputMode="decimal" {...input('unitPrice')} />
          </FormField>
          {!initial && <FormField id={id + '-initialStock'} label="Initial stock" error={errors.initialStock?.message}>
            <Input inputMode="numeric" placeholder="0" {...input('initialStock')} />
          </FormField>}
          <FormField id={id + '-lowStockThreshold'} label="Low-stock threshold" required={Boolean(initial)}
            error={errors.lowStockThreshold?.message}>
            <Input required={Boolean(initial)} inputMode="numeric" placeholder="0" {...input('lowStockThreshold')} />
          </FormField>
        </fieldset>
        <div className="flex justify-end gap-2">
          <Button variant="outline" disabled={isSubmitting} onClick={close}>Cancel</Button>
          <Button type="submit" disabled={isSubmitting || mutation.blocked}>
            {isSubmitting ? 'Saving…' : initial ? 'Save changes' : 'Create product'}
          </Button>
        </div>
      </form>
    </ManagementDialog>
  )
}
