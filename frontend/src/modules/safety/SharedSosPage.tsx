import { useEffect, useState } from 'react'
import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query'
import { useLocation } from 'react-router-dom'
import { SharedAlert, safetyApi } from '../../services/api/safety'
import { Button } from '../../components/ui/button'
import { Alert, Card, ErrorAlert } from '../../components/ui/surface'
import { Map } from '../../components/map/Map'
import { formatDate } from '../../utils/labels'
import { CallButtons } from './CallButtons'
import { mapsLink, timeAgo } from './share'

/** Lo que abre un contacto desde el enlace. No necesita cuenta. */
export function SharedSosPage() {
  const token = useLocation().hash.slice(1)
  const alert = useQuery({
    queryKey: ['sos', 'shared', token],
    queryFn: () => safetyApi.shared(token),
    enabled: token !== '',
    refetchInterval: (query) => (query.state.data?.status === 'ACTIVE' ? 5000 : false),
    refetchIntervalInBackground: true,
  })

  return (
    <main className="min-h-screen bg-[#090d16] text-slate-100 px-4 py-6">
      <div className="mx-auto max-w-xl space-y-5">
        <h1 className="text-2xl font-display font-black">Alerta SOS</h1>
        {!token && <Alert variant="warning">El enlace está incompleto. Pide que te lo envíen de nuevo.</Alert>}
        <ErrorAlert error={alert.error} />
        {alert.error && !alert.data && <CallButtons />}
        {token && alert.isPending && <p className="text-sm text-slate-400">Cargando…</p>}
        {alert.data && <Details alert={alert.data} token={token} />}
      </div>
    </main>
  )
}

/** Para que «hace 20 segundos» siga corriendo aunque no llegue nada nuevo. */
function useNow() {
  const [now, setNow] = useState(() => new Date())
  useEffect(() => {
    const timer = setInterval(() => setNow(new Date()), 5000)
    return () => clearInterval(timer)
  }, [])
  return now
}

function Details({ alert, token }: { alert: SharedAlert; token: string }) {
  const queryClient = useQueryClient()
  const now = useNow()
  const [confirming, setConfirming] = useState(false)
  const refresh = () => queryClient.invalidateQueries({ queryKey: ['sos', 'shared', token] })
  const acknowledge = useMutation({ mutationFn: () => safetyApi.acknowledge(token), onSettled: refresh })
  const attended = useMutation({ mutationFn: () => safetyApi.attended(token), onSettled: refresh })

  if (alert.status !== 'ACTIVE') {
    return (
      <Card title={`La alerta de ${alert.name} terminó`}>
        <Alert variant="success">
          {alert.status === 'SAFE' && `${alert.name} indicó que está a salvo.`}
          {alert.status === 'ATTENDED' && 'La alerta fue marcada como atendida.'}
          {alert.status === 'EXPIRED' && 'La alerta se cerró por el tiempo máximo.'}
          {alert.endedAt && ` (${formatDate(alert.endedAt)})`}
        </Alert>
        <p className="text-sm text-slate-400">
          La ubicación ya no se comparte. Confirma por tu cuenta que se encuentra bien.
        </p>
        <CallButtons numbers={alert.numbers} />
      </Card>
    )
  }

  const location = alert.location
  const stale = location !== null && now.getTime() - new Date(location.at).getTime() > 60_000

  return (
    <>
      <Card title={`${alert.name} pidió ayuda`} description={`Alerta activada el ${formatDate(alert.startedAt)}`}>
        {location ? (
          <>
            <p role="status" className={stale ? 'text-sm font-semibold text-amber-300' : 'text-sm text-slate-200'}>
              Última ubicación {timeAgo(location.at, now)}
              {location.accuracyM !== null && ` · precisión aproximada ${location.accuracyM} m`}
            </p>
            {stale && (
              <Alert variant="warning">
                La posición dejó de actualizarse: puede que haya cerrado la app, apagado la pantalla o perdido la señal.
              </Alert>
            )}
            <Map markers={[{ position: location, label: alert.name.split(' ')[0], color: '#e11d48' }]} />
            <a
              href={mapsLink(location.latitude, location.longitude)}
              target="_blank"
              rel="noreferrer"
              className="inline-block text-sm text-sky-400 underline"
            >
              Cómo llegar (abre Google Maps)
            </a>
          </>
        ) : (
          <Alert variant="warning">Todavía no ha llegado su ubicación. Llámale.</Alert>
        )}
        {alert.phone && (
          <Button asChild className="w-full">
            <a href={`tel:${alert.phone}`}>Llamar a {alert.name}</a>
          </Button>
        )}
      </Card>
      <Card title="Pedir ayuda a las autoridades" description="BarboYa no avisa a la policía: llama tú.">
        <CallButtons numbers={alert.numbers} />
      </Card>
      <Card title="Avisar cómo va">
        <ErrorAlert error={acknowledge.error ?? attended.error} />
        {alert.acknowledged ? (
          <Alert variant="success">Ya se le avisó que alguien vio la alerta.</Alert>
        ) : (
          <Button loading={acknowledge.isPending} onClick={() => acknowledge.mutate()}>
            La vi y voy a ayudar
          </Button>
        )}
        {confirming ? (
          <div className="space-y-2">
            <p className="text-sm text-amber-300">
              Se dejará de compartir la ubicación. Hazlo solo si ya confirmaste que la persona está atendida.
            </p>
            <div className="flex flex-wrap gap-2">
              <Button variant="destructive" size="sm" loading={attended.isPending} onClick={() => attended.mutate()}>
                Sí, ya fue atendida
              </Button>
              <Button variant="secondary" size="sm" onClick={() => setConfirming(false)}>
                No, seguir viendo
              </Button>
            </div>
          </div>
        ) : (
          <Button variant="secondary" size="sm" onClick={() => setConfirming(true)}>
            Marcar como atendida
          </Button>
        )}
      </Card>
    </>
  )
}
