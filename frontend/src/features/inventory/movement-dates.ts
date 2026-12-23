export function localCalendarDate(date = new Date()): string {
  return [
    String(date.getFullYear()).padStart(4, '0'),
    String(date.getMonth() + 1).padStart(2, '0'),
    String(date.getDate()).padStart(2, '0'),
  ].join('-')
}

/** Converts a local calendar boundary to the API's UTC LocalDateTime format. */
export function movementDateBoundary(value: string, followingDay = false): string | null {
  if (!/^(?!0000)\d{4}-\d{2}-\d{2}$/.test(value)) return null
  const calendarDate = new Date(value + 'T00:00:00Z')
  if (!Number.isFinite(calendarDate.getTime()) || calendarDate.toISOString().slice(0, 10) !== value) return null

  const midnight = new Date(0)
  midnight.setHours(0, 0, 0, 0)
  // Advance the calendar date before converting to UTC. Local days can be shorter or longer than 24 hours.
  midnight.setFullYear(calendarDate.getUTCFullYear(), calendarDate.getUTCMonth(),
    calendarDate.getUTCDate() + Number(followingDay))
  const utc = midnight.toISOString()
  return /^(?!0000)\d{4}-/.test(utc) ? utc.slice(0, 19) : null
}
