import { describe, expect, it } from 'vitest'
import { formatWorked, quarterOf } from './worked'

describe('tiempo de servicio', () => {
  it('se muestra en horas aunque pase de un día', () => {
    expect(formatWorked(0)).toBe('0 min')
    expect(formatWorked(59)).toBe('59 min')
    expect(formatWorked(1500)).toBe('25 h 0 min')
  })

  it('ubica el trimestre de una fecha', () => {
    expect(quarterOf('2026-03-31')).toEqual({ year: 2026, quarter: 1 })
    expect(quarterOf('2026-04-01')).toEqual({ year: 2026, quarter: 2 })
    expect(quarterOf('2026-12-15')).toEqual({ year: 2026, quarter: 4 })
  })
})
