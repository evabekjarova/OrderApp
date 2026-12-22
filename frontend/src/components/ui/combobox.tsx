import { Check, ChevronsUpDown, Search } from 'lucide-react'
import { useCallback, useId, useRef, useState, type KeyboardEvent, type RefCallback } from 'react'

import { Button } from '@/components/ui/button'
import { Input } from '@/components/ui/input'
import { Popover, PopoverContent, PopoverTrigger } from '@/components/ui/popover'
import { cn } from '@/lib/utils'

export interface ComboboxValue {
  id: number
  name: string
}

interface ComboboxProps<T extends ComboboxValue> {
  id: string
  label: string
  placeholder: string
  value: ComboboxValue | null
  options: readonly T[]
  renderOption: (option: T) => string
  onSelect: (option: T) => void
  search: string
  onSearchChange: (search: string) => void
  open: boolean
  onOpenChange: (open: boolean) => void
  loading: boolean
  error?: string
  onRetry: () => void
  invalid?: boolean
  disabled?: boolean
  describedBy?: string
  triggerRef?: RefCallback<HTMLButtonElement>
}

export function Combobox<T extends ComboboxValue>({
  id, label, placeholder, value, options, renderOption, onSelect, search, onSearchChange, open, onOpenChange,
  loading, error, onRetry, invalid, disabled, describedBy, triggerRef,
}: ComboboxProps<T>) {
  const listId = useId()
  const input = useRef<HTMLInputElement>(null)
  const trigger = useRef<HTMLButtonElement>(null)
  const setTrigger = useCallback((node: HTMLButtonElement | null) => {
    trigger.current = node
    triggerRef?.(node)
  }, [triggerRef])
  const tabbing = useRef(false)
  const [highlight, setHighlight] = useState<number | null>(null)
  const choices = loading || error ? [] : options
  const highlighted = choices.findIndex(option => option.id === highlight)
  const activeIndex = highlighted >= 0 ? highlighted : 0
  const active = choices[activeIndex]

  function changeOpen(next: boolean) {
    setHighlight(null)
    onOpenChange(next)
  }

  function optionId(option: T) {
    return listId + '-' + option.id
  }

  function choose(option: T) {
    onSelect(option)
    changeOpen(false)
  }

  function onSearchKey(event: KeyboardEvent<HTMLInputElement>) {
    if (event.key === 'Tab' && !error) {
      tabbing.current = true
      trigger.current?.focus()
      changeOpen(false)
      return
    }

    if (event.key === 'Enter') {
      event.preventDefault()
      if (active) choose(active)
      return
    }

    if (event.key !== 'ArrowDown' && event.key !== 'ArrowUp') return
    event.preventDefault()
    if (!choices.length) return
    const step = event.key === 'ArrowDown' ? 1 : -1
    const index = highlighted < 0 && step < 0 ? choices.length - 1
      : (activeIndex + step + choices.length) % choices.length
    const next = choices[index]
    setHighlight(next.id)
    document.getElementById(optionId(next))?.scrollIntoView?.({ block: 'nearest' })
  }

  return (
    <Popover open={open} onOpenChange={changeOpen}>
      <PopoverTrigger asChild>
        <Button
          id={id}
          ref={setTrigger}
          variant="outline"
          aria-label={value ? label + ': ' + value.name : label}
          aria-haspopup="listbox"
          aria-controls={open ? listId : undefined}
          aria-invalid={invalid}
          aria-describedby={describedBy}
          disabled={disabled}
          className={cn('w-full min-w-0 justify-between bg-card font-normal aria-invalid:border-destructive',
            !value && 'text-muted-foreground')}
          onKeyDown={event => {
            if (event.key === 'ArrowDown' || event.key === 'ArrowUp') {
              event.preventDefault()
              changeOpen(true)
            }
          }}
        >
          <span className="truncate">{value?.name ?? placeholder}</span>
          <ChevronsUpDown aria-hidden="true" className="shrink-0 text-muted-foreground" />
        </Button>
      </PopoverTrigger>
      <PopoverContent
        aria-label={label + ' options'}
        className="flex max-h-(--radix-popover-content-available-height) w-(--radix-popover-trigger-width) flex-col p-1.5"
        onOpenAutoFocus={event => {
          event.preventDefault()
          input.current?.focus()
        }}
        onCloseAutoFocus={event => {
          if (tabbing.current) event.preventDefault()
          tabbing.current = false
        }}
      >
        <div className="relative shrink-0">
          <Search aria-hidden="true" className="pointer-events-none absolute top-2.5 left-2.5 size-4 text-muted-foreground" />
          <Input ref={input} role="combobox" aria-label={'Search ' + label.toLowerCase() + ' by name or number'}
            aria-autocomplete="list" aria-expanded aria-controls={listId}
            aria-activedescendant={active ? optionId(active) : undefined}
            autoComplete="off" placeholder="Search by name or number" className="pl-8"
            value={search} maxLength={200}
            onChange={event => { setHighlight(null); onSearchChange(event.target.value) }}
            onKeyDown={onSearchKey}
          />
        </div>
        <ul id={listId} role="listbox" aria-label={label} aria-busy={loading}
          className="mt-1 min-h-0 max-h-52 overflow-y-auto">
          {choices.map(option => (
            <li key={option.id} id={optionId(option)} role="option" aria-selected={option.id === value?.id}
              onPointerMove={() => setHighlight(option.id)}
              onMouseDown={event => event.preventDefault()}
              onClick={() => choose(option)}
              className={cn('flex cursor-pointer items-center gap-2 rounded-md px-2.5 py-2 text-sm',
                active?.id === option.id && 'bg-accent text-accent-foreground')}>
              <span className="min-w-0 flex-1 wrap-anywhere">{renderOption(option)}</span>
              {option.id === value?.id && <Check aria-hidden="true" className="size-4 shrink-0" />}
            </li>
          ))}
        </ul>
        {loading && <p role="status" className="px-2.5 py-2 text-sm text-muted-foreground">Loading options…</p>}
        {!loading && !error && choices.length === 0 && <p role="status" className="px-2.5 py-2 text-sm text-muted-foreground">No matches.</p>}
        {error && (
          <div role="alert" className="grid gap-2 px-2.5 py-2 text-sm text-destructive">
            <p>{error}</p>
            <Button variant="outline" className="h-7 w-fit" onClick={() => { onRetry(); input.current?.focus() }}>Retry</Button>
          </div>
        )}
      </PopoverContent>
    </Popover>
  )
}
