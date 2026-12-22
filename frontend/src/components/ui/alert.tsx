import type { ComponentProps } from 'react'

import { cn } from '@/lib/utils'

export function Alert({ className, ...props }: ComponentProps<'div'>) {
  return <div role="alert" className={cn('flex items-start gap-3 rounded-lg border bg-card p-4 text-sm', className)} {...props} />
}
