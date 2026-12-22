import { useMutation } from '@tanstack/react-query'
import { useRef, useState } from 'react'
import type { FieldValues, Path, UseFormSetError } from 'react-hook-form'
import { toast } from 'sonner'

import { ApiError } from '@/lib/api-client'
import { managementError } from '@/lib/management-error'

export function setApiFieldErrors<T extends FieldValues>(
  error: unknown, fields: Record<string, unknown>, setError: UseFormSetError<T>, aliases: Record<string, string> = {},
) {
  if (!(error instanceof ApiError)) return
  for (const { field, message } of error.fieldErrors) {
    const key = field.split('.').at(-1) ?? field
    const name = aliases[key] ?? key
    if (Object.hasOwn(fields, name)) setError(name as Path<T>, { type: 'server', message })
  }
}

export function useManagedSave<TInput, TResult>({
  execute, success, onSaved, refreshAfterConflict, onFields,
}: {
  execute: (input: TInput) => Promise<TResult>
  success: string
  onSaved: (data: TResult) => void | Promise<void>
  refreshAfterConflict?: () => void | Promise<void>
  onFields?: (error: unknown) => boolean | void
}) {
  const mutation = useMutation({ mutationFn: execute, retry: false })
  const submitting = useRef(false)
  const [message, setMessage] = useState('')
  const [blocked, setBlocked] = useState(false)
  const [busy, setBusy] = useState(false)

  async function save(input: TInput) {
    if (submitting.current || blocked) return
    submitting.current = true
    setBusy(true)
    setMessage('')
    try {
      const result = await mutation.mutateAsync(input)
      await onSaved(result)
      toast.success(success)
    } catch (error) {
      const fieldFeedback = onFields?.(error)
      const feedback = managementError(error)
      if (!fieldFeedback) setMessage(feedback)
      if (error instanceof ApiError && (error.code === 'VERSION_CONFLICT' || error.status === 404) && refreshAfterConflict) {
        setBlocked(true)
        toast.warning(feedback)
        await refreshAfterConflict()
      } else if (!(error instanceof ApiError) || error.kind === 'network' || (error.status ?? 0) >= 500) {
        toast.error(feedback)
      }
    } finally {
      submitting.current = false
      setBusy(false)
    }
  }

  return { save, busy, message, blocked }
}
