import type { Role, UserStatus } from '../services/api/types'

export const ROLE_LABELS: Record<Role, string> = {
  CUSTOMER: 'Cliente',
  COURIER: 'Domiciliario',
  RESTAURANT: 'Restaurante',
  STORE: 'Tienda o comercio',
  ADMIN: 'Administrador',
  SUPERADMIN: 'Superadministrador',
}

export const STATUS_LABELS: Record<UserStatus, string> = {
  ACTIVE: 'Activa',
  PENDING_VERIFICATION: 'Pendiente de revisión',
  SUSPENDED: 'Suspendida',
}

const ACTION_LABELS: Record<string, string> = {
  REGISTERED: 'Cuenta creada',
  LOGIN_SUCCESS: 'Ingreso',
  LOGIN_NEW_DEVICE: 'Ingreso desde un dispositivo nuevo',
  LOGIN_FAILED: 'Intento de ingreso fallido',
  LOGIN_LOCKED: 'Cuenta bloqueada por intentos fallidos',
  LOGIN_BLOCKED: 'Ingreso bloqueado',
  LOGOUT: 'Cierre de sesión',
  SESSION_REVOKED: 'Sesión cerrada a distancia',
  REFRESH_TOKEN_REUSED: 'Sesión cerrada por posible copia',
  EMAIL_VERIFIED: 'Correo verificado',
  PASSWORD_RESET: 'Contraseña restablecida',
  USER_STATUS_CHANGED: 'Cambio de estado de la cuenta',
  STAFF_CREATED: 'Cuenta interna creada',
  DOCUMENT_UPLOADED: 'Documento subido',
  DOCUMENT_DELETED: 'Documento eliminado',
  DOCUMENT_VIEWED: 'Documento consultado por el equipo',
  DOCUMENT_REVIEWED: 'Documento revisado',
  VERIFICATION_REOPENED: 'Cuenta de vuelta a revisión',
  PAYMENT_REGISTERED: 'Pago de comisiones registrado',
  DEBT_ADJUSTED: 'Deuda perdonada',
  ENTRY_REVERSED: 'Movimiento reversado',
  ORDER_CLOSED_BY_STAFF: 'Pedido cerrado por soporte',
  TICKET_RESOLVED: 'Caso de soporte resuelto',
  RATING_HIDDEN: 'Calificación ocultada',
  RATING_RESTORED: 'Calificación visible de nuevo',
  ACCOUNT_DELETED: 'Cuenta eliminada por su titular',
  LOGIN_MFA_FAILED: 'Código de verificación incorrecto',
  MFA_ENABLED: 'Segundo factor activado',
  MFA_DISABLED: 'Segundo factor desactivado',
  MFA_RECOVERY_USED: 'Ingreso con código de respaldo',
  MFA_RECOVERY_REGENERATED: 'Códigos de respaldo renovados',
  MFA_RESET_BY_STAFF: 'Segundo factor retirado por el equipo',
  CHAT_VIEWED: 'Mensajes de un pedido revisados por el equipo',
  PRICING_CHANGED: 'Recargos de domicilio cambiados',
  SOS_STARTED: 'Alerta SOS activada',
  SOS_ENDED: 'Alerta SOS desactivada',
  SOS_VIEWED: 'Alerta SOS revisada por el equipo',
  SOS_ATTENDED: 'Alerta SOS marcada como atendida',
}

export const actionLabel = (action: string) => ACTION_LABELS[action] ?? action

/** Las horas son siempre las de Colombia, sin importar la zona del dispositivo. */
const timeZone = 'America/Bogota'

const dateFormat = new Intl.DateTimeFormat('es-CO', { dateStyle: 'medium', timeStyle: 'short', timeZone })

export const formatDate = (iso: string) => dateFormat.format(new Date(iso))

const timeFormat = new Intl.DateTimeFormat('es-CO', { timeStyle: 'short', timeZone })

export const formatTime = (iso: string) => timeFormat.format(new Date(iso))
