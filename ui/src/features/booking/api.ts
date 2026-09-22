import { api } from '../../api/client'

export interface AvailabilitySearch {
  checkIn: string
  checkOut: string
  capacity: number
  /** Blank means any type. Not something the model declares — see BookingPage. */
  roomType?: string
}

export interface AvailableRoom {
  roomNumber: number
  roomType: string
  capacity: number
}

export interface AvailabilityResponse {
  rooms: AvailableRoom[]
}

export const bookingApi = {
  search: (search: AvailabilitySearch) => {
    const params = new URLSearchParams({
      checkIn: search.checkIn,
      checkOut: search.checkOut,
      capacity: String(search.capacity),
    })
    if (search.roomType?.trim()) {
      params.set('roomType', search.roomType.trim())
    }
    return api.get<AvailabilityResponse>(`/api/rooms/availability?${params}`)
  },
}
