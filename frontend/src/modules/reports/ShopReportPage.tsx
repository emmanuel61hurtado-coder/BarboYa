import { useState } from 'react'
import { keepPreviousData, useQuery } from '@tanstack/react-query'
import { reportApi } from '../../services/api/reports'
import { Card, ErrorAlert } from '../../components/ui/surface'
import { formatCop } from '../../utils/commerce'
import { todayInColombia } from '../../utils/dates'
import { cn } from '../../utils/cn'
import { DailyChart } from './DailyChart'
import { PeriodFilter, StatTiles } from './ReportParts'
import { lastDays } from './scale'

export function ShopReportPage() {
  const [days, setDays] = useState(30)
  const range = lastDays(todayInColombia(), days)
  const report = useQuery({
    queryKey: ['orders', 'report', range.from, range.to],
    queryFn: () => reportApi.shop(range.from, range.to),
    placeholderData: keepPreviousData,
  })
  const data = report.data

  return (
    <>
      <h1 className="text-2xl font-display font-black">Reportes</h1>
      <PeriodFilter days={days} onChange={setDays} />
      <ErrorAlert error={report.error} />
      {report.isPending && <p className="text-sm text-slate-400">Cargando…</p>}
      {data && (
        <div className={cn('space-y-5', report.isPlaceholderData && 'opacity-60')}>
          <StatTiles
            tiles={[
              { label: 'Ganancia neta', value: formatCop(data.netCop), note: 'Ventas menos comisión' },
              { label: 'Productos vendidos', value: formatCop(data.productsCop) },
              { label: 'Domicilios propios', value: formatCop(data.ownDeliveryCop) },
              { label: 'Comisión BarboYa', value: formatCop(data.commissionCop) },
              { label: 'Pedidos entregados', value: String(data.delivered) },
              {
                label: 'Pedidos no concretados',
                value: String(data.rejected + data.cancelled + data.failed),
                note: `${data.rejected} rechazados · ${data.cancelled} cancelados · ${data.failed} fallidos`,
              },
            ]}
          />
          <Card description="Productos más domicilios propios, el día en que se entregó cada pedido.">
            <DailyChart title="Ventas por día" days={data.days} value={(d) => d.salesCop} format={formatCop} />
          </Card>
          <Card title="Productos que más venden">
            {data.topProducts.length === 0 ? (
              <p className="text-sm text-slate-400">No hubo entregas en este periodo.</p>
            ) : (
              <table className="w-full text-sm">
                <thead className="text-left text-xs text-slate-500">
                  <tr>
                    <th className="py-1 font-medium">Producto</th>
                    <th className="text-right font-medium">Unidades</th>
                    <th className="text-right font-medium">Ventas</th>
                  </tr>
                </thead>
                <tbody className="tabular-nums">
                  {data.topProducts.map((product) => (
                    <tr key={product.name} className="border-t border-slate-800">
                      <td className="break-words py-1.5">{product.name}</td>
                      <td className="text-right">{product.quantity}</td>
                      <td className="text-right">{formatCop(product.salesCop)}</td>
                    </tr>
                  ))}
                </tbody>
              </table>
            )}
          </Card>
          <p className="text-xs text-slate-500">
            Estas cifras salen de los pedidos registrados en BarboYa. No descuentan devoluciones y no son un informe contable ni de impuestos.
          </p>
        </div>
      )}
    </>
  )
}
