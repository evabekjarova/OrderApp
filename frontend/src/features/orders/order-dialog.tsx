import { zodResolver } from '@hookform/resolvers/zod'
import { Plus } from 'lucide-react'
import { useId, useRef, useState, type FormEventHandler } from 'react'
import { Controller, useForm } from 'react-hook-form'
import { z } from 'zod'

import { Alert } from '@/components/ui/alert'
import { Button } from '@/components/ui/button'
import type { ComboboxValue } from '@/components/ui/combobox'
import { Dialog, DialogContent, DialogDescription, DialogTitle } from '@/components/ui/dialog'
import { FormField } from '@/components/ui/form-field'
import { Input } from '@/components/ui/input'
import { CustomerFormDialog } from '@/features/customers/customer-create-dialog'
import type { ProductOption } from '@/features/products/product-api'
import { ApiError } from '@/lib/api-client'
import { cn } from '@/lib/utils'

import { CustomerLookup, ProductLookup } from './order-fields'
import { InitialOrderItems, InitialOrderTotal } from './order-initial-items'
import { cancellationSchema, copySchema, dialogFields, itemSchema, orderCreationSchema, orderSchema,
  type OrderDialogFields as Fields } from './order-schemas'
import type { OrderCommand, OrderDetail, OrderItem, OrderStatus } from './order-types'
import { formatMoney, orderBusinessDate, orderErrorMessage, transitionLabels } from './order-utils'

export type OrderAction =
  | { kind: 'create' }
  | { kind: 'update' | 'delete' | 'add-item'; order: OrderDetail }
  | { kind: 'edit-item' | 'delete-item'; order: OrderDetail; item: OrderItem }
  | { kind: 'transition'; order: OrderDetail; target: OrderStatus }
  | { kind: 'copy'; order: { id: number; orderNumber: string } }

const optionalReason = z.object({ reason: z.string().trim().max(500, 'Enter up to 500 characters.') })
const textareaClass = 'min-h-20 w-full resize-y rounded-md border border-input bg-card px-3 py-2 text-sm aria-invalid:border-destructive'

function schemaFor(action: OrderAction) {
  switch (action.kind) {
    case 'create': return orderCreationSchema
    case 'update': return orderSchema
    case 'add-item':
    case 'edit-item': return itemSchema
    case 'copy': return copySchema
    case 'transition': return action.target === 'CANCELLED' ? cancellationSchema : optionalReason
    default: return null
  }
}

function dialogText(action: OrderAction): [string, string, string] {
  switch (action.kind) {
    case 'create': return ['New order', 'The order number is assigned when the draft is created.', 'Create order']
    case 'update': return ['Edit order', 'Update the customer, order date, or note.', 'Save changes']
    case 'copy': return ['Copy order', `${action.order.orderNumber} will be copied into a new draft with the chosen date.`, 'Copy as draft']
    case 'delete': return ['Delete draft', `Delete draft ${action.order.orderNumber}? It will no longer appear in Orders.`, 'Delete order']
    case 'add-item': return ['Add item', 'Choose a product and enter the quantity and unit price.', 'Add item']
    case 'edit-item': return ['Edit item', 'The original unit price is preserved unless you change it or choose another product.', 'Save item']
    case 'delete-item': return ['Remove item', `Remove ${action.item.productName} from this draft?`, 'Remove item']
    case 'transition': {
      const title = transitionLabels[action.target]
      if (action.target === 'CONFIRMED') return [title, 'Confirmation deducts stock for all order items. Verify the quantities before proceeding.', title]
      if (action.target === 'CANCELLED') return [title, action.order.status === 'DRAFT'
        ? 'Cancelling this draft does not change inventory.'
        : 'Cancelling this order restores its previously deducted inventory.', title]
      return [title, `Apply this status change to ${action.order.orderNumber}?`, title]
    }
  }
}

function commandFor(action: OrderAction, values: Fields, historicalPrice: string | null): OrderCommand {
  const header = {
    customerId: Number(values.customerId), orderDate: values.orderDate, note: values.note.trim() || null,
  }
  const item = {
    productId: Number(values.productId), quantity: Number(values.quantity), unitPrice: values.unitPrice.trim() || historicalPrice,
  }

  switch (action.kind) {
    case 'create': return { kind: 'create', body: { ...header, items: values.items.map(line => ({
      productId: Number(line.productId), quantity: Number(line.quantity), unitPrice: line.unitPrice.trim() || null,
    })) } }
    case 'update': return { kind: 'update', id: action.order.id, version: action.order.version, body: header }
    case 'copy': return { kind: 'copy', id: action.order.id, orderDate: values.orderDate }
    case 'delete': return { kind: 'delete', id: action.order.id, version: action.order.version }
    case 'add-item': return { kind: 'add-item', id: action.order.id, version: action.order.version, body: item }
    case 'edit-item': return { kind: 'edit-item', id: action.order.id, itemId: action.item.id, version: action.order.version, body: item }
    case 'delete-item': return { kind: 'delete-item', id: action.order.id, itemId: action.item.id, version: action.order.version }
    case 'transition': return { kind: 'transition', id: action.order.id, version: action.order.version,
      targetStatus: action.target, reason: values.reason.trim() || null }
  }
}

