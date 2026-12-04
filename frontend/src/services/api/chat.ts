import { apiClient } from './client'

const { http } = apiClient

export type Party = 'CUSTOMER' | 'BUSINESS' | 'COURIER'

export interface ChatMessage {
  id: string
  mine: boolean
  body: string
  at: string
}

export interface Conversation {
  party: Party
  name: string
  open: boolean
  unread: number
  messages: ChatMessage[]
}

export interface Transcript {
  from: Party
  sender: string
  to: Party
  body: string
  at: string
}

export const chatApi = {
  unread: async () => (await http.get<{ orderId: string; count: number }[]>('/chat/unread')).data,
  conversations: async (orderId: string) => (await http.get<Conversation[]>(`/chat/orders/${orderId}`)).data,
  send: async (orderId: string, to: Party, body: string) =>
    (await http.post<ChatMessage>(`/chat/orders/${orderId}`, { to, body })).data,
  markRead: async (orderId: string, from: Party) => void (await http.post(`/chat/orders/${orderId}/read`, { from })),
  review: async (orderId: string) => (await http.get<Transcript[]>(`/admin/orders/${orderId}/messages`)).data,
}
