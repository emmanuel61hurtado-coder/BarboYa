import { apiClient } from './client'
import type { Page } from './types'

const { http } = apiClient

export type ReturnReason = 'RETRACT' | 'DEFECTIVE' | 'WRONG_ITEM' | 'MISSING_ITEM'
export type ReturnStatus =
  | 'REQUESTED'
  | 'ACCEPTED'
  | 'REJECTED'
  | 'REFUNDED'
  | 'CONFIRMED'
  | 'DISPUTED'
  | 'CANCELLED'
export type RefundMethod = 'CASH' | 'NEQUI' | 'BANK_TRANSFER'

export interface ReturnRequest {
  id: string
  number: number
  orderId: string
  orderNumber: number
  reason: ReturnReason
  detail: string
  status: ReturnStatus
  amountCop: number
  response: string | null
  refundMethod: RefundMethod | null
  refundReference: string | null
  respondDueAt: string
  refundDueAt: string
  createdAt: string
  items: { name: string; quantity: number; amountCop: number }[]
}

export interface OrderReturns {
  reasons: ReturnReason[]
  openUntil: string | null
  deliveryFeeCop: number
  items: { itemId: string; name: string; quantity: number; unitPriceCop: number }[]
  requests: ReturnRequest[]
}

const post = async (url: string, body?: unknown) => (await http.post<ReturnRequest>(url, body)).data

export const returnApi = {
  forOrder: async (orderId: string) => (await http.get<OrderReturns>(`/orders/${orderId}/returns`)).data,
  request: (orderId: string, data: { reason: ReturnReason; detail: string; items: { itemId: string; quantity: number }[] }) =>
    post(`/orders/${orderId}/returns`, data),
  cancel: (id: string) => post(`/returns/${id}/cancel`),
  confirm: (id: string) => post(`/returns/${id}/confirm`),
  dispute: (id: string, note: string) => post(`/returns/${id}/dispute`, { note }),
  received: async (open: boolean, page: number) =>
    (await http.get<Page<ReturnRequest>>('/merchant/returns', { params: { open, page } })).data,
  accept: (id: string) => post(`/merchant/returns/${id}/accept`),
  reject: (id: string, note: string) => post(`/merchant/returns/${id}/reject`, { note }),
  refund: (id: string, method: RefundMethod, reference: string) =>
    post(`/merchant/returns/${id}/refund`, { method, reference }),
}
