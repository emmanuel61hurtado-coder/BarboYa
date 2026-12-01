import { useRef, useState } from 'react'
import { useQuery, useQueryClient } from '@tanstack/react-query'
import { useForm } from 'react-hook-form'
import { zodResolver } from '@hookform/resolvers/zod'
import { Link, useNavigate, useParams } from 'react-router-dom'
import type { z } from 'zod'
import { NewOrder, Store, catalogApi, orderApi } from '../../services/api/commerce'
import { useSubmit } from '../../hooks/useSubmit'
import { checkoutSchema } from '../../validations/commerce'
import { SelectField, TextField } from '../../components/ui/field'
import { Button } from '../../components/ui/button'
import { Alert, Card, ErrorAlert } from '../../components/ui/surface'
import { CATEGORY_LABELS, FULFILLMENT_LABELS, formatCop } from '../../utils/commerce'
import { Cart, loadCarts, saveCart, setQuantity, summarize } from './cart'
import { useCurrentUser } from '../../contexts/AuthContext'
import { LocationPicker } from '../../components/map/Map'
import type { Point } from '../../utils/geo'
import { ratingApi } from '../../services/api/ratings'
import { formatRating } from '../ratings/format'
import { ReviewList } from '../ratings/ReviewList'
import { DAY_LABELS, describeDay, toWeek } from '../../utils/hours'
import { formatMinutes, fromColombiaInput } from '../../utils/dates'
import { ScheduleChoice } from './ScheduleChoice'
import { SaveAddress, SavedAddressSelect } from './CheckoutAddresses'

export function StorePage() {
  const { id = '' } = useParams()
  // Precios, existencias y horario cambian: al entrar siempre se consultan de nuevo
  const store = useQuery({ queryKey: ['catalog', 'store', id], queryFn: () => catalogApi.store(id), staleTime: 0 })

  if (store.error) return <ErrorAlert error={store.error} />
  if (!store.data) return <p className="text-sm text-slate-400">Cargando…</p>
  return <StoreView key={id} store={store.data} />
}

function StoreReviews({ businessId }: { businessId: string }) {
  const reviews = useQuery({
    queryKey: ['ratings', 'store', businessId],
    queryFn: () => ratingApi.reviews(businessId, 0),
  })
  if (!reviews.data) return <ErrorAlert error={reviews.error} />

  return (
    <Card title="Opiniones" description={formatRating(reviews.data.summary)}>
      {reviews.data.items.length === 0 ? (
        <p className="text-sm text-slate-400">Todavía no hay comentarios.</p>
      ) : (
        <ReviewList items={reviews.data.items.slice(0, 5)} />
      )}
    </Card>
  )
}

function Schedule({ hours }: { hours: Store['hours'] }) {
  if (hours.length === 0) return null
  return (
    <details className="text-sm">
      <summary className="cursor-pointer text-sky-400">Ver horario de atención</summary>
      <dl aria-label="Horario de atención" className="mt-2 max-w-sm space-y-1">
        {toWeek(hours).map((shifts, index) => (
          <div key={DAY_LABELS[index]} className="flex justify-between gap-3">
            <dt className="text-slate-400">{DAY_LABELS[index]}</dt>
            <dd className="text-right">{describeDay(shifts)}</dd>
          </div>
        ))}
      </dl>
    </details>
  )
}

function SellerCard({ seller }: { seller: Store['seller'] }) {
  if (!seller) return null
  const rows = [
    ['Nombre o razón social', seller.legalName],
    ['Cédula o NIT', seller.identification],
    ['Dirección de notificaciones', seller.notificationAddress],
    ['Teléfono', seller.phone],
    ['Correo', seller.email],
  ]
  return (
    <Card title="Quién vende">
      <dl className="grid gap-2 sm:grid-cols-2">
        {rows.map(([term, value]) => (
          <div key={term}>
            <dt className="text-xs text-slate-500">{term}</dt>
            <dd className="break-words text-sm">{value}</dd>
          </div>
        ))}
      </dl>
    </Card>
  )
}

