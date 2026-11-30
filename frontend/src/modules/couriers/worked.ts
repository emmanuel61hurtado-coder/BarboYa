/** Tiempo trabajado en horas y minutos; nunca en días, que confundiría. */
export function formatWorked(minutes: number) {
  const hours = Math.floor(minutes / 60)
  return hours ? `${hours} h ${minutes % 60} min` : `${minutes} min`
}

/** Año y trimestre (1 a 4) a partir de una fecha AAAA-MM-DD. */
export const quarterOf = (isoDate: string) => ({
  year: Number(isoDate.slice(0, 4)),
  quarter: Math.ceil(Number(isoDate.slice(5, 7)) / 3),
})
