import { api } from '../../api/client'

export interface AddRoomRequest {
  roomNumber: number
  floor: number
  roomType: string
  capacity: number
}

export interface AddRoomResponse {
  roomNumber: number
}

export const roomsApi = {
  add: (request: AddRoomRequest) => api.post<AddRoomResponse>('/api/rooms', request),
}
