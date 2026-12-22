import { zodResolver } from '@hookform/resolvers/zod'
import { useQueryClient } from '@tanstack/react-query'
import { useId, type FormEventHandler } from 'react'
import { useForm } from 'react-hook-form'

import { Alert } from '@/components/ui/alert'
import { Button } from '@/components/ui/button'
import { Dialog, DialogContent, DialogDescription, DialogTitle } from '@/components/ui/dialog'
import { FormField } from '@/components/ui/form-field'
import { Input } from '@/components/ui/input'
import { setApiFieldErrors, useManagedSave } from '@/hooks/use-managed-save'
import { ApiError } from '@/lib/api-client'

import { createCustomer, customerKeys, editCustomer, type CustomerDetail } from './customer-api'
import { customerSchema, type CustomerFormValues } from './customer-schema'

export function CustomerFormDialog({ initial, close, onSaved, restoreFocus, nested = false }: {
  initial?: CustomerDetail
  close: () => void
  onSaved?: (customer: CustomerDetail) => void
  restoreFocus?: (event: Event) => void
  nested?: boolean
}) {
  const id = useId()
  const cache = useQueryClient()
  const form = useForm<CustomerFormValues>({
    resolver: zodResolver(customerSchema),
    defaultValues: initial ?? { name: '', email: '', phone: '', billingAddress: '' },
  })
  const mutation = useManagedSave({
    execute: (values: CustomerFormValues) => {
      const { name, email, phone, billingAddress } = values
      const input = { name, email, phone, billingAddress }
      return initial ? editCustomer(initial.id, { ...input, expectedVersion: initial.version }) : createCustomer(input)
    },
    success: initial ? 'Customer updated.' : 'Customer created.',
    onSaved: customer => {
      void cache.invalidateQueries({ queryKey: customerKeys.all })
      onSaved?.(customer)
      close()
    },
    refreshAfterConflict: initial ? () => cache.invalidateQueries({ queryKey: customerKeys.all }) : undefined,
    onFields: error => {
      setApiFieldErrors(error, customerSchema.shape, form.setError)
      return error instanceof ApiError && error.code === 'DUPLICATE_CUSTOMER_EMAIL'
        && error.fieldErrors.some(field => field.field === 'email')
    },
  })
  const { errors, isSubmitting } = form.formState

  function fieldProps(field: keyof CustomerFormValues) {
    return {
      ...form.register(field), id: id + '-' + field, 'aria-invalid': Boolean(errors[field]),
      'aria-describedby': errors[field] ? id + '-' + field + '-error' : undefined,
    }
  }

  const save: FormEventHandler<HTMLFormElement> = event => {
    void form.handleSubmit(mutation.save)(event)
  }

  return (
    <Dialog open onOpenChange={open => { if (!open && !isSubmitting) close() }}>
      <DialogContent className={nested ? 'z-[71] max-w-md' : 'max-w-md'} overlayClassName={nested ? 'z-[70]' : undefined}
        onCloseAutoFocus={restoreFocus}
        onEscapeKeyDown={event => { if (isSubmitting) event.preventDefault() }}
        onPointerDownOutside={event => { if (isSubmitting) event.preventDefault() }}
      >
        <div className="pr-5">
          <DialogTitle className="text-lg font-semibold">{initial ? 'Edit customer' : 'New customer'}</DialogTitle>
          <DialogDescription className="mt-1 text-sm text-muted-foreground">
            Enter the customer information and contact details.
          </DialogDescription>
        </div>
        <form noValidate className="grid gap-4" onSubmit={save}>
          {mutation.message && <Alert className="border-red-200 bg-red-50 text-destructive">{mutation.message}</Alert>}
          <fieldset disabled={isSubmitting} className="grid min-w-0 gap-3">
            <FormField id={id + '-name'} label="Customer name" required error={errors.name?.message}>
              <Input required maxLength={200} autoComplete="organization" {...fieldProps('name')} />
            </FormField>
            <div className="grid gap-3 sm:grid-cols-2">
              <FormField id={id + '-email'} label="Email" required error={errors.email?.message}>
                <Input type="email" required autoComplete="email" maxLength={254} {...fieldProps('email')} />
              </FormField>
              <FormField id={id + '-phone'} label="Phone number" required error={errors.phone?.message}>
                <Input type="tel" required autoComplete="tel" maxLength={40} {...fieldProps('phone')} />
              </FormField>
            </div>
            <FormField id={id + '-billingAddress'} label="Billing address" required error={errors.billingAddress?.message}>
              <textarea required autoComplete="street-address" maxLength={500}
                className="min-h-20 w-full resize-y rounded-md border border-input bg-card px-3 py-2 text-sm aria-invalid:border-destructive"
                {...fieldProps('billingAddress')} />
            </FormField>
          </fieldset>
          <div className="flex justify-end gap-2">
            <Button variant="outline" disabled={isSubmitting} onClick={close}>Cancel</Button>
            <Button type="submit" disabled={isSubmitting || mutation.blocked}>
              {isSubmitting ? 'Saving…' : initial ? 'Save changes' : 'Create customer'}
            </Button>
          </div>
        </form>
      </DialogContent>
    </Dialog>
  )
}
