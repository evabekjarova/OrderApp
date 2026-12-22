import { ApiError } from './api-client'

export function managementError(error: unknown) {
  if (!(error instanceof ApiError)) return 'Something went wrong. Please try again.'
  if (error.code === 'VERSION_CONFLICT') return 'This record changed. Close and reopen the action to review the latest values before saving.'
  if (error.status === 404) return 'This record is no longer available.'
  if (error.kind === 'network') return 'Could not connect to the server. Check the current record before retrying a change.'
  if (error.code === 'TRANSIENT_LOCK_CONFLICT') return 'This record is busy. Please try again shortly.'
  if (error.code === 'DATA_INTEGRITY_CONFLICT') return 'The change conflicts with existing data.'
  if (error.detail && ['VALIDATION_ERROR', 'BUSINESS_RULE_VIOLATION', 'INVALID_INVENTORY_OPERATION']
    .includes(error.code ?? '')) return error.detail
  return 'The server could not complete this request. Please try again.'
}
