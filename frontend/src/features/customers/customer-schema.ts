import { z } from 'zod'

const emailFormat = z.email({ pattern: z.regexes.html5Email })
const phoneFormat = /^(?:\+|00)?(?=(?:[(). -]*[0-9]){7,15}[(). -]*$)[0-9(][0-9(). -]*$/

export const customerSchema = z.object({
  name: z.string().trim().min(1, 'Enter a customer name.').max(200, 'Enter up to 200 characters.'),
  email: z.string().trim().min(1, 'Enter an email address.').max(254, 'Enter up to 254 characters.')
    .refine(value => !value || emailFormat.safeParse(value).success, 'Enter a valid email address.'),
  phone: z.string().trim().min(1, 'Enter a phone number.').max(40, 'Enter up to 40 characters.')
    .refine(value => !value || phoneFormat.test(value), 'Enter a phone number with 7 to 15 digits.'),
  billingAddress: z.string().trim().min(1, 'Enter a billing address.').max(500, 'Enter up to 500 characters.'),
})

export type CustomerFormValues = z.infer<typeof customerSchema>
