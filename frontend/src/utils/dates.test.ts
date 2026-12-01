import { describe, expect, it } from 'vitest'
import { formatDay, formatMinutes, todayInColombia } from './dates'
import { formatDate, formatTime } from './labels'

describe('fechas', () => {
  it('el día cambia a la medianoche de Colombia, no a la de Greenwich', () => {
    expect(todayInColombia(new Date('2026-12-01T04:59:00Z'))).toBe('2026-11-30')
    expect(todayInColombia(new Date('2026-12-01T05:00:00Z'))).toBe('2026-12-01')
  })

  it('las horas se muestran en hora de Colombia', () => {
    expect(formatTime('2026-12-01T15:00:00Z')).toContain('10:00')
    expect(formatDate('2026-12-01T03:00:00Z')).toMatch(/30.*10:00/)
  })

  it('expresa los plazos de entrega en palabras', () => {
    expect(formatMinutes(45)).toBe('45 minutos')
    expect(formatMinutes(150)).toBe('2 horas y 30 minutos')
    expect(formatMinutes(2880)).toBe('2 días')
  })

  it('una fecha sin hora no se corre de día', () => {
    expect(formatDay('2026-11-30')).toBe('30 de noviembre')
  })
})