function StoreView({ store }: { store: Store }) {
  const { business, products } = store
  const userId = useCurrentUser().id
  const [cart, setCartState] = useState<Cart>(() => loadCarts(userId)[business.id] ?? {})
  // Se conserva al cambiar de comercio, para pedir en varios a la vez
  const setCart = (next: Cart) => {
    setCartState(next)
    saveCart(userId, business.id, next)
  }
  const others = Object.keys(loadCarts(userId)).filter((id) => id !== business.id).length
  const categories = [...new Set(products.map((p) => p.category))]

  return (
    <>
      <header className="space-y-1">
        <h1 className="text-2xl font-display font-black">{business.name}</h1>
        <p className="text-sm text-slate-400">
          {CATEGORY_LABELS[business.category]} · {business.address}
        </p>
        {business.description && <p className="text-sm text-slate-400">{business.description}</p>}
        <Schedule hours={store.hours} />
      </header>
      {others > 0 && (
        <Alert>
          Tienes productos de {others === 1 ? 'otro comercio' : `otros ${others} comercios`}.{' '}
          <Link to="/carrito" className="font-semibold underline">
            Ver el carrito y pedir todo junto
          </Link>
        </Alert>
      )}
      {!business.open && (
        <Alert variant="warning">
          {business.acceptsScheduled
            ? 'Ahora no está atendiendo, pero puedes programar tu pedido.'
            : 'Este comercio no está recibiendo pedidos en este momento.'}
        </Alert>
      )}
      <div className="grid gap-5 lg:grid-cols-5 items-start">
        <div className="space-y-4 lg:col-span-3">
          {products.length === 0 && <p className="text-sm text-slate-400">Aún no hay productos publicados.</p>}
          {categories.map((category) => (
            <Card key={category} title={category}>
              <ul className="divide-y divide-slate-800">
                {products
                  .filter((p) => p.category === category)
                  .map((product) => {
                    const quantity = cart[product.id] ?? 0
                    return (
                      <li key={product.id} aria-label={product.name} className="flex items-center justify-between gap-3 py-3">
                        {product.photoUrl && (
                          <img
                            src={product.photoUrl}
                            alt={`Foto de ${product.name}`}
                            loading="lazy"
                            className="h-16 w-16 shrink-0 rounded-xl object-cover"
                          />
                        )}
                        <div className="min-w-0 flex-1">
                          <p className="text-sm font-semibold">{product.name}</p>
                          {product.description && <p className="text-xs text-slate-500">{product.description}</p>}
                          <p className="text-sm text-sky-300">
                            {formatCop(product.priceCop)}
                          </p>
                        </div>
                        {product.soldOut ? (
                          <span className="shrink-0 text-xs text-rose-300">Agotado</span>
                        ) : (
                          <div className="flex shrink-0 items-center gap-2">
                            {quantity > 0 && (
                              <>
                                <Button
                                  variant="secondary"
                                  size="sm"
                                  aria-label={`Quitar ${product.name}`}
                                  onClick={() => setCart(setQuantity(cart, product.id, quantity - 1))}
                                >
                                  −
                                </Button>
                                <span className="w-5 text-center text-sm" aria-live="polite">
                                  {quantity}
                                </span>
                              </>
                            )}
                            <Button
                              size="sm"
                              disabled={!business.open && !business.acceptsScheduled}
                              aria-label={`Agregar ${product.name}`}
                              onClick={() => setCart(setQuantity(cart, product.id, quantity + 1))}
                            >
                              +
                            </Button>
                          </div>
                        )}
                      </li>
                    )
                  })}
              </ul>
            </Card>
          ))}
        </div>
        <div className="lg:col-span-2 lg:sticky lg:top-32">
          <Checkout store={store} cart={cart} onOrdered={() => setCart({})} />
        </div>
      </div>
      <SellerCard seller={store.seller} />
      <StoreReviews businessId={business.id} />
    </>
  )
}

const SURCHARGE_LABELS = {
  NIGHT: 'recargo nocturno',
  HIGH_DEMAND: 'alta demanda',
  WEATHER: 'lluvia o mal clima',
}

