import { useRef, useState } from 'react'
import { useMutation, useQueries, useQueryClient } from '@tanstack/react-query'
import { Link, useNavigate } from 'react-router-dom'
import { Fulfillment, NewOrder, Store, catalogApi, orderApi } from '../../services/api/commerce'
import { useCurrentUser } from '../../contexts/AuthContext'
import { SelectField, TextField } from '../../components/ui/field'
import { Button } from '../../components/ui/button'
import { Alert, Card, ErrorAlert } from '../../components/ui/surface'
import { LocationPicker } from '../../components/map/Map'
import type { Point } from '../../utils/geo'
import { FULFILLMENT_LABELS, formatCop } from '../../utils/commerce'
import { formatMinutes } from '../../utils/dates'
import { loadCarts, saveCart, summarize } from './cart'
import { SavedAddressSelect } from './CheckoutAddresses'

const MAX_STORES = 4

const offered = (store: Store): Fulfillment[] =>
  (
    [
      ['DELIVERY', store.business.deliveryEnabled],
      ['COURIER', store.business.courierDeliveryEnabled],
      ['PICKUP', store.business.pickupEnabled],
    ] as const
  )
    .filter(([, available]) => available)
    .map(([kind]) => kind)

/** Todo lo agregado en varios comercios, para pedirlo de una vez. */
export function CartPage() {
  const userId = useCurrentUser().id
  const navigate = useNavigate()
  const queryClient = useQueryClient()
  const [carts, setCarts] = useState(() => loadCarts(userId))
  const [chosen, setChosen] = useState<Record<string, Fulfillment>>({})
  const [address, setAddress] = useState('')
  const [notes, setNotes] = useState('')
  const [destination, setDestination] = useState<Point | null>(null)
  const attempt = useRef<{ content: string; key: string }>()
  const ids = Object.keys(carts)

  const stores = useQueries({
    queries: ids.map((id) => ({ queryKey: ['catalog', 'store', id], queryFn: () => catalogApi.store(id), staleTime: 0 })),
  })
  const loaded = stores.flatMap((query) => (query.data ? [query.data] : []))
  const modes = loaded.map((store) => chosen[store.business.id] ?? offered(store)[0])
  const quotes = useQueries({
    queries: loaded.map((store, index) => ({
      queryKey: ['catalog', 'quote', store.business.id, destination, undefined],
      queryFn: () => catalogApi.quote(store.business.id, destination!),
      enabled: modes[index] === 'COURIER' && destination !== null,
    })),
  })

  const entries = loaded.map((store, index) => {
    const fulfillment = modes[index]
    const quote = quotes[index]
    const fee = fulfillment === 'COURIER' ? (quote.data?.feeCop ?? 0) : store.business.deliveryFeeCop
    return {
      store,
      fulfillment,
      summary: summarize(store.products, carts[store.business.id], fulfillment, fee),
      pendingQuote: fulfillment === 'COURIER' && !quote.data,
      quoteError: fulfillment === 'COURIER' ? quote.error : null,
    }
  })
  const total = entries.reduce((sum, entry) => sum + entry.summary.totalCop, 0)
  const needsAddress = entries.some((entry) => entry.fulfillment !== 'PICKUP')
  const needsPoint = entries.some((entry) => entry.fulfillment === 'COURIER')

  const blocked =
    ids.length < 2
      ? 'Agrega productos de al menos dos comercios'
      : ids.length > MAX_STORES
        ? `Puedes pedir máximo ${MAX_STORES} comercios a la vez`
        : loaded.length < ids.length
          ? 'Cargando los comercios…'
          : entries.some((e) => !e.store.business.open)
            ? 'Un comercio está cerrado: quítalo o prográmalo desde su página'
            : entries.some((e) => e.summary.lines.length === 0)
              ? 'Un comercio ya no tiene disponibles tus productos: quítalo'
              : needsPoint && !destination
                ? 'Marca el punto de entrega'
                : entries.some((e) => e.pendingQuote)
                  ? 'Falta calcular un domicilio'
                  : needsAddress && address.trim().length < 5
                    ? 'Escribe la dirección de entrega'
                    : null

  const place = useMutation({
    mutationFn: async () => {
      const orders: NewOrder[] = entries.map(({ store, fulfillment, summary }) => ({
        businessId: store.business.id,
        items: summary.lines.map(({ item, quantity }) => ({ productId: item.id, quantity })),
        fulfillment,
        deliveryAddress: fulfillment === 'PICKUP' ? '' : address.trim(),
        notes: notes.trim(),
        paymentMethod: 'CASH',
        expectedTotalCop: summary.totalCop,
        ...(fulfillment === 'COURIER' && destination
          ? { deliveryLatitude: destination.latitude, deliveryLongitude: destination.longitude }
          : {}),
      }))
      // Reintentar la misma compra reutiliza la clave
      const content = JSON.stringify(orders)
      if (attempt.current?.content !== content) attempt.current = { content, key: crypto.randomUUID() }
      return orderApi.placeAll(orders, attempt.current.key)
    },
    onSuccess: async () => {
      ids.forEach((id) => saveCart(userId, id, {}))
      await queryClient.invalidateQueries({ queryKey: ['orders'] })
      navigate('/pedidos')
    },
    // Precios, tarifas y existencias pudieron cambiar
    onSettled: () => queryClient.invalidateQueries({ queryKey: ['catalog'] }),
  })

  const remove = (id: string) => {
    saveCart(userId, id, {})
    setCarts(loadCarts(userId))
    place.reset()
  }

  return (
    <>
      <h1 className="text-2xl font-display font-black">Carrito</h1>
      {ids.length === 0 && (
        <p className="text-sm text-slate-400">
          Tu carrito está vacío.{' '}
          <Link to="/comercios" className="text-sky-400 underline">
            Ver comercios
          </Link>
        </p>
      )}
      {stores.map((query, index) =>
        query.error ? (
          <Card key={ids[index]}>
            <ErrorAlert error={query.error} />
            <Button variant="secondary" size="sm" onClick={() => remove(ids[index])}>
              Quitar del carrito
            </Button>
          </Card>
        ) : null,
      )}
      {entries.map(({ store, fulfillment, summary, quoteError }) => (
        <section key={store.business.id} aria-label={store.business.name}>
          <Card title={store.business.name}>
            {!store.business.open && <Alert variant="warning">Ahora no está atendiendo.</Alert>}
            <ul className="space-y-1 text-sm">
              {summary.lines.map(({ item, quantity, totalCop }) => (
                <li key={item.id} className="flex justify-between gap-3">
                  <span>
                    {quantity} × {item.name}
                  </span>
                  <span>{formatCop(totalCop)}</span>
                </li>
              ))}
            </ul>
            <SelectField
              label="Forma de entrega"
              value={fulfillment}
              onChange={(e) => setChosen({ ...chosen, [store.business.id]: e.target.value as Fulfillment })}
            >
              {offered(store).map((kind) => (
                <option key={kind} value={kind}>
                  {FULFILLMENT_LABELS[kind]}
                </option>
              ))}
            </SelectField>
            <ErrorAlert error={quoteError} />
            <p className="text-sm">
              Domicilio {formatCop(summary.feeCop)} · <strong>Total {formatCop(summary.totalCop)}</strong>
            </p>
            <p className="text-xs text-slate-500">
              Vende: {store.seller?.legalName ?? store.business.name}
              {store.maxDeliveryMinutes !== null &&
                ` · Máximo ${formatMinutes(store.maxDeliveryMinutes)} desde que pides`}
            </p>
            <div className="flex flex-wrap gap-4">
              <Link to={`/comercios/${store.business.id}`} className="text-sm text-sky-400 hover:underline">
                Cambiar productos
              </Link>
              <Button variant="link" size="inline" onClick={() => remove(store.business.id)}>
                Quitar este comercio
              </Button>
            </div>
          </Card>
        </section>
      ))}
      {ids.length > 0 && (
        <Card title="Entrega y pago" description="Cada comercio es un pedido aparte, con su domicilio, su PIN y su pago en efectivo.">
          {needsAddress && (
            <SavedAddressSelect
              onChoose={(saved) => {
                setAddress(saved.address)
                setNotes(saved.notes ?? '')
                setDestination(
                  saved.latitude !== null && saved.longitude !== null
                    ? { latitude: saved.latitude, longitude: saved.longitude }
                    : null,
                )
              }}
            />
          )}
          {needsPoint && <LocationPicker label="Punto de entrega" value={destination} onChange={setDestination} />}
          {needsAddress && (
            <TextField
              label="Dirección de entrega"
              autoComplete="street-address"
              maxLength={200}
              value={address}
              onChange={(e) => setAddress(e.target.value)}
            />
          )}
          <TextField label="Indicaciones (opcional)" maxLength={300} value={notes} onChange={(e) => setNotes(e.target.value)} />
          <p className="text-xs text-slate-500">
            Precios en pesos con impuestos incluidos; las tarifas pueden incluir recargos ya sumados. Tienes 5 días hábiles
            de retracto, salvo excepciones como alimentos preparados y perecederos.{' '}
            <a href="/terminos" target="_blank" rel="noreferrer" className="text-sky-400 underline">
              Ver términos
            </a>
          </p>
          <ErrorAlert error={place.error} />
          {blocked && <Alert>{blocked}.</Alert>}
          <Button className="w-full" disabled={blocked !== null} loading={place.isPending} onClick={() => place.mutate()}>
            Confirmar {ids.length} pedidos por {formatCop(total)}
          </Button>
        </Card>
      )}
    </>
  )
}
