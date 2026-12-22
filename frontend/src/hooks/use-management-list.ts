import { useState } from 'react'
import type { Direction, ListState, ArchiveFilter } from '@/components/shared/management-table'
import { useDebouncedValue } from './use-debounced-value'

export function useManagementList<S extends string>(sortBy: S, direction: Direction = 'ASC', archive: ArchiveFilter = '') {
  const defaults: ListState<S> = { search: '', archive, sortBy, direction, pageNumber: 0, pageSize: 10 }
  const [state, setState] = useState(defaults)
  const search = useDebouncedValue(state.search.trim())
  function change(patch: Partial<ListState<S>>) {
    setState(current => ({ ...current, pageNumber: 0, ...patch }))
  }
  return {
    state, change, clear: () => change({ ...defaults, pageSize: state.pageSize }),
    query: {
      search: search || undefined, archived: state.archive ? state.archive === 'archived' : undefined,
      sortBy: state.sortBy, direction: state.direction, pageNumber: state.pageNumber, pageSize: state.pageSize,
    },
    waiting: search !== state.search.trim(),
  }
}

