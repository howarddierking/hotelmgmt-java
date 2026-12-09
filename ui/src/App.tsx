import { useState } from 'react'
import { RegistrationPage } from './features/registration/RegistrationPage'
import { RoomManagementPage } from './features/rooms/RoomManagementPage'
import { BookingPage } from './features/booking/BookingPage'
import { CheckInPage } from './features/checkin/CheckInPage'
import { CheckOutPage } from './features/checkout/CheckOutPage'
import { MaintenancePage } from './features/maintenance/MaintenancePage'
import { SalesReportPage } from './features/sales/SalesReportPage'

/**
 * One entry per implemented slice that has a UI in the model. No router: a tab switch says exactly
 * what the model says without adding a dependency it does not ask for. Revisit when the slice
 * count makes it awkward.
 */
const SLICES = [
  { id: 'register', label: 'Register', render: () => <RegistrationPage /> },
  { id: 'rooms', label: 'Room Management', render: () => <RoomManagementPage /> },
  { id: 'booking', label: 'Booking', render: () => <BookingPage /> },
  { id: 'check-in', label: 'Check-in', render: () => <CheckInPage /> },
  { id: 'check-out', label: 'Check-out', render: () => <CheckOutPage /> },
  { id: 'maintenance', label: 'Maintenance', render: () => <MaintenancePage /> },
  { id: 'sales', label: 'Sales Report', render: () => <SalesReportPage /> },
] as const

export function App() {
  const [active, setActive] = useState<(typeof SLICES)[number]['id']>('register')

  return (
    <>
      <nav className="slice-nav" aria-label="Slices">
        {SLICES.map((slice) => (
          <button
            key={slice.id}
            type="button"
            className={slice.id === active ? 'slice-tab is-active' : 'slice-tab'}
            aria-current={slice.id === active ? 'page' : undefined}
            onClick={() => setActive(slice.id)}
          >
            {slice.label}
          </button>
        ))}
      </nav>
      {SLICES.find((slice) => slice.id === active)?.render()}
    </>
  )
}
