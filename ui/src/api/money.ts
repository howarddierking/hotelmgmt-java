/**
 * Formats an amount the API sends as a JSON number (a decimal on the server) for display. The UI
 * never calculates with money: every amount it shows was worked out by the server.
 */
export function money(amount: number | null | undefined): string {
  if (amount === null || amount === undefined) {
    return '—'
  }
  return amount.toLocaleString(undefined, { minimumFractionDigits: 2, maximumFractionDigits: 2 })
}
