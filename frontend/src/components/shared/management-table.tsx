import { ChevronLeft, ChevronRight, Search, X } from 'lucide-react'
import { useEffect, useId, type ReactNode } from 'react'

import { Badge } from '@/components/ui/badge'
import { Button } from '@/components/ui/button'
import { FormField } from '@/components/ui/form-field'
import { Input } from '@/components/ui/input'
import { Table, TableBody, TableHead, TableHeader, TableRow } from '@/components/ui/table'
import type { PageResponse } from '@/types/api'

import { EmptyState, ErrorState, LoadingState } from './page-state'

export type ArchiveFilter = '' | 'active' | 'archived'
export type Direction = 'ASC' | 'DESC'
export type SortChoices<S extends string> = Record<S, { label: string; asc: string; desc: string; preferred?: Direction }>

export interface ListState<S extends string> {
  search: string
  archive: ArchiveFilter
  sortBy: S
  direction: Direction
  pageNumber: number
  pageSize: number
}

export const selectStyle = 'h-9 w-full min-w-0 rounded-md border border-input bg-card px-2.5 text-sm'

export function ListControls<S extends string>({ state, change, clear, sorts, searchLabel, searchPlaceholder, maxSearch, view }: {
  state: ListState<S>; change: (patch: Partial<ListState<S>>) => void; clear: () => void; sorts: SortChoices<S>
  searchLabel?: string; searchPlaceholder?: string; maxSearch?: number; view?: ReactNode
}) {
  const id = useId()
  return (
    <div className="flex flex-wrap items-end gap-3 border-b px-4 py-3 sm:px-5">
      {view}
      {searchLabel && <>
        <div className="min-w-full flex-1 sm:min-w-56">
          <FormField id={id + '-search'} label={searchLabel}>
            <div className="relative">
              <Search aria-hidden="true" className="pointer-events-none absolute top-2.5 left-2.5 size-4 text-muted-foreground" />
              <Input id={id + '-search'} type="search" className="pl-8" placeholder={searchPlaceholder}
                value={state.search} maxLength={maxSearch} onChange={event => change({ search: event.target.value })} />
            </div>
          </FormField>
        </div>
        <FormField id={id + '-archive'} label="Status">
          <select id={id + '-archive'} className={selectStyle} value={state.archive}
            onChange={event => change({ archive: event.target.value as ArchiveFilter })}>
            <option value="">All statuses</option><option value="active">Active</option><option value="archived">Archived</option>
          </select>
        </FormField>
      </>}
      <FormField id={id + '-sort'} label="Sort by">
        <select id={id + '-sort'} className={selectStyle} value={state.sortBy}
          onChange={event => {
            const sortBy = event.target.value as S
            change({ sortBy, direction: sorts[sortBy].preferred ?? 'ASC' })
          }}>
          {(Object.keys(sorts) as S[]).map(value => <option key={value} value={value}>{sorts[value].label}</option>)}
        </select>
      </FormField>
      <FormField id={id + '-direction'} label="Direction">
        <select id={id + '-direction'} className={selectStyle} value={state.direction}
          onChange={event => change({ direction: event.target.value as Direction })}>
          <option value="ASC">{sorts[state.sortBy].asc}</option><option value="DESC">{sorts[state.sortBy].desc}</option>
        </select>
      </FormField>
      <Button variant="ghost" onClick={clear}><X aria-hidden="true" />Clear filters</Button>
    </div>
  )
}

export function PagedTable<T>({ label, columns, page, pending, error, retry, empty, pageNumber, pageSize, changePage, changeSize, row }: {
  label: string; columns: readonly (string | { label: string; align: 'right' })[]
  page?: PageResponse<T>; pending: boolean; error?: string
  retry: () => void; empty: string; pageNumber: number; pageSize: number; changePage: (value: number) => void
  changeSize: (value: number) => void; row: (item: T) => ReactNode
}) {
  const pages = page?.totalPages ?? 0
  useEffect(() => {
    if (page && pageNumber > 0 && pageNumber >= pages) changePage(Math.max(0, pages - 1))
  }, [page, pageNumber, pages, changePage])
  return (
    <>
      {error && <div className="p-4"><ErrorState message={error} onRetry={retry} /></div>}
      {pending ? <LoadingState label={'Loading ' + label.toLowerCase()} /> : page && (
        page.content.length ? (
          <div className="overflow-x-auto" tabIndex={0} aria-label={label + ' table scroll area'} role="region">
            <Table aria-label={label} className="[&_td]:px-4 [&_th]:px-4 2xl:[&_td]:px-5 2xl:[&_th]:px-5">
              <TableHeader><TableRow>{columns.map(column => {
                const heading = typeof column === 'string' ? column : column.label
                return <TableHead key={heading} className={typeof column !== 'string' && column.align === 'right' ? 'text-right' : undefined}>
                  {heading}
                </TableHead>
              })}</TableRow></TableHeader>
              <TableBody>{page.content.map(row)}</TableBody>
            </Table>
          </div>
        ) : <EmptyState icon={Search} title={empty} />
      )}
      <div className="flex flex-wrap items-center justify-between gap-2 border-t px-4 py-3 text-sm sm:px-5">
        <p className="text-muted-foreground" aria-live="polite">
          {page ? `${page.totalElements.toLocaleString('en-GB')} ${page.totalElements === 1 ? 'result' : 'results'} · Page ${Math.min(pageNumber + 1, pages)} of ${pages}` : 'Page results'}
        </p>
        <div className="flex flex-wrap items-center gap-2">
          <label className="flex items-center gap-2 text-muted-foreground">Rows per page
            <select className="h-8 rounded-md border border-input bg-card px-2 text-foreground" value={pageSize}
              onChange={event => changeSize(Number(event.target.value))}>
              {[10, 20, 50].map(size => <option key={size} value={size}>{size}</option>)}
            </select>
          </label>
          <Button variant="outline" className="h-8" disabled={pending || pageNumber === 0}
            onClick={() => changePage(Math.max(0, Math.min(pageNumber - 1, pages - 1)))}><ChevronLeft aria-hidden="true" />Previous</Button>
          <Button variant="outline" className="h-8" disabled={pending || pageNumber + 1 >= pages}
            onClick={() => changePage(pageNumber + 1)}>Next<ChevronRight aria-hidden="true" /></Button>
        </div>
      </div>
    </>
  )
}

export function ArchiveBadge({ archived }: { archived: boolean }) {
  return <Badge variant={archived ? 'neutral' : 'success'}>{archived ? 'Archived' : 'Active'}</Badge>
}
