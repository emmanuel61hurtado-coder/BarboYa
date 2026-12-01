import { describe, expect, it } from 'vitest'
import { smsLink, sosMessage, sosUrl, timeAgo, whatsappLink } from './share'

describe('compartir una alerta SOS', () => {
  const url = sosUrl('https://app.barboya.co', 'abc.def')

  it('deja el enlace secreto después de #', () => {
    expect(url).toBe('https://app.barboya.co/sos#abc.def')
    expect(new URL(url).pathname).toBe('/sos')
  })

  it('arma el mensaje para WhatsApp y para SMS sin romper el enlace', () => {
    const text = sosMessage('Ana & Luis', url)
    expect(text).toContain('123')
    const whatsapp = new URL(whatsappLink('+57 300 111 2233', text))
    expect(whatsapp.pathname).toBe('/573001112233')
    expect(whatsapp.searchParams.get('text')).toBe(text)
    expect(smsLink('+573001112233', text)).toBe(`sms:+573001112233?&body=${encodeURIComponent(text)}`)
  })

  it('dice hace cuánto llegó la última posición', () => {
    const now = new Date('2026-12-01T15:00:00Z')
    expect(timeAgo('2026-12-01T14:59:40Z', now)).toBe('hace 20 segundos')
    expect(timeAgo('2026-12-01T14:58:00Z', now)).toBe('hace 2 minutos')
    expect(timeAgo('2026-12-01T13:00:00Z', now)).toBe('hace 2 horas')
    expect(timeAgo('2026-12-01T15:00:05Z', now)).toBe('hace 0 segundos')
  })
})