type HeaderField = Exclude<keyof Fields, 'items'>

function errorField(field: string, itemCount: number) {
  const indexed = /(?:^|\.)items\[(\d+)\]\.(productId|quantity|unitPrice)$/.exec(field)
  if (indexed) {
    const index = Number(indexed[1])
    if (index < itemCount) return `items.${index}.${indexed[2] as 'productId' | 'quantity' | 'unitPrice'}` as const
    return undefined
  }
  const name = field.split('.').at(-1) ?? field
  if (name !== 'items' && Object.hasOwn(dialogFields.shape, name)) return name as HeaderField
}

export function OrderDialog({ action, submit, close, restoreFocus }: {
  action: OrderAction
  submit: (command: OrderCommand) => Promise<void>
  close: () => void
  restoreFocus: (event: Event) => void
}) {
  const prefix = useId()
  const initialItem = action.kind === 'edit-item' ? action.item : undefined
  const [customer, setCustomer] = useState<ComboboxValue | null>(action.kind === 'update' ? {
    id: action.order.customerId, name: action.order.customerName,
  } : null)
  const [product, setProduct] = useState<ComboboxValue | ProductOption | null>(initialItem ? {
    id: initialItem.productId, name: initialItem.productName,
  } : null)
  const [feedback, setFeedback] = useState('')
  const [requiresReopen, setRequiresReopen] = useState(false)
  const [creatingCustomer, setCreatingCustomer] = useState(false)
  const createCustomerButton = useRef<HTMLButtonElement>(null)
  const saving = useRef(false)
  const latestOrderDate = orderBusinessDate()
  const schema = dialogFields.superRefine((values, context) => {
    const parsed = schemaFor(action)?.safeParse(values)
    if (parsed && !parsed.success) {
      for (const issue of parsed.error.issues) context.addIssue({ code: 'custom', path: issue.path, message: issue.message })
    }
  })
  const form = useForm<Fields>({
    resolver: zodResolver(schema),
    defaultValues: {
      customerId: customer ? String(customer.id) : '',
      orderDate: action.kind === 'update' ? action.order.orderDate : latestOrderDate,
      note: action.kind === 'update' ? action.order.note ?? '' : '',
      productId: initialItem ? String(initialItem.productId) : '', quantity: String(initialItem?.quantity ?? 1),
      unitPrice: initialItem?.unitPrice ?? '', reason: '',
      items: [],
    },
  })
  const { errors, isSubmitting } = form.formState
  const creatingOrder = action.kind === 'create'
  const headerForm = creatingOrder || action.kind === 'update'
  const itemForm = action.kind === 'add-item' || action.kind === 'edit-item'
  const keepsSnapshot = initialItem && product?.id === initialItem.productId
  const defaultPrice = keepsSnapshot ? initialItem.unitPrice : product && 'unitPrice' in product ? product.unitPrice : null
  const cancelling = action.kind === 'transition' && action.target === 'CANCELLED'
  const destructive = cancelling || action.kind === 'delete' || action.kind === 'delete-item'
  const [title, description, buttonText] = dialogText(action)

  const fieldProps = (name: HeaderField) => ({
    id: prefix + '-' + name,
    'aria-invalid': Boolean(errors[name]),
    'aria-describedby': errors[name] ? prefix + '-' + name + '-error' : undefined,
    ...form.register(name),
  })

  const save: FormEventHandler<HTMLFormElement> = event => {
    void form.handleSubmit(async values => {
      if (saving.current || requiresReopen) return
      saving.current = true
      setFeedback('')
      const historicalPrice = initialItem && Number(values.productId) === initialItem.productId ? initialItem.unitPrice : null
      try {
        await submit(commandFor(action, values, historicalPrice))
        close()
      } catch (error) {
        if (error instanceof ApiError) {
          for (const { field, message } of error.fieldErrors) {
            const name = errorField(field, values.items.length)
            if (name) form.setError(name, { type: 'server', message })
          }
          if (error.code === 'VERSION_CONFLICT' || (error.status === 404 && action.kind !== 'create')) setRequiresReopen(true)
          if (itemForm && error.code === 'BUSINESS_RULE_VIOLATION' && error.detail?.includes('already in order')) {
            form.setError('productId', { type: 'server', message: 'This product is already in the order.' })
          }
        }
        setFeedback(orderErrorMessage(error))
      } finally {
        saving.current = false
      }
    })(event)
  }

  return (
    <>
      <Dialog open onOpenChange={open => { if (!open && !isSubmitting && !creatingCustomer) close() }}>
        <DialogContent
          className={creatingOrder ? 'flex max-h-[90dvh] max-w-4xl flex-col overflow-hidden' : undefined}
          onCloseAutoFocus={restoreFocus}
          onEscapeKeyDown={event => { if (isSubmitting || creatingCustomer) event.preventDefault() }}
          onInteractOutside={event => { if (isSubmitting || creatingCustomer) event.preventDefault() }}>
          <div className="shrink-0 pr-5">
            <DialogTitle className="text-lg font-semibold">{title}</DialogTitle>
            <DialogDescription className="mt-1 text-sm text-muted-foreground">{description}</DialogDescription>
          </div>
          <form noValidate onSubmit={save} className={cn('gap-4', creatingOrder ? 'flex min-h-0 flex-1 flex-col' : 'grid')}>
            <div className={cn('grid content-start gap-4',
              creatingOrder && 'min-h-0 flex-1 overflow-y-auto px-1 py-1')}>
              {feedback && <Alert className="border-red-200 bg-red-50 text-destructive">{feedback}</Alert>}
              <fieldset disabled={isSubmitting} className={cn('grid min-w-0 gap-4',
                creatingOrder && 'sm:grid-cols-[minmax(0,2fr)_minmax(0,1fr)]')}>
                {creatingOrder && <h3 className="col-span-full text-base font-semibold">Order information</h3>}
                {headerForm && <Controller name="customerId" control={form.control} render={({ field }) => (
                  <CustomerLookup value={customer} error={errors.customerId?.message} triggerRef={field.ref}
                    onChange={option => { setCustomer(option); field.onChange(String(option.id)); field.onBlur() }}
                    action={<Button ref={createCustomerButton} variant="ghost" className="h-7 px-2 text-accent-foreground"
                      onClick={() => setCreatingCustomer(true)}>
                      <Plus aria-hidden="true" />New customer
                    </Button>}
                  />
                )} />}
                {(headerForm || action.kind === 'copy') && (
                  <div className="self-end">
                    <FormField id={prefix + '-orderDate'} label="Order date" error={errors.orderDate?.message}>
                      <Input type="date" max={latestOrderDate} required {...fieldProps('orderDate')} />
                    </FormField>
                  </div>
                )}
                {headerForm && (
                  <div className="col-span-full">
                    <FormField id={prefix + '-note'} label="Note (optional)" error={errors.note?.message}>
                      <textarea className={textareaClass} maxLength={2000} {...fieldProps('note')} />
                    </FormField>
                  </div>
                )}
                {creatingOrder && <InitialOrderItems form={form} id={prefix} />}
                {itemForm && (
                  <>
                    <Controller name="productId" control={form.control} render={({ field }) => (
                      <ProductLookup value={product} error={errors.productId?.message} triggerRef={field.ref} onChange={option => {
                        if (Number(field.value) !== option.id) {
                          form.setValue('unitPrice', option.id === initialItem?.productId ? initialItem.unitPrice : '', {
                            shouldValidate: Boolean(errors.unitPrice),
                          })
                        }
                        setProduct(option.id === initialItem?.productId ? { ...option, name: initialItem.productName } : option)
                        field.onChange(String(option.id))
                        field.onBlur()
                      }} />
                    )} />
                    <div className="grid grid-cols-2 gap-3">
                      <FormField id={prefix + '-quantity'} label="Quantity" error={errors.quantity?.message}>
                        <Input inputMode="numeric" {...fieldProps('quantity')} />
                      </FormField>
                      <FormField id={prefix + '-unitPrice'} label="Unit price (EUR)" error={errors.unitPrice?.message}>
                        <Input inputMode="decimal" placeholder={defaultPrice ? formatMoney(defaultPrice) : 'Catalog price'}
                          {...fieldProps('unitPrice')} />
                      </FormField>
                    </div>
                    <p className="text-xs text-muted-foreground">
                      {keepsSnapshot ? 'Leave the price blank to keep the original price.'
                        : 'Leave the price blank to use the catalog price.'} Stock is checked at confirmation.
                    </p>
                  </>
                )}
                {action.kind === 'transition' && (
                  <FormField id={prefix + '-reason'} label={cancelling ? 'Cancellation reason' : 'Reason (optional)'} error={errors.reason?.message}>
                    <textarea className={textareaClass} maxLength={500} {...fieldProps('reason')} />
                  </FormField>
                )}
              </fieldset>
            </div>
            <div className={cn('flex flex-wrap items-center gap-2',
              creatingOrder ? 'shrink-0 justify-between border-t bg-card pt-3' : 'justify-end')}>
              {creatingOrder && <InitialOrderTotal control={form.control} />}
              <div className="ml-auto flex flex-wrap gap-2">
                <Button variant="outline" onClick={close} disabled={isSubmitting}>Close</Button>
                <Button type="submit" disabled={isSubmitting || requiresReopen}
                  className={destructive ? 'bg-destructive hover:bg-red-800' : undefined}>
                  {isSubmitting ? 'Saving…' : buttonText}
                </Button>
              </div>
            </div>
          </form>
        </DialogContent>
      </Dialog>
      {creatingCustomer && (
        <CustomerFormDialog nested
          close={() => setCreatingCustomer(false)}
          onSaved={option => {
            setCustomer(option)
            form.setValue('customerId', String(option.id), { shouldValidate: true, shouldDirty: true, shouldTouch: true })
          }}
          restoreFocus={event => { event.preventDefault(); createCustomerButton.current?.focus() }}
        />
      )}
    </>
  )
}
