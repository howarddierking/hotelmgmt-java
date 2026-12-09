import { useCallback, useEffect, useState } from 'react'
import { api } from '../../api/client'
import { money } from '../../api/money'

interface SalesReport {
  totalRevenue: number
  transactionCount: number
  averageBookingValue: number
}

/**
 * The UI half of the `view_sales_report` slice: the Manager's Sales Report UI.
 *
 * Only settled folios count: what guests actually paid. Until the first folio is settled there is
 * nothing to report, and the screen says so.
 */
export function SalesReportPage() {
  const [report, setReport] = useState<SalesReport | null | undefined>(undefined)
  const [error, setError] = useState<string | null>(null)

  const load = useCallback(async () => {
    try {
      const result = await api.get<{ report: SalesReport | null }>('/api/sales-report')
      setReport(result.report)
      setError(null)
    } catch {
      setError('Could not load the sales report')
    }
  }, [])

  useEffect(() => {
    void load()
  }, [load])

  return (
    <main className="page">
      <header>
        <h1>Sales Report</h1>
        <p className="subtitle">What the hotel has taken in from settled stays.</p>
      </header>

      <section className="card">
        {error && <p className="error">{error}</p>}
        {report === null && <p className="muted">No bookings have been settled yet.</p>}
        {report && (
          <table>
            <tbody>
              <tr>
                <th>Total revenue</th>
                <td>{money(report.totalRevenue)}</td>
              </tr>
              <tr>
                <th>Settled bookings</th>
                <td>{report.transactionCount}</td>
              </tr>
              <tr>
                <th>Average booking value</th>
                <td>{money(report.averageBookingValue)}</td>
              </tr>
            </tbody>
          </table>
        )}
        <button type="button" className="secondary" onClick={() => void load()}>
          Refresh
        </button>
      </section>
    </main>
  )
}
