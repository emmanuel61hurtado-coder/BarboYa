import { apiClient } from './client'

const { http } = apiClient

export interface Inbox {
  unread: number
  items: { id: string; title: string; body: string; url: string; at: string; read: boolean }[]
}

export const notificationApi = {
  inbox: async () => (await http.get<Inbox>('/notifications')).data,
  readAll: async () => void (await http.post('/notifications/read')),
  pushSetup: async () => (await http.get<{ enabled: boolean; publicKey: string }>('/notifications/push')).data,
  subscribe: async (subscription: { endpoint: string; p256dh: string; auth: string }) =>
    void (await http.put('/notifications/push', subscription)),
  unsubscribe: async (endpoint: string) =>
    void (await http.delete('/notifications/push', { data: { endpoint } })),
}
