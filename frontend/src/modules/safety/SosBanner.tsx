import { useCallback, useState } from 'react'
import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query'
import { Link } from 'react-router-dom'
import { safetyApi } from '../../services/api/safety'
import { Button } from '../../components/ui/button'
import { ErrorAlert } from '../../components/ui/surface'
import { formatTime } from '../../utils/labels'
import { useLiveLocation } from './useLiveLocation'

export const useCurrentAlert = () =>
  useQuery({
    queryKey: ['sos'],
    queryFn: safetyApi.current,
    refetchInterval: (query) => (query.state.data?.active ? 10_000 : 60_000),
  })

/**
 * Presente en todas las pantallas: mientras la alerta esté activa comparte la
 * ubicación, aunque la persona navegue por la app.
 */
export function SosBanner() {
  const queryClient = useQueryClient()
  const alert = useCurrentAlert().data?.active ?? null
  const refresh = useCallback(() => void queryClient.invalidateQueries({ queryKey: ['sos'] }), [queryClient])
  const sharing = useLiveLocation(alert !== null, refresh)
  const [confirming, setConfirming] = useState(false)
  const end = useMutation({
    mutationFn: safetyApi.end,
    onSettled: () => {
      setConfirming(false)
      refresh()
    },
  })

  if (!alert) return null

  return (
    <section aria-label="Alerta SOS activa" className="rounded-2xl border-2 border-rose-500 bg-rose-950/70 p-4 space-y-2">
      <p className="font-bold text-rose-100">SOS activo: tu ubicación se está compartiendo</p>
      <p role="status" className="text-sm text-rose-100">
        {sharing.kind === 'sent' && `Última ubicación enviada a las ${formatTime(sharing.at.toISOString())}`}
        {sharing.kind === 'starting' && 'Obteniendo tu ubicación…'}
        {sharing.kind === 'blocked' &&
          'No hay permiso de ubicación. Actívalo en el navegador para que tus contactos puedan verte.'}
        {sharing.kind === 'offline' && 'Sin conexión con el servidor. Llama al 123.'}
      </p>
      {alert.acknowledgedAt && <p className="text-sm font-semibold text-emerald-300">Un contacto vio tu alerta y va a ayudarte.</p>}
      <p className="text-xs text-rose-200">Deja BarboYa abierta y la pantalla encendida: cerrada no puede enviar tu posición.</p>
      <ErrorAlert error={end.error} />
      <div className="flex flex-wrap items-center gap-2">
        <Button asChild variant="destructive" size="sm">
          <a href="tel:123">Llamar al 123</a>
        </Button>
        <Button asChild variant="secondary" size="sm">
          <Link to="/emergencia">Enviar a mis contactos</Link>
        </Button>
        {confirming ? (
          <>
            <Button size="sm" loading={end.isPending} onClick={() => end.mutate()}>
              Sí, estoy a salvo
            </Button>
            <Button variant="secondary" size="sm" onClick={() => setConfirming(false)}>
              Seguir compartiendo
            </Button>
          </>
        ) : (
          <Button variant="secondary" size="sm" onClick={() => setConfirming(true)}>
            Desactivar alerta
          </Button>
        )}
      </div>
    </section>
  )
}
