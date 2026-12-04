import { useEffect } from 'react'
import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query'
import { Link } from 'react-router-dom'
import { notificationApi } from '../../services/api/notifications'
import { useCurrentUser } from '../../contexts/AuthContext'
import { Button } from '../../components/ui/button'
import { Alert, Card, ErrorAlert } from '../../components/ui/surface'
import { cn } from '../../utils/cn'
import { formatDate } from '../../utils/labels'
import { disablePush, enablePush, ownSubscription, pushSupported } from './push'

export function NotificationsPage() {
  const queryClient = useQueryClient()
  const inbox = useQuery({ queryKey: ['notifications'], queryFn: notificationApi.inbox })
  const unread = inbox.data?.unread ?? 0

  useEffect(() => {
    if (unread === 0) return
    // Se marcan como leídos poco después, para alcanzar a distinguir los nuevos
    const timer = setTimeout(() => {
      void notificationApi
        .readAll()
        .then(() => queryClient.invalidateQueries({ queryKey: ['notifications'] }))
        .catch(() => undefined)
    }, 1500)
    return () => clearTimeout(timer)
  }, [unread, queryClient])

  return (
    <>
      <h1 className="text-2xl font-display font-black">Avisos</h1>
      <DeviceCard />
      <Card description="Se conservan 30 días.">
        <ErrorAlert error={inbox.error} />
        {inbox.isPending && <p className="text-sm text-slate-400">Cargando…</p>}
        {inbox.data?.items.length === 0 && <p className="text-sm text-slate-400">Todavía no tienes avisos.</p>}
        <ul className="divide-y divide-slate-800">
          {inbox.data?.items.map((item) => (
            <li key={item.id}>
              <Link to={item.url} className="block py-3 hover:bg-slate-800/40">
                <span className="flex flex-wrap items-center justify-between gap-2">
                  <span className={cn('text-sm', item.read ? 'text-slate-300' : 'font-bold text-white')}>
                    {item.title}
                    {!item.read && <span className="ml-2 text-xs font-semibold text-sky-400">Nuevo</span>}
                  </span>
                  <span className="text-xs text-slate-500">{formatDate(item.at)}</span>
                </span>
                <span className="block text-sm text-slate-400">{item.body}</span>
              </Link>
            </li>
          ))}
        </ul>
      </Card>
    </>
  )
}

function DeviceCard() {
  const user = useCurrentUser()
  const queryClient = useQueryClient()
  const supported = pushSupported()
  const setup = useQuery({ queryKey: ['push', 'setup'], queryFn: notificationApi.pushSetup })
  const active = useQuery({
    queryKey: ['push', 'device', user.id],
    queryFn: async () => Boolean(await ownSubscription(user.id)),
    enabled: supported,
  })
  const change = useMutation({
    mutationFn: (turnOn: boolean) => (turnOn ? enablePush(setup.data!.publicKey, user.id) : disablePush()),
    onSettled: () => queryClient.invalidateQueries({ queryKey: ['push'] }),
  })

  if (!setup.data) return <ErrorAlert error={setup.error} />

  return (
    <Card
      title="Avisos con la app cerrada"
      description="Llegan a este dispositivo aunque BarboYa no esté abierta, mientras tu sesión siga activa."
    >
      <ErrorAlert error={change.error} />
      {!setup.data.enabled ? (
        <Alert>Todavía no están disponibles. Los avisos aparecen aquí, dentro de la aplicación.</Alert>
      ) : !supported ? (
        <Alert>Este navegador no permite recibirlos.</Alert>
      ) : active.data ? (
        <>
          <Alert variant="success">Activados en este dispositivo.</Alert>
          <Button variant="secondary" size="sm" loading={change.isPending} onClick={() => change.mutate(false)}>
            Desactivar en este dispositivo
          </Button>
        </>
      ) : (
        <Button size="sm" loading={change.isPending} onClick={() => change.mutate(true)}>
          Activar en este dispositivo
        </Button>
      )}
    </Card>
  )
}
