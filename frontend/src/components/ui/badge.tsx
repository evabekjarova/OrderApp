import { cva, type VariantProps } from 'class-variance-authority'
import type { ComponentProps } from 'react'

import { cn } from '@/lib/utils'

const badgeVariants = cva('inline-flex items-center gap-1 rounded-md px-2 py-0.5 text-xs font-semibold', {
  variants: {
    variant: {
      default: 'bg-accent text-accent-foreground',
      neutral: 'bg-muted text-muted-foreground',
      success: 'bg-emerald-50 text-emerald-800',
      warning: 'bg-amber-50 text-amber-900',
      destructive: 'bg-red-50 text-destructive',
    },
  },
  defaultVariants: { variant: 'default' },
})

export function Badge({
  className, variant, ...props
}: ComponentProps<'span'> & VariantProps<typeof badgeVariants>) {
  return <span className={cn(badgeVariants({ variant }), className)} {...props} />
}
