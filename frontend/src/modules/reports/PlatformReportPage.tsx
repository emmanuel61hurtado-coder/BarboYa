import { useState } from 'react'
import { keepPreviousData, useQuery } from '@tanstack/react-query'
import { Link } from 'react-router-dom'
import { AlertTriangle } from 'lucide-react'
import { reportApi } from '../../services/api/reports'
import type { OrderStatus } from '../../services/api/commerce'
import { Alert, Card, ErrorAlert } from '../../components/ui/surface'
import { ORDER_STATUS_LABELS, formatCop } from '../../utils/commerce'
import { todayInColombia } from '../../utils/dates'
import { cn } from '../../utils/cn'
import { DailyChart } from './DailyChart'
import { PeriodFilter, StatTiles } from './ReportParts'
import { lastDays } from './scale'

export function PlatformReportPage() {
  const [days, setDays] = useState(30)
  const range = lastDays(todayInColombia(), days)
  const report = useQuery({
    queryKey: ['admin', 'report', range.from, range.to],
    queryFn: () => reportApi.platform(range.from, range.to),
    placeholderData: keepPreviousData,
    refetchInterval: 60_000,
  })
  const data = report.data

  return (
    <>
      <h1 className="text-2xl font-display font-black">Panel</h1>
      <PeriodFilter days={days} onChange={setDays} />
      <ErrorAlert error={report.error} />
      {report.isPending && <p className="text-sm text-slate-400">Cargando…</p>}
      {data && (
        <div className={cn('space-y-5', report.isPlaceholderData && 'opacity-60')}>
          {data.overdueTickets > 0 && (
            <Alert variant="error" className="flex flex-wrap items-center gap-2">
              <AlertTriangle aria-hidden className="h-4 w-4" />
              <span>
                Casos con el plazo legal vencido: <strong>{data.overdueTickets}</strong>
              </span>
              <Link to="/admin/soporte" className="underline">
                Ver casos
              </Link>
            </Alert>
          )}
          <StatTiles
            tiles={[
              { label: 'Valor entregado', value: formatCop(data.salesCop), note: 'Incluye domicilios' },
              { label: 'Comisiones causadas', value: formatCop(data.commissionCop) },
              { label: 'Pedidos entregados', value: String(data.delivered) },
              { label: 'Comercios con ventas', value: String(data.shopsWithSales) },
              { label: 'Domiciliarios con servicio', value: String(data.couriersWithService) },
              { label: 'Cuentas nuevas', value: String(data.newAccounts) },
              { label: 'Casos abiertos ahora', value: String(data.openTickets) },
            ]}
          />
          <Card description="Total cobrado en los pedidos entregados cada día.">
            <DailyChart title="Valor entregado por día" days={data.days} value={(d) => d.salesCop} format={formatCop} />
          </Card>
          <Card title="Pedidos creados en el periodo" description="Según su estado actual.">
            <dl className="grid grid-cols-2 gap-x-6 gap-y-1 text-sm sm:grid-cols-4">
              {Object.entries(data.ordersByStatus).map(([status, count]) => (
                <div key={status} className="flex justify-between gap-2 border-b border-slate-800 py-1">
                  <dt className="text-slate-400">{ORDER_STATUS_LABELS[status as OrderStatus]}</dt>
                  <dd className="tabular-nums">{count}</dd>
                </div>
              ))}
            </dl>
          </Card>
        </div>
      )}
    </>
  )
}
