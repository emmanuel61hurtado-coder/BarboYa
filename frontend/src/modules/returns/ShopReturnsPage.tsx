import { useState } from 'react'
import { keepPreviousData, useMutation, useQuery, useQueryClient } from '@tanstack/react-query'
import { RefundMethod, ReturnRequest, returnApi } from '../../services/api/returns'
import { SelectField, TextField } from '../../components/ui/field'
import { Button } from '../../components/ui/button'
import { Card, ErrorAlert, Pager } from '../../components/ui/surface'
import { METHOD_LABELS, ReturnSummary } from './ReturnSummary'

export function ShopReturnsPage() {
  const [open, setOpen] = useState(true)
  const [page, setPage] = useState(0)
  const returns = useQuery({
    queryKey: ['returns', 'shop', open, page],
    queryFn: () => returnApi.received(open, page),
    placeholderData: keepPreviousData,
    refetchInterval: 30_000,
  })

  return (
    <>
      <h1 className="text-2xl font-display font-black">Devoluciones</h1>
      <p className="text-sm text-slate-400">
        Tú devuelves el dinero directamente al cliente. Cuando lo confirme, se abona la comisión de lo devuelto. La ley
        solo permite negar un retracto en sus excepciones, como productos perecederos o de uso personal.
      </p>
      <div className="flex gap-2" role="group" aria-label="Filtro de devoluciones">
        {[true, false].map((value) => (
          <Button
            key={String(value)}
            size="sm"
            variant={open === value ? 'primary' : 'secondary'}
            aria-pressed={open === value}
            onClick={() => {
              setOpen(value)
              setPage(0)
            }}
          >
            {value ? 'En trámite' : 'Terminadas'}
          </Button>
        ))}
      </div>
      <ErrorAlert error={returns.error} />
      {returns.data?.total === 0 && <p className="text-sm text-slate-400">No hay devoluciones en esta lista.</p>}
      <ul className="space-y-4">
        {returns.data?.items.map((request) => (
          <li key={request.id} aria-label={`Devolución ${request.number}`}>
            <Card>
              <ReturnSummary request={request}>
                <ShopActions request={request} />
              </ReturnSummary>
            </Card>
          </li>
        ))}
      </ul>
      {returns.data && returns.data.total > returns.data.size && <Pager {...returns.data} onChange={setPage} />}
    </>
  )
}

function ShopActions({ request }: { request: ReturnRequest }) {
  const queryClient = useQueryClient()
  const [rejecting, setRejecting] = useState(false)
  const [note, setNote] = useState('')
  const [method, setMethod] = useState<RefundMethod>('CASH')
  const [reference, setReference] = useState('')
  const act = useMutation({
    mutationFn: (action: () => Promise<ReturnRequest>) => action(),
    onSettled: () => queryClient.invalidateQueries({ queryKey: ['returns'] }),
  })

  return (
    <div className="space-y-3">
      <ErrorAlert error={act.error} />
      {request.status === 'REQUESTED' &&
        (rejecting ? (
          <form
            noValidate
            className="space-y-2"
            onSubmit={(event) => {
              event.preventDefault()
              act.mutate(() => returnApi.reject(request.id, note.trim()))
            }}
          >
            <TextField
              label="Por qué no la aceptas"
              hint="El cliente lo verá. Mínimo 10 letras"
              maxLength={300}
              value={note}
              onChange={(e) => setNote(e.target.value)}
            />
            <div className="flex gap-2">
              <Button type="submit" variant="destructive" size="sm" disabled={note.trim().length < 10} loading={act.isPending}>
                Confirmar rechazo
              </Button>
              <Button variant="secondary" size="sm" onClick={() => setRejecting(false)}>
                Volver
              </Button>
            </div>
          </form>
        ) : (
          <div className="flex gap-2">
            <Button size="sm" loading={act.isPending} onClick={() => act.mutate(() => returnApi.accept(request.id))}>
              Aceptar devolución
            </Button>
            <Button variant="secondary" size="sm" onClick={() => setRejecting(true)}>
              No aceptar
            </Button>
          </div>
        ))}
      {request.status === 'ACCEPTED' && (
        <form
          noValidate
          className="flex flex-wrap items-end gap-3"
          onSubmit={(event) => {
            event.preventDefault()
            act.mutate(() => returnApi.refund(request.id, method, reference.trim()))
          }}
        >
          <div className="w-44">
            <SelectField label="Cómo devolviste el dinero" value={method} onChange={(e) => setMethod(e.target.value as RefundMethod)}>
              {(Object.keys(METHOD_LABELS) as RefundMethod[]).map((value) => (
                <option key={value} value={value}>
                  {METHOD_LABELS[value]}
                </option>
              ))}
            </SelectField>
          </div>
          {method !== 'CASH' && (
            <div className="w-52">
              <TextField label="Número de comprobante" maxLength={80} value={reference} onChange={(e) => setReference(e.target.value)} />
            </div>
          )}
          <Button type="submit" size="sm" disabled={method !== 'CASH' && !reference.trim()} loading={act.isPending}>
            Registrar reintegro
          </Button>
        </form>
      )}
    </div>
  )
}
