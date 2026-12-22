const dateFormat = new Intl.DateTimeFormat('en-GB', { day: '2-digit', month: 'short', year: 'numeric', timeZone: 'UTC' })
const timeFormat = new Intl.DateTimeFormat('en-GB', {
  day: '2-digit', month: 'short', year: 'numeric', hour: '2-digit', minute: '2-digit', timeZone: 'UTC',
  timeZoneName: 'short',
})
const euros = new Intl.NumberFormat('en-IE', { style: 'currency', currency: 'EUR' })

export function formatDate(value: string) {
  return dateFormat.format(new Date(`${value}T00:00:00Z`))
}

export function formatTimestamp(value: string) {
  return timeFormat.format(new Date(`${value}Z`))
}

export function formatMoney(value: string) {
  const [whole, fraction = ''] = value.split('.')
  return euros.formatToParts(BigInt(whole)).map(part =>
    part.type === 'fraction' ? fraction.padEnd(2, '0') : part.value,
  ).join('')
}
