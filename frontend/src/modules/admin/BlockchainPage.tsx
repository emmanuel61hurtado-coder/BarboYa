import { useState } from 'react'
import { useQuery, useQueryClient } from '@tanstack/react-query'
import { adminApi, ChainAnchor } from '../../services/api/admin'
import { Button } from '../../components/ui/button'
import { Alert, Card, ErrorAlert } from '../../components/ui/surface'
import { formatDate } from '../../utils/labels'

const KINDS: Record<ChainAnchor['kind'], string> = {
  ORDER_DELIVERED: 'Entrega de pedido',
  RATING: 'Calificación',
  RATING_VISIBILITY: 'Cambio de visibilidad de calificación',
}

const STATES: Record<ChainAnchor['status'], string> = {
  PENDING: 'En cola',
  SENT: 'Enviada',
  CONFIRMED: 'Confirmada',
  FAILED: 'Falló',
}

export function BlockchainPage() {
  const chain = useQuery({ queryKey: ['admin', 'blockchain'], queryFn: adminApi.chain, refetchInterval: 10_000 })
  const data = chain.data

  return (
    <>
      <h1 className="text-2xl font-display font-black">Blockchain</h1>
      <ErrorAlert error={chain.error} />
      {data && !data.enabled && (
        <Alert variant="warning">
          Las constancias en cadena de bloques están apagadas. Los pedidos y las calificaciones funcionan igual.
        </Alert>
      )}
      {data && (
        <Card description="Se guardan solo huellas de entregas y calificaciones, nunca datos personales. Por ahora únicamente en una red local de pruebas.">
          <dl className="grid grid-cols-2 sm:grid-cols-4 gap-3">
            {(
              [
                ['En cola', data.pending],
                ['Enviadas', data.sent],
                ['Confirmadas', data.confirmed],
                ['Fallidas', data.failed],
              ] as const
            ).map(([label, value]) => (
              <div key={label} aria-label={label}>
                <dt className="text-xs text-slate-400">{label}</dt>
                <dd className="text-2xl font-bold">{value}</dd>
              </div>
            ))}
          </dl>
          {data.recent.length === 0 && <p className="text-sm text-slate-400">Todavía no hay constancias.</p>}
          <ul className="divide-y divide-slate-800">
            {data.recent.map((anchor) => (
              <Row key={anchor.id} anchor={anchor} />
            ))}
          </ul>
        </Card>
      )}
    </>
  )
}

function Row({ anchor }: { anchor: ChainAnchor }) {
  const queryClient = useQueryClient()
  const [error, setError] = useState<unknown>(null)
  const [sending, setSending] = useState(false)

  const retry = async () => {
    setSending(true)
    setError(null)
    try {
      await adminApi.retryAnchor(anchor.id)
    } catch (failure) {
      setError(failure)
    } finally {
      setSending(false)
      await queryClient.invalidateQueries({ queryKey: ['admin', 'blockchain'] })
    }
  }

  return (
    <li className="py-3 space-y-1 text-sm">
      <div className="flex flex-wrap justify-between gap-2">
        <span className="font-semibold">{KINDS[anchor.kind]}</span>
        <span className={anchor.status === 'FAILED' ? 'text-rose-300' : 'text-slate-300'}>
          {STATES[anchor.status]}
        </span>
      </div>
      <p className="text-xs text-slate-400">{formatDate(anchor.createdAt)}</p>
      {anchor.txHash && <p className="text-xs text-slate-500 break-all">Transacción: {anchor.txHash}</p>}
      {anchor.lastError && <p className="text-xs text-amber-300 break-words">{anchor.lastError}</p>}
      <ErrorAlert error={error} />
      {anchor.status === 'FAILED' && (
        <Button size="sm" variant="secondary" loading={sending} onClick={retry}>
          Reintentar
        </Button>
      )}
    </li>
  )
}
