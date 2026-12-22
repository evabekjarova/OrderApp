import { z } from 'zod'

import { orderBusinessDate } from './order-utils'

const orderDate = z.iso.date({ error: ({ input }) => input === '' || input == null
  ? 'Order date is required.' : 'Enter a valid date.' })
  .refine(value => !value.startsWith('0000'), 'Enter a year from 0001 to 9999.')
  .refine(value => value <= orderBusinessDate(), 'Order date cannot be in the future.')

const filterDate = z.iso.date().refine(value => !value.startsWith('0000'))

export function orderFilterDateError(value: string, latestDate: string, label: 'From date' | 'To date') {
  if (!value) return undefined
  if (!filterDate.safeParse(value).success) return 'Enter a valid date.'
  if (value > latestDate) return `${label} cannot be in the future.`
}

const requiredId = (name: string) => z.string()
  .refine(value => /^\d+$/.test(value) && Number.isSafeInteger(Number(value)) && Number(value) > 0, `Select a ${name}.`)

export const orderSchema = z.object({
  customerId: requiredId('customer'),
  orderDate,
  note: z.string().trim().max(2000, 'Enter up to 2,000 characters.'),
})

export const validQuantity = (value: string) => /^\d+$/.test(value) && Number(value) > 0 && Number(value) <= 2_147_483_647
export const validUnitPrice = (value: string) => /^\d{1,10}(\.\d{1,2})?$/.test(value)

export const itemSchema = z.object({
  productId: requiredId('product'),
  quantity: z.string().trim().refine(validQuantity,
    'Enter a whole quantity from 1 to 2,147,483,647.'),
  unitPrice: z.string().trim().refine(value => !value || validUnitPrice(value),
    'Enter a non-negative price with up to 10 whole digits and 2 decimal places.'),
})

const initialItemValidation = z.array(itemSchema).superRefine((items, context) => {
  const seen = new Set<number>()
  items.forEach((item, index) => {
    const id = Number(item.productId)
    if (!id) return
    if (seen.has(id)) {
      context.addIssue({ code: 'custom', path: [index, 'productId'], message: 'This product is already in the draft.' })
    }
    seen.add(id)
  })
})

export const orderCreationSchema = orderSchema.extend({ items: initialItemValidation })

export const dialogFields = z.object({
  customerId: z.string(), orderDate: z.string(), note: z.string(),
  productId: z.string(), quantity: z.string(), unitPrice: z.string(), reason: z.string(),
  items: z.array(z.object({
    productId: z.string(), quantity: z.string(), unitPrice: z.string(),
    productName: z.string(), catalogPrice: z.string(), stockQuantity: z.number().nullable(),
  })),
})

export type OrderDialogFields = z.infer<typeof dialogFields>
export type InitialOrderItem = OrderDialogFields['items'][number]

export const copySchema = z.object({ orderDate })
export const cancellationSchema = z.object({
  reason: z.string().trim().min(1, 'Enter a cancellation reason.').max(500, 'Enter up to 500 characters.'),
})
