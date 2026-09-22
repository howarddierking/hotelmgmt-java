import { api } from '../../api/client'

export interface RegisterRequest {
  name: string
  email: string
  password: string
}

export interface RegisterResponse {
  email: string
}

export const registrationApi = {
  register: (request: RegisterRequest) =>
    api.post<RegisterResponse>('/api/registrations', request),
}
