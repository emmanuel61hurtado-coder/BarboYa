/** El enlace va después de #: el navegador no lo envía al servidor al abrir la página. */
export const sosUrl = (origin: string, token: string) => `${origin}/sos#${token}`

export const sosMessage = (name: string, url: string) =>
  `${name} activó una alerta SOS en BarboYa. Mira su ubicación en vivo: ${url} Si es una emergencia llama al 123.`

export const whatsappLink = (phone: string, text: string) =>
  `https://wa.me/${phone.replace(/\D/g, '')}?text=${encodeURIComponent(text)}`

/** `?&body=` lo entienden tanto Android como iPhone. */
export const smsLink = (phone: string, text: string) => `sms:${phone}?&body=${encodeURIComponent(text)}`

export const mapsLink = (latitude: number, longitude: number) =>
  `https://www.google.com/maps/search/?api=1&query=${latitude},${longitude}`

/** «hace 20 segundos», para que se note si la posición dejó de actualizarse. */
export function timeAgo(iso: string, now = new Date()) {
  const seconds = Math.max(0, Math.round((now.getTime() - new Date(iso).getTime()) / 1000))
  if (seconds < 60) return `hace ${seconds} segundos`
  const minutes = Math.floor(seconds / 60)
  if (minutes < 60) return `hace ${minutes} ${minutes === 1 ? 'minuto' : 'minutos'}`
  const hours = Math.floor(minutes / 60)
  return `hace ${hours} ${hours === 1 ? 'hora' : 'horas'}`
}
