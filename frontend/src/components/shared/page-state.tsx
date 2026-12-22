import { AlertCircle, type LucideIcon } from 'lucide-react'
import type { ReactNode } from 'react'

import { Alert } from '@/components/ui/alert'
import { Button } from '@/components/ui/button'
import { Skeleton } from '@/components/ui/skeleton'

interface EmptyStateProps {
  icon: LucideIcon
  title: string
  description?: string
  action?: ReactNode
}

export function EmptyState({ icon: Icon, title, description, action }: EmptyStateProps) {
  return (
    <div className="flex flex-col items-center px-2 py-12 text-center sm:py-14">
      <span className="mb-3 grid size-11 place-items-center rounded-lg bg-accent text-accent-foreground">
        <Icon aria-hidden="true" className="size-5" />
      </span>
      <p className="text-sm font-semibold">{title}</p>
      {description && <p className="mt-1 max-w-sm text-sm leading-relaxed text-muted-foreground">{description}</p>}
      {action && <div className="mt-4">{action}</div>}
    </div>
  )
}

export function LoadingState({ label = 'Loading' }: { label?: string }) {
  return (
    <div role="status" className="grid gap-3 p-5">
      <span className="sr-only">{label}</span>
      <Skeleton className="h-8 w-full" />
      <Skeleton className="h-8 w-full" />
      <Skeleton className="h-8 w-3/4" />
    </div>
  )
}

export function ErrorState({ message, onRetry }: { message: string; onRetry?: () => void }) {
  return (
    <Alert className="border-red-200 bg-red-50">
      <AlertCircle aria-hidden="true" className="size-5 shrink-0 text-destructive" />
      <div>
        <p className="font-semibold">Unable to load this content</p>
        <p className="mt-1 text-muted-foreground">{message}</p>
        {onRetry && <Button variant="outline" className="mt-3" onClick={onRetry}>Try again</Button>}
      </div>
    </Alert>
  )
}
