import { useState } from 'react'
import { keepPreviousData, useQuery } from '@tanstack/react-query'
import { adminApi } from '../../services/api/admin'
import { SelectField, TextField } from '../../components/ui/field'
import { Card, ErrorAlert } from '../../components/ui/surface'
import { todayInColombia } from '../../utils/dates'
import { formatWorked, quarterOf } from '../couriers/worked'

export function CouriersReportPage() {
  const [period, setPeriod] = useState(() => quarterOf(todayInColombia()))
  const valid = period.year >= 2020 && period.year <= 2100
  const report = useQuery({
    queryKey: ['admin', 'couriers', period.year, period.quarter],
    queryFn: () => adminApi.courierActivity(period.year, period.quarter),
    placeholderData: keepPreviousData,
    enabled: valid,
  })

  return (
    <>
      <h1 className="text-2xl font-display font-black">Actividad de domiciliarios</h1>
      <Card description="Base para el reporte trimestral de trabajadores activos. Confirma con un abogado cómo y cuándo presentarlo.">
        <div className="flex flex-wrap gap-3">
          <div className="w-32">
            <TextField
              label="Año"
              type="number"
              min={2020}
              max={2100}
              value={period.year}
              onChange={(e) => setPeriod({ ...period, year: Number(e.target.value) })}
            />
          </div>
          <div className="w-48">
            <SelectField
              label="Trimestre"
              value={period.quarter}
              onChange={(e) => setPeriod({ ...period, quarter: Number(e.target.value) })}
            >
              <option value={1}>Enero a marzo</option>
              <option value={2}>Abril a junio</option>
              <option value={3}>Julio a septiembre</option>
              <option value={4}>Octubre a diciembre</option>
            </SelectField>
          </div>
        </div>
        <ErrorAlert error={report.error} />
        {report.data && (
          <>
            <p aria-label="Domiciliarios activos" className="text-lg font-bold">
              Domiciliarios con servicio: {report.data.activeCouriers}
            </p>
            <ul className="divide-y divide-slate-800">
              {report.data.couriers.map((courier) => (
                <li key={courier.courierId} className="flex flex-wrap justify-between gap-2 py-2 text-sm">
                  <span>{courier.name}</span>
                  <span className="text-slate-400">
                    {formatWorked(courier.minutes)} · {courier.services}{' '}
                    {courier.services === 1 ? 'pedido' : 'pedidos'}
                  </span>
                </li>
              ))}
            </ul>
          </>
        )}
      </Card>
    </>
  )
}
