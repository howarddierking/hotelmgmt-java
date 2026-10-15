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

/** One row of the Room Inventory read model. */
export interface InventoryRoom {
  roomNumber: number
  floor: number
  roomType: string
  capacity: number
}

export interface RoomInventoryResponse {
  rooms: InventoryRoom[]
}

export const roomsApi = {
  add: (request: AddRoomRequest) => api.post<AddRoomResponse>('/api/rooms', request),
  list: () => api.get<RoomInventoryResponse>('/api/rooms'),
}
