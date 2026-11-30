import { useState } from 'react'
import { keepPreviousData, useQuery } from '@tanstack/react-query'
import { Link } from 'react-router-dom'
import { deliveryApi } from '../../services/api/delivery'
import { TextField } from '../../components/ui/field'
import { Button } from '../../components/ui/button'
import { Card, ErrorAlert } from '../../components/ui/surface'
import { formatCop } from '../../utils/commerce'
import { formatDay, todayInColombia } from '../../utils/dates'
import { formatWorked } from './worked'

export function ActivityPage() {
  return (
    <>
      <h1 className="text-2xl font-display font-black">Mi actividad</h1>
      <MonthReport />
      <Rules />
    </>
  )
}

function MonthReport() {
  const current = todayInColombia().slice(0, 7)
  const [month, setMonth] = useState(current)
  const report = useQuery({
    queryKey: ['work', 'report', month],
    queryFn: () => deliveryApi.serviceReport(month),
    placeholderData: keepPreviousData,
  })
  const data = report.data

  return (
    <Card
      title="Reporte de servicio"
      description="Cuenta el tiempo desde que tomas un pedido hasta que lo entregas, falla, se cancela o lo sueltas."
    >
      <div className="max-w-xs">
        <TextField
          label="Mes"
          type="month"
          max={current}
          value={month}
          onChange={(e) => e.target.value && setMonth(e.target.value)}
        />
      </div>
      <ErrorAlert error={report.error} />
      {data && (
        <>
          <dl className="grid grid-cols-2 gap-2 sm:grid-cols-4">
            {[
              ['Tiempo de servicio', formatWorked(data.minutes)],
              ['Pedidos tomados', String(data.services)],
              ['Entregados', String(data.delivered)],
              ['Ganancia neta', formatCop(data.netEarningsCop)],
            ].map(([term, value]) => (
              <div key={term} aria-label={term} className="rounded-xl border border-slate-700 p-3">
                <dt className="text-xs text-slate-500">{term}</dt>
                <dd className="font-bold">{value}</dd>
              </div>
            ))}
          </dl>
          {data.days.length === 0 ? (
            <p className="text-sm text-slate-400">No tienes servicios terminados en este mes.</p>
          ) : (
            <ul aria-label="Por día" className="divide-y divide-slate-800">
              {data.days.map((day) => (
                <li key={day.date} className="flex justify-between gap-3 py-2 text-sm">
                  <span>{formatDay(day.date)}</span>
                  <span className="text-slate-400">
                    {formatWorked(day.minutes)} · {day.services} {day.services === 1 ? 'pedido' : 'pedidos'}
                  </span>
                </li>
              ))}
            </ul>
          )}
        </>
      )}
    </Card>
  )
}

function Rules() {
  const rules = useQuery({ queryKey: ['work', 'rules'], queryFn: deliveryApi.rules })
  const data = rules.data

  return (
    <Card title="Cómo decide el sistema" description="Estas reglas son automáticas. Puedes pedir que una persona las revise en tu caso.">
      <ErrorAlert error={rules.error} />
      {data && (
        <ul className="list-disc space-y-1 pl-5 text-sm text-slate-300">
          <li>
            Ves pedidos si tu cuenta está aprobada, tus documentos vigentes, estás conectado con una ubicación de menos
            de {Math.round(data.locationMaxAgeSeconds / 60)} minutos y no tienes otra entrega.
          </li>
          <li>
            Solo comercios a {data.pickupRadiusKm} km o menos. En bicicleta, el recorrido total no pasa de{' '}
            {data.bicycleMaxKm} km. Se ordenan del más cercano al más lejano; las calificaciones no influyen.
          </li>
          <li>
            La tarifa es {formatCop(data.baseFeeCop)} más {formatCop(data.perKmCop)} por kilómetro en línea recta,
            redondeada a $ 100. La comisión es el {data.commissionBps / 100} % de la tarifa.
          </li>
          <li>
            Si debes más de {formatCop(data.debtLimitCop)} en comisiones no puedes tomar pedidos nuevos.
          </li>
          <li>
            El código de recogida y el PIN de entrega se bloquean tras {data.maxCodeAttempts} intentos errados.
          </li>
          <li>Una persona del equipo aprueba y suspende cuentas; la suspensión llega por correo con su motivo.</li>
        </ul>
      )}
      <Button asChild variant="secondary" size="sm">
        <Link to="/soporte?tema=DECISION_REVIEW">Pedir que una persona revise una decisión</Link>
      </Button>
    </Card>
  )
}
