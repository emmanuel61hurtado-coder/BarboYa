import { describe, expect, it } from 'vitest'
import { colombiaInput, fromColombiaInput } from '../../utils/dates'
import { lastDays, niceMax } from './scale'

describe('reportes', () => {
  it('redondea el eje sin cortar el valor mayor', () => {
    expect(niceMax(0)).toBe(1)
    expect(niceMax(7)).toBe(10)
    expect(niceMax(23_000)).toBe(25_000)
    expect(niceMax(100)).toBe(100)
    expect(niceMax(101)).toBe(200)
  })

  it('el periodo incluye hoy y cruza meses', () => {
    expect(lastDays('2026-03-02', 7)).toEqual({ from: '2026-02-24', to: '2026-03-02' })
    expect(lastDays('2026-03-02', 1)).toEqual({ from: '2026-03-02', to: '2026-03-02' })
  })
})

describe('hora elegida para un pedido', () => {
  it('se interpreta como hora de Colombia sin importar el dispositivo', () => {
    expect(fromColombiaInput('2026-12-01T19:30')).toBe('2026-12-02T00:30:00.000Z')
    expect(colombiaInput(new Date('2026-12-02T00:30:00Z'))).toBe('2026-12-01T19:30')
    expect(fromColombiaInput('')).toBeNull()
  })
})
