import * as DialogPrimitive from '@radix-ui/react-dialog'
import { X } from 'lucide-react'
import type { ComponentProps } from 'react'

import { cn } from '@/lib/utils'

export const Dialog = DialogPrimitive.Root
export const DialogTrigger = DialogPrimitive.Trigger
export const DialogClose = DialogPrimitive.Close
export const DialogTitle = DialogPrimitive.Title
export const DialogDescription = DialogPrimitive.Description

export function DialogContent({ className, children, overlayClassName, ...props }:
  ComponentProps<typeof DialogPrimitive.Content> & { overlayClassName?: string }) {
  return (
    <DialogPrimitive.Portal>
      <DialogPrimitive.Overlay className={cn('fixed inset-0 z-40 bg-slate-950/45', overlayClassName)} />
      <DialogPrimitive.Content
        className={cn(
          'fixed top-1/2 left-1/2 z-50 grid max-h-[85dvh] w-[calc(100%-2rem)] max-w-lg -translate-1/2 gap-4 overflow-y-auto rounded-xl border bg-card p-6 shadow-xl [&_[data-dialog-close]]:absolute [&_[data-dialog-close]]:top-4 [&_[data-dialog-close]]:right-4',
          className,
        )}
        {...props}
      >
        {children}
        <DialogClose data-dialog-close aria-label="Close dialog" className="rounded-md p-1 text-muted-foreground hover:bg-muted">
          <X aria-hidden="true" className="size-4" />
        </DialogClose>
      </DialogPrimitive.Content>
    </DialogPrimitive.Portal>
  )
}