function Checkout({ store, cart, onOrdered }: { store: Store; cart: Cart; onOrdered: () => void }) {
  const { business, products } = store
  const navigate = useNavigate()
  const queryClient = useQueryClient()
  const attempt = useRef<{ content: string; key: string }>()
  const form = useForm<z.infer<typeof checkoutSchema>>({
    resolver: zodResolver(checkoutSchema),
    defaultValues: {
      fulfillment: business.deliveryEnabled ? 'DELIVERY' : business.courierDeliveryEnabled ? 'COURIER' : 'PICKUP',
      deliveryAddress: '',
      notes: '',
    },
  })
  const fulfillment = form.watch('fulfillment')
  const [destination, setDestination] = useState<Point | null>(null)
  const [later, setLater] = useState(false)
  const [when, setWhen] = useState('')
  const [whenError, setWhenError] = useState<string>()
  // Cerrado ahora: solo se puede programar
  const scheduled = business.acceptsScheduled && (later || !business.open)
  const courier = fulfillment === 'COURIER'
  // La tarifa del domiciliario la calcula el servidor según el punto marcado y la hora
  const quotedFor = (scheduled && fromColombiaInput(when)) || undefined
  const quote = useQuery({
    queryKey: ['catalog', 'quote', business.id, destination, quotedFor],
    queryFn: () => catalogApi.quote(business.id, destination!, quotedFor),
    enabled: courier && destination !== null,
  })
  const feeCop = courier ? (quote.data?.feeCop ?? 0) : business.deliveryFeeCop
  const summary = summarize(products, cart, fulfillment, feeCop)
  const missingQuote = courier && !quote.data

  const { submit, error, sending } = useSubmit(form, async (values) => {
    const scheduledFor = scheduled ? fromColombiaInput(when) : null
    setWhenError(scheduled && !scheduledFor ? 'Elige el día y la hora' : undefined)
    if (scheduled && !scheduledFor) return
    const order: NewOrder = {
      ...values,
      businessId: business.id,
      items: summary.lines.map(({ item, quantity }) => ({ productId: item.id, quantity })),
      paymentMethod: 'CASH',
      expectedTotalCop: summary.totalCop,
      ...(values.fulfillment === 'COURIER' && destination
        ? { deliveryLatitude: destination.latitude, deliveryLongitude: destination.longitude }
        : {}),
      ...(scheduledFor ? { scheduledFor } : {}),
    }
    // Reintentar el mismo pedido reutiliza la clave; si cambia algo, es otro pedido
    const content = JSON.stringify(order)
    if (attempt.current?.content !== content) attempt.current = { content, key: crypto.randomUUID() }
    try {
      const created = await orderApi.place(order, attempt.current.key)
      onOrdered()
      await queryClient.invalidateQueries({ queryKey: ['orders'] })
      navigate(`/pedidos/${created.id}`)
    } finally {
      // Precios y existencias pudieron cambiar, con o sin éxito
      void queryClient.invalidateQueries({ queryKey: ['catalog'] })
    }
  })

  return (
    <Card title="Tu pedido">
      {summary.lines.length === 0 ? (
        <p className="text-sm text-slate-400">Agrega productos para continuar.</p>
      ) : (
        <form onSubmit={submit} noValidate className="space-y-4">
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
          <SelectField label="Forma de entrega" {...form.register('fulfillment')}>
            {business.deliveryEnabled && <option value="DELIVERY">{FULFILLMENT_LABELS.DELIVERY}</option>}
            {business.courierDeliveryEnabled && <option value="COURIER">{FULFILLMENT_LABELS.COURIER}</option>}
            {business.pickupEnabled && <option value="PICKUP">{FULFILLMENT_LABELS.PICKUP}</option>}
          </SelectField>
          {fulfillment !== 'PICKUP' && (
            <SavedAddressSelect
              onChoose={(saved) => {
                form.setValue('deliveryAddress', saved.address, { shouldValidate: true })
                form.setValue('notes', saved.notes ?? '')
                setDestination(
                  saved.latitude !== null && saved.longitude !== null
                    ? { latitude: saved.latitude, longitude: saved.longitude }
                    : null,
                )
              }}
            />
          )}
          {courier && (
            <>
              <LocationPicker label="Punto de entrega" value={destination} onChange={setDestination} />
              <ErrorAlert error={quote.error} />
              {quote.data && (
                <p className="text-xs text-slate-400">
                  A {quote.data.distanceKm.toLocaleString('es-CO')} km del comercio, en línea recta.
                </p>
              )}
              {quote.data && quote.data.surcharges.length > 0 && (
                <p className="text-xs text-amber-300">
                  La tarifa de {formatCop(quote.data.feeCop)} incluye sobre {formatCop(quote.data.baseCop)}:{' '}
                  {quote.data.surcharges.map((s) => `${SURCHARGE_LABELS[s.reason]} (${s.percent} %)`).join(', ')}.
                </p>
              )}
            </>
          )}
          {fulfillment !== 'PICKUP' && (
            <TextField
              label="Dirección de entrega"
              autoComplete="street-address"
              error={form.formState.errors.deliveryAddress?.message}
              {...form.register('deliveryAddress')}
            />
          )}
          <TextField label="Indicaciones (opcional)" maxLength={300} {...form.register('notes')} />
          {fulfillment !== 'PICKUP' && (
            <SaveAddress
              address={form.watch('deliveryAddress')}
              notes={form.watch('notes')}
              point={courier ? destination : null}
            />
          )}
          <dl className="border-t border-slate-800 pt-3 text-sm space-y-1">
            <div className="flex justify-between text-slate-400">
              <dt>Subtotal</dt>
              <dd>{formatCop(summary.subtotalCop)}</dd>
            </div>
            <div className="flex justify-between text-slate-400">
              <dt>Domicilio</dt>
              <dd>{missingQuote ? 'Marca el punto' : formatCop(summary.feeCop)}</dd>
            </div>
            <div className="flex justify-between text-base font-bold">
              <dt>Total</dt>
              <dd>{formatCop(summary.totalCop)}</dd>
            </div>
          </dl>
          <p className="text-xs text-slate-500">
            {courier ? 'Pagas en efectivo al domiciliario.' : 'Pagas en efectivo al recibir.'} No hay cargos adicionales.
          </p>
          {business.acceptsScheduled && (
            <ScheduleChoice
              openNow={business.open}
              scheduled={scheduled}
              onChange={setLater}
              value={when}
              onValue={setWhen}
              error={whenError}
              leadMinutes={store.maxDeliveryMinutes ?? 60}
            />
          )}
          {scheduled ? (
            <p className="text-sm text-slate-300">
              {fulfillment === 'PICKUP' ? 'Estará listo' : 'Llegará'} a más tardar a la hora que elijas. Si no se cumple,
              puedes cancelar sin costo.
            </p>
          ) : store.maxDeliveryMinutes !== null && (
            <p className="text-sm text-slate-300">
              {fulfillment === 'PICKUP' ? 'Listo para recoger' : 'Entrega'} en máximo{' '}
              {formatMinutes(store.maxDeliveryMinutes)} desde que pides. Si se vence, puedes cancelar sin costo.
            </p>
          )}
          <p className="text-xs text-slate-500">
            Precios en pesos con impuestos incluidos. Tienes 5 días hábiles de retracto, salvo excepciones como los
            alimentos preparados y perecederos. El comercio indica el tiempo de preparación al confirmar.{' '}
            <a href="/terminos" target="_blank" rel="noreferrer" className="text-sky-400 underline">
              Ver términos
            </a>
          </p>
          <ErrorAlert error={error} />
          <Button
            type="submit"
            className="w-full"
            loading={sending}
            disabled={(!business.open && !business.acceptsScheduled) || missingQuote}
          >
            {missingQuote ? 'Marca el punto de entrega' : `Confirmar pedido por ${formatCop(summary.totalCop)}`}
          </Button>
        </form>
      )}
    </Card>
  )
}
