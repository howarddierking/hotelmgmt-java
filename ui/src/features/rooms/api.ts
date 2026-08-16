import { api } from '../../api/client'

export type RoomType = 'SINGLE' | 'DOUBLE' | 'TWIN' | 'KING' | 'SUITE'

export const ROOM_TYPES: RoomType[] = ['SINGLE', 'DOUBLE', 'TWIN', 'KING', 'SUITE']

export interface Room {
  roomId: string
  roomNumber: string
  roomType: RoomType
  capacity: number
}

export interface RegisterRoomRequest {
  roomNumber: string
  roomType: RoomType
  capacity: number
}

export interface RegisterRoomResponse {
  roomId: string
}

export const roomsApi = {
  list: () => api.get<Room[]>('/api/rooms'),
  register: (request: RegisterRoomRequest) =>
    api.post<RegisterRoomResponse>('/api/rooms', request),
}
