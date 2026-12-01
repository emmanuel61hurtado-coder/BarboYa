import { apiClient } from './client'
import type { AuditEvent, Page, User, UserStatus } from './types'
import type { Order } from './commerce'

const { http } = apiClient

export interface ChainAnchor {
  id: string
  kind: 'ORDER_DELIVERED' | 'RATING' | 'RATING_VISIBILITY'
  status: 'PENDING' | 'SENT' | 'CONFIRMED' | 'FAILED'
  txHash: string | null
  lastError: string | null
  createdAt: string
}

export interface PricingRules {
  nightPercent: number
  nightFrom: number
  nightTo: number
  demandPercent: number
  demandMinWaiting: number
  weatherPercent: number
  weatherUntil: string | null
  maxTotalPercent: number
}

export type PricingChange = Omit<PricingRules, 'weatherUntil' | 'maxTotalPercent'> & { weatherHours: number }

export interface ChainOverview {
  enabled: boolean
  pending: number
  sent: number
  confirmed: number
  failed: number
  recent: ChainAnchor[]
}

export interface NewAdmin {
  fullName: string
  email: string
  phone: string
  password: string
}

export const adminApi = {
  users: async (page: number, status?: UserStatus) =>
    (await http.get<Page<User>>('/admin/users', { params: { page, size: 20, status } })).data,
  changeStatus: async (id: string, status: 'ACTIVE' | 'SUSPENDED', reason: string) =>
    (await http.patch<User>(`/admin/users/${id}/status`, { status, reason })).data,
  orders: async ({ finished, number, page }: { finished: boolean; number?: number; page: number }) =>
    (await http.get<Page<Order>>('/admin/orders', { params: { finished, number, page } })).data,
  order: async (id: string) => (await http.get<Order>(`/admin/orders/${id}`)).data,
  closeOrder: async (id: string, reason: string) =>
    (await http.post<Order>(`/admin/orders/${id}/close`, { reason })).data,
  courierActivity: async (year: number, quarter: number) =>
    (
      await http.get<{
        activeCouriers: number
        couriers: { courierId: string; name: string; minutes: number; services: number }[]
      }>('/admin/couriers/activity', { params: { year, quarter } })
    ).data,
  chain: async () => (await http.get<ChainOverview>('/admin/blockchain')).data,
  retryAnchor: async (id: string) => (await http.post<ChainAnchor>(`/admin/blockchain/${id}/retry`)).data,
  resetMfa: async (id: string, reason: string) =>
    void (await http.post(`/admin/users/${id}/mfa/reset`, { reason })),
  pricing: async () => (await http.get<PricingRules>('/admin/pricing')).data,
  changePricing: async (change: PricingChange) => (await http.put<PricingRules>('/admin/pricing', change)).data,
  createAdmin: async (data: NewAdmin) => (await http.post<User>('/admin/staff', data)).data,
  audit: async (page: number) =>
    (await http.get<Page<AuditEvent>>('/admin/audit', { params: { page, size: 30 } })).data,
}
