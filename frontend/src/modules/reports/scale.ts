/** Tope redondo para el eje: el primer 1, 2, 2,5 o 5 (por potencias de diez) que cubre el máximo. */
export function niceMax(value: number) {
  if (value <= 0) return 1
  const magnitude = 10 ** Math.floor(Math.log10(value))
  return [1, 2, 2.5, 5, 10].map((step) => step * magnitude).find((step) => step >= value)!
}

/** Primer y último día (AAAA-MM-DD) de los últimos {@code days} días, contando hoy. */
export function lastDays(today: string, days: number) {
  const from = new Date(`${today}T00:00:00Z`)
  from.setUTCDate(from.getUTCDate() - (days - 1))
  return { from: from.toISOString().slice(0, 10), to: today }
}
