import { useState } from 'react'
import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query'
import { Link } from 'react-router-dom'
import { OrderReturns, ReturnReason, ReturnRequest, returnApi } from '../../services/api/returns'
import { SelectField, TextAreaField, TextField } from '../../components/ui/field'
import { Button } from '../../components/ui/button'
import { Card, ErrorAlert } from '../../components/ui/surface'
import { formatCop } from '../../utils/commerce'
import { formatDate } from '../../utils/labels'
import { REASON_LABELS, ReturnSummary } from './ReturnSummary'

/** Devoluciones de un pedido entregado, para quien compró. */
export function OrderReturnsCard({ orderId }: { orderId: string }) {
  const data = useQuery({ queryKey: ['returns', 'order', orderId], queryFn: () => returnApi.forOrder(orderId) })
  const [open, setOpen] = useState(false)

  if (!data.data) return <ErrorAlert error={data.error} />
  const { requests, reasons, openUntil } = data.data
  if (!requests.length && !reasons.length) return null

  return (
    <Card title="Devoluciones">
      {requests.map((request) => (
        <ReturnSummary key={request.id} request={request}>
          <CustomerActions request={request} />
        </ReturnSummary>
      ))}
      {reasons.length > 0 &&
        (open ? (
          <NewReturnForm orderId={orderId} data={data.data} onClose={() => setOpen(false)} />
        ) : (
          <>
            <p className="text-xs text-slate-400">
              Puedes pedirla hasta el {formatDate(openUntil!)}. El comercio te devuelve el dinero directamente.
            </p>
            <Button variant="secondary" size="sm" onClick={() => setOpen(true)}>
              Pedir una devolución
            </Button>
          </>
        ))}
    </Card>
  )
}

function useRefresh() {
  const queryClient = useQueryClient()
  return () => queryClient.invalidateQueries({ queryKey: ['returns'] })
}

function CustomerActions({ request }: { request: ReturnRequest }) {
  const refresh = useRefresh()
  const [disputing, setDisputing] = useState(false)
  const act = useMutation({
    mutationFn: (action: () => Promise<ReturnRequest>) => action(),
    onSettled: refresh,
  })

  return (
    <div className="space-y-2">
      <ErrorAlert error={act.error} />
      {request.status === 'REQUESTED' && (
        <Button variant="secondary" size="sm" loading={act.isPending} onClick={() => act.mutate(() => returnApi.cancel(request.id))}>
          Retirar la solicitud
        </Button>
      )}
      {request.status === 'REFUNDED' &&
        (disputing ? (
          <DisputeForm pending={act.isPending} onSend={(note) => act.mutate(() => returnApi.dispute(request.id, note))} />
        ) : (
          <div className="flex flex-wrap gap-2">
            <Button size="sm" loading={act.isPending} onClick={() => act.mutate(() => returnApi.confirm(request.id))}>
              Sí, recibí el dinero
            </Button>
            <Button variant="secondary" size="sm" onClick={() => setDisputing(true)}>
              No lo he recibido
            </Button>
          </div>
        ))}
      {request.status === 'ACCEPTED' &&
        new Date(request.refundDueAt) < new Date() &&
        (disputing ? (
          <DisputeForm pending={act.isPending} onSend={(note) => act.mutate(() => returnApi.dispute(request.id, note))} />
        ) : (
          <Button variant="secondary" size="sm" onClick={() => setDisputing(true)}>
            Venció el plazo y no he recibido el dinero
          </Button>
        ))}
      {request.status === 'DISPUTED' && (
        <Button variant="secondary" size="sm" loading={act.isPending} onClick={() => act.mutate(() => returnApi.confirm(request.id))}>
          Ya recibí el dinero
        </Button>
      )}
      {(request.status === 'REJECTED' || request.status === 'DISPUTED') && (
        <Link to="/soporte" className="text-sm text-sky-400 hover:underline">
          Ir a Soporte
        </Link>
      )}
    </div>
  )
}

function DisputeForm({ pending, onSend }: { pending: boolean; onSend: (note: string) => void }) {
  const [note, setNote] = useState('')
  return (
    <form
      noValidate
      className="space-y-2"
      onSubmit={(event) => {
        event.preventDefault()
        onSend(note.trim())
      }}
    >
      <TextField label="Qué pasó" hint="Mínimo 10 letras" maxLength={300} value={note} onChange={(e) => setNote(e.target.value)} />
      <Button type="submit" size="sm" disabled={note.trim().length < 10} loading={pending}>
        Enviar a Soporte
      </Button>
    </form>
  )
}

function NewReturnForm({ orderId, data, onClose }: { orderId: string; data: OrderReturns; onClose: () => void }) {
  const refresh = useRefresh()
  const [reason, setReason] = useState<ReturnReason>(data.reasons[0])
  const [detail, setDetail] = useState('')
  const [quantities, setQuantities] = useState<Record<string, number>>({})
  const items = data.items
    .map((item) => ({ ...item, chosen: quantities[item.itemId] ?? 0 }))
    .filter((item) => item.chosen > 0)
  const total = items.reduce((sum, item) => sum + item.chosen * item.unitPriceCop, 0)
  const send = useMutation({
    mutationFn: () =>
      returnApi.request(orderId, {
        reason,
        detail: detail.trim(),
        items: items.map((item) => ({ itemId: item.itemId, quantity: item.chosen })),
      }),
    onSuccess: onClose,
    onSettled: refresh,
  })

  return (
    <form
      noValidate
      className="space-y-3 rounded-2xl border border-slate-700 p-3"
      onSubmit={(event) => {
        event.preventDefault()
        send.mutate()
      }}
    >
      <ErrorAlert error={send.error} />
      <SelectField label="Motivo" value={reason} onChange={(e) => setReason(e.target.value as ReturnReason)}>
        {data.reasons.map((value) => (
          <option key={value} value={value}>
            {REASON_LABELS[value]}
          </option>
        ))}
      </SelectField>
      {data.items.map((item) => (
        <SelectField
          key={item.itemId}
          label={`${item.name} (${formatCop(item.unitPriceCop)})`}
          value={quantities[item.itemId] ?? 0}
          onChange={(e) => setQuantities({ ...quantities, [item.itemId]: Number(e.target.value) })}
        >
          {Array.from({ length: item.quantity + 1 }, (_, n) => (
            <option key={n} value={n}>
              {n === 0 ? 'No devolver' : `Devolver ${n}`}
            </option>
          ))}
        </SelectField>
      ))}
      <TextAreaField
        label="Cuéntale al comercio qué pasó"
        hint="Mínimo 10 letras"
        maxLength={500}
        value={detail}
        onChange={(e) => setDetail(e.target.value)}
      />
      {total > 0 && (
        <p className="text-sm">
          Productos: <strong>{formatCop(total)}</strong>
          {data.deliveryFeeCop > 0 && ' · Si devuelves todo el pedido se suma el domicilio.'}
        </p>
      )}
      {reason === 'RETRACT' && (
        <p className="text-xs text-slate-400">
          En el retracto debes devolver el producto en las mismas condiciones y asumir el costo de devolverlo.
        </p>
      )}
      <div className="flex gap-2">
        <Button type="submit" size="sm" disabled={!total || detail.trim().length < 10} loading={send.isPending}>
          Enviar solicitud
        </Button>
        <Button variant="secondary" size="sm" onClick={onClose}>
          Volver
        </Button>
      </div>
    </form>
  )
}
