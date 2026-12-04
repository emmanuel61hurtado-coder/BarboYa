import { apiClient } from './client'

const { http } = apiClient

export interface EmergencyContact {
  id: string
  name: string
  phone: string
  email: string | null
}

export interface SosLocation {
  latitude: number
  longitude: number
  accuracyM: number | null
  at: string
}

export interface PositionReport {
  latitude: number
  longitude: number
  accuracyM?: number
}

export interface Numbers {
  emergency: string
  policeStation: string
  policePhones: string[]
}

export type SosStatus = 'ACTIVE' | 'SAFE' | 'ATTENDED' | 'EXPIRED'
export type EndedBy = 'USER' | 'CONTACT' | 'STAFF' | 'SYSTEM'

export interface MyAlert {
  id: string
  startedAt: string
  locatedAt: string | null
  acknowledgedAt: string | null
  shareToken: string
  emailed: number
}

export interface CurrentAlert {
  active: MyAlert | null
  closed: { status: SosStatus; endedBy: EndedBy; endedAt: string; note: string | null } | null
}

export interface SharedAlert {
  name: string
  phone: string | null
  status: SosStatus
  startedAt: string
  endedAt: string | null
  endedBy: EndedBy | null
  acknowledged: boolean
  location: SosLocation | null
  numbers: Numbers
}

export interface StaffSosAlert {
  id: string
  name: string
  phone: string
  role: string
  startedAt: string
  acknowledgedAt: string | null
  location: SosLocation | null
  contacts: EmergencyContact[]
}

/** El enlace viaja en un encabezado para que no quede en los registros del servidor. */
const withToken = (token: string) => ({ headers: { 'X-Sos-Token': token } })

export const safetyApi = {
  numbers: async () => (await http.get<Numbers>('/safety/numbers')).data,
  contacts: async () => (await http.get<EmergencyContact[]>('/safety/contacts')).data,
  addContact: async (contact: { name: string; phone: string; email: string; consent: boolean }) =>
    (await http.post<EmergencyContact>('/safety/contacts', { ...contact, email: contact.email || undefined })).data,
  removeContact: async (id: string) => void (await http.delete(`/safety/contacts/${id}`)),

  current: async () => (await http.get<CurrentAlert>('/safety/alert')).data,
  start: async () => (await http.post<MyAlert>('/safety/alert')).data,
  locate: async (position: PositionReport) => void (await http.put('/safety/alert/location', position)),
  end: async () => void (await http.post('/safety/alert/end')),

  shared: async (token: string) => (await http.get<SharedAlert>('/sos/shared', withToken(token))).data,
  acknowledge: async (token: string) => void (await http.post('/sos/shared/acknowledge', null, withToken(token))),
  attended: async (token: string) => void (await http.post('/sos/shared/attended', null, withToken(token))),

  activeCount: async () => (await http.get<{ active: number }>('/admin/sos/count')).data.active,
  activeForStaff: async () => (await http.get<StaffSosAlert[]>('/admin/sos')).data,
  attendByStaff: async (id: string, note: string) => void (await http.post(`/admin/sos/${id}/attend`, { note })),
}
