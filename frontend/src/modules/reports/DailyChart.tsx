import { useState } from 'react'
import { cn } from '../../utils/cn'
import { formatDay } from '../../utils/dates'
import { niceMax } from './scale'

export interface ChartDay {
  date: string
  orders: number
  salesCop: number
}

const orderCount = (n: number) => `${n} ${n === 1 ? 'pedido' : 'pedidos'}`
const compact = new Intl.NumberFormat('es-CO', { notation: 'compact', maximumFractionDigits: 1 })

/** Columnas de una sola serie por día, con detalle al señalar y la misma información en tabla. */
export function DailyChart({ title, days, value, format }: {
  title: string
  days: ChartDay[]
  value: (day: ChartDay) => number
  format: (amount: number) => string
}) {
  const [active, setActive] = useState<number | null>(null)
  const max = niceMax(Math.max(...days.map(value), 0))
  const shown = active === null ? null : days[active]

  return (
    <figure className="space-y-2">
      <figcaption className="text-sm font-semibold">{title}</figcaption>
      {/* Lectura del día señalado; ocupa su lugar siempre para que nada salte */}
      <p aria-live="polite" className="min-h-5 text-sm text-slate-400">
        {shown ? (
          <>
            <strong className="text-slate-100">{format(value(shown))}</strong> · {formatDay(shown.date)} ·{' '}
            {orderCount(shown.orders)}
          </>
        ) : (
          'Señala un día para ver su detalle.'
        )}
      </p>
      <div className="flex gap-2">
        <div aria-hidden className="flex h-40 flex-col justify-between text-right text-[11px] tabular-nums text-slate-500">
          <span>{compact.format(max)}</span>
          <span>{compact.format(max / 2)}</span>
          <span>0</span>
        </div>
        {/* Sin desplazamiento: lo más reciente, a la derecha, nunca queda fuera de la vista */}
        <div className="min-w-0 flex-1">
          <div className="relative h-40">
            {[0, 50, 100].map((top) => (
              <div key={top} aria-hidden className="absolute inset-x-0 h-px bg-slate-700/60" style={{ top: `${top}%` }} />
            ))}
            <div
              className={cn('absolute inset-0 flex items-stretch', days.length > 31 ? 'gap-px' : 'gap-0.5')}
              onPointerLeave={() => setActive(null)}
            >
              {days.map((day, index) => (
                // Toda la franja del día responde, no solo la parte pintada
                <button
                  key={day.date}
                  type="button"
                  aria-label={`${formatDay(day.date)}: ${format(value(day))}, ${orderCount(day.orders)}`}
                  className="group flex min-w-0 flex-1 items-end justify-center focus-visible:outline focus-visible:outline-1 focus-visible:outline-slate-300"
                  onPointerEnter={() => setActive(index)}
                  onFocus={() => setActive(index)}
                  onClick={() => setActive(index)}
                >
                  <span
                    data-bar
                    className="w-full max-w-6 rounded-t bg-[#338ced] group-hover:brightness-125"
                    style={{ height: `${(value(day) / max) * 100}%`, minHeight: value(day) > 0 ? 2 : 0 }}
                  />
                </button>
              ))}
            </div>
          </div>
        </div>
      </div>
      <div className="flex justify-between pl-10 text-[11px] text-slate-500">
        <span>{formatDay(days[0].date)}</span>
        <span>{formatDay(days[days.length - 1].date)}</span>
      </div>
      <details className="text-sm">
        <summary className="cursor-pointer text-sky-400">Ver en tabla</summary>
        <table className="mt-2 w-full max-w-md">
          <thead className="text-left text-xs text-slate-500">
            <tr>
              <th className="py-1 font-medium">Día</th>
              <th className="text-right font-medium">Pedidos</th>
              <th className="text-right font-medium">Valor</th>
            </tr>
          </thead>
          <tbody className="tabular-nums">
            {days
              .filter((day) => day.orders > 0)
              .map((day) => (
                <tr key={day.date} className="border-t border-slate-800">
                  <td className="py-1">{formatDay(day.date)}</td>
                  <td className="text-right">{day.orders}</td>
                  <td className="text-right">{format(day.salesCop)}</td>
                </tr>
              ))}
          </tbody>
        </table>
        <p className="mt-1 text-xs text-slate-500">Los días sin pedidos no aparecen en la tabla.</p>
      </details>
    </figure>
  )
}
