import { api } from '../../api/client'

export interface CheckInRequest {
  bookingId: string
  email: string
  /** Filled in by the screen from Booking Lookup. Check-in still confirms it is the booking's room. */
  roomNumber: number
}

/** What the Check-in Screen shows the guest once they are checked in. */
export interface CheckInResponse {
  guestName: string
  roomNumber: number
}

/** Booking Lookup's answer. */
export interface BookingRoom {
  bookingId: string
  roomNumber: number
}

export const checkInApi = {
  checkIn: (request: CheckInRequest) => api.post<CheckInResponse>('/api/check-ins', request),
  roomOf: (bookingId: string) => api.get<BookingRoom>(`/api/bookings/${encodeURIComponent(bookingId)}/room`),
}
