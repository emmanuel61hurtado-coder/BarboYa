/** Hoy en Colombia como AAAA-MM-DD, sin importar la zona del dispositivo. */
export const todayInColombia = (now = new Date()) =>
  new Intl.DateTimeFormat('en-CA', {
    timeZone: 'America/Bogota',
    year: 'numeric',
    month: '2-digit',
    day: '2-digit',
  }).format(now)

/** Valor de un campo de fecha y hora (AAAA-MM-DDTHH:mm) en hora de Colombia. */
export function colombiaInput(moment: Date) {
  // Colombia no cambia de horario: siempre cinco horas detrás de UTC
  return new Date(moment.getTime() - 5 * 3_600_000).toISOString().slice(0, 16)
}

/** Lo contrario; null si el campo está vacío o incompleto. */
export function fromColombiaInput(value: string) {
  const moment = new Date(`${value}:00-05:00`)
  return value && !Number.isNaN(moment.getTime()) ? moment.toISOString() : null
}

export function formatMinutes(minutes: number) {
  if (minutes < 120) return `${minutes} minutos`
  if (minutes % 1440 === 0) return `${minutes / 1440} ${minutes === 1440 ? 'día' : 'días'}`
  const hours = Math.floor(minutes / 60)
  return minutes % 60 ? `${hours} horas y ${minutes % 60} minutos` : `${hours} horas`
}

const dayFormat = new Intl.DateTimeFormat('es-CO', { day: 'numeric', month: 'long', timeZone: 'UTC' })

/** Muestra una fecha sin hora. Convertirla a la zona local la correría un día. */
export const formatDay = (isoDate: string) => dayFormat.format(new Date(`${isoDate}T00:00:00Z`))
