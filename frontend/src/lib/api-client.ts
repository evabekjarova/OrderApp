import type { ApiProblem, FieldError } from '@/types/api'

type QueryValue = string | number | boolean | null | undefined

type RequestOptions = {
  query?: Record<string, QueryValue | readonly QueryValue[]>
  signal?: AbortSignal
} & (
  | { method?: 'GET'; body?: never }
  | { method: 'POST' | 'PUT' | 'DELETE'; body?: unknown }
)

type ApiErrorKind = 'http' | 'network' | 'invalid-response'

const baseUrl = (import.meta.env.VITE_API_BASE_URL?.trim() || 'http://localhost:8080/api')
  .replace(/\/+$/, '')

export class ApiError extends Error {
  readonly kind: ApiErrorKind
  readonly status?: number
  readonly problem?: ApiProblem
  readonly code?: string
  readonly detail?: string
  readonly fieldErrors: FieldError[]

  constructor(kind: ApiErrorKind, message: string, status?: number, problem?: ApiProblem) {
    super(message)
    this.name = 'ApiError'
    this.kind = kind
    this.status = status
    this.problem = problem
    this.code = problem?.code
    this.detail = problem?.detail
    this.fieldErrors = problem?.fieldErrors ?? []
  }
}

export async function requireJson<T>(request: Promise<T | undefined>): Promise<T> {
  const result = await request
  if (result === undefined || result === null) {
    throw new ApiError('invalid-response', 'The server returned an empty response.')
  }
  return result
}

function isRecord(value: unknown): value is Record<string, unknown> {
  return value != null && typeof value === 'object' && !Array.isArray(value)
}

function readProblem(value: unknown): ApiProblem | undefined {
  if (!isRecord(value)) return undefined

  const fieldErrors = Array.isArray(value.fieldErrors)
    ? value.fieldErrors.filter((entry: unknown): entry is FieldError =>
        isRecord(entry) && typeof entry.field === 'string' && typeof entry.message === 'string',
      )
    : undefined

  return {
    type: typeof value.type === 'string' ? value.type : undefined,
    title: typeof value.title === 'string' ? value.title : undefined,
    status: typeof value.status === 'number' ? value.status : undefined,
    detail: typeof value.detail === 'string' ? value.detail : undefined,
    instance: typeof value.instance === 'string' ? value.instance : undefined,
    code: typeof value.code === 'string' ? value.code : undefined,
    fieldErrors,
  }
}

export async function apiRequest<T>(
  path: `/${string}`,
  { method = 'GET', query, body, signal }: RequestOptions = {},
): Promise<T | undefined> {
  const url = new URL(baseUrl + path)
  for (const [key, value] of Object.entries(query ?? {})) {
    const values = Array.isArray(value) ? value : [value]
    for (const entry of values) {
      if (entry != null) url.searchParams.append(key, String(entry))
    }
  }

  const headers = new Headers({ Accept: 'application/json, application/problem+json' })
  const payload = body === undefined ? undefined : JSON.stringify(body)
  if (payload !== undefined) headers.set('Content-Type', 'application/json')

  let response: Response
  let text: string
  try {
    response = await fetch(url, { method, headers, body: payload, signal, credentials: 'omit' })
    text = response.status === 204 || response.status === 205 ? '' : await response.text()
  } catch (error: unknown) {
    if (signal?.aborted) throw error
    throw new ApiError('network', 'Could not connect to the server.')
  }

  let data: unknown
  if (text.trim()) {
    try {
      data = JSON.parse(text)
    } catch {
      if (response.ok) {
        throw new ApiError('invalid-response', 'The server returned invalid JSON.', response.status)
      }
    }
  }

  if (!response.ok) {
    const problem = readProblem(data)
    const message = problem?.detail || problem?.title || `Request failed (HTTP ${response.status}).`
    throw new ApiError('http', message, response.status, problem)
  }

  return data as T | undefined
}
