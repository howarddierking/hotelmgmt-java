import { api } from '../../api/client'

export interface AvailabilitySearch {
  checkIn: string
  checkOut: string
  capacity: number
  /** A room type, or ANY_ROOM_TYPE. Required: there is no default. */
  roomType: string
}

/** The Booking Screen's explicit "rooms of any type" choice. The server reserves it; see RoomTypes. */
export const ANY_ROOM_TYPE = 'Any'

export interface AvailableRoom {
  roomNumber: number
  roomType: string
  capacity: number
}

export interface AvailabilityResponse {
  rooms: AvailableRoom[]
}

export interface BookRoomRequest {
  email: string
  roomNumber: number
  checkIn: string
  checkOut: string
}

export interface BookRoomResponse {
  bookingId: string
}

export const bookingApi = {
  book: (request: BookRoomRequest) => api.post<BookRoomResponse>('/api/bookings', request),
  search: (search: AvailabilitySearch) => {
    const params = new URLSearchParams({
      roomType: search.roomType.trim(),
      checkIn: search.checkIn,
      checkOut: search.checkOut,
      capacity: String(search.capacity),
    })
    return api.get<AvailabilityResponse>(`/api/rooms/availability?${params}`)
  },
}
