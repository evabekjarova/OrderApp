import type { ReactNode } from 'react'

export function FormField({ id, label, error, action, required, children }: {
  id: string
  label: string
  error?: string
  action?: ReactNode
  required?: boolean
  children: ReactNode
}) {
  return (
    <div className="grid min-w-0 content-start gap-1.5">
      <div className="flex items-center justify-between gap-2">
        <label htmlFor={id} className="text-sm font-semibold">
          {label}{required && <span aria-hidden="true" className="ml-1 text-destructive">*</span>}
        </label>
        {action}
      </div>
      {children}
      {error && <p id={id + '-error'} className="text-xs font-medium text-destructive">{error}</p>}
    </div>
  )
}
