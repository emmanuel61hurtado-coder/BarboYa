import { apiClient } from './client'

const { http } = apiClient

interface Period {
  from: string
  to: string
  delivered: number
  commissionCop: number
  days: { date: string; orders: number; salesCop: number }[]
}

export interface ShopReport extends Period {
  productsCop: number
  ownDeliveryCop: number
  netCop: number
  rejected: number
  cancelled: number
  failed: number
  topProducts: { name: string; quantity: number; salesCop: number }[]
}

export interface PlatformReport extends Period {
  salesCop: number
  shopsWithSales: number
  couriersWithService: number
  newAccounts: number
  ordersByStatus: Record<string, number>
  openTickets: number
  overdueTickets: number
}

export const reportApi = {
  shop: async (from: string, to: string) =>
    (await http.get<ShopReport>('/merchant/reports', { params: { from, to } })).data,
  platform: async (from: string, to: string) =>
    (await http.get<PlatformReport>('/admin/reports', { params: { from, to } })).data,
}
