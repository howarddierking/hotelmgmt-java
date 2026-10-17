import { api } from '../../api/client'

export interface CheckInRequest {
  bookingId: string
  email: string
}

/** What the Check-in Screen shows the guest once they are checked in. */
export interface CheckInResponse {
  guestName: string
  roomNumber: number
}

export const checkInApi = {
  checkIn: (request: CheckInRequest) => api.post<CheckInResponse>('/api/check-ins', request),
}
