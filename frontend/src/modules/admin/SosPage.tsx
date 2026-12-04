import { useState } from 'react'
import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query'
import { StaffSosAlert, safetyApi } from '../../services/api/safety'
import { TextField } from '../../components/ui/field'
import { Button } from '../../components/ui/button'
import { Card, ErrorAlert } from '../../components/ui/surface'
import { Map } from '../../components/map/Map'
import { ROLE_LABELS, formatDate } from '../../utils/labels'
import type { Role } from '../../services/api/types'
import { mapsLink, timeAgo } from '../safety/share'

export function SosPage() {
  const alerts = useQuery({
    queryKey: ['admin', 'sos', 'list'],
    queryFn: safetyApi.activeForStaff,
    refetchInterval: 10_000,
    refetchIntervalInBackground: true,
  })

  return (
    <>
      <h1 className="text-2xl font-display font-black">Alertas SOS</h1>
      <p className="text-sm text-slate-400">
        Llama primero a la persona; si no responde o está en peligro, llama al 123. Cada consulta queda en la auditoría.
      </p>
      <ErrorAlert error={alerts.error} />
      {alerts.data?.length === 0 && <p className="text-sm text-slate-400">No hay alertas activas.</p>}
      <ul className="space-y-4">
        {alerts.data?.map((alert) => (
          <li key={alert.id} aria-label={alert.name}>
            <AlertCard alert={alert} />
          </li>
        ))}
      </ul>
    </>
  )
}

function AlertCard({ alert }: { alert: StaffSosAlert }) {
  const queryClient = useQueryClient()
  const [note, setNote] = useState('')
  const attend = useMutation({
    mutationFn: () => safetyApi.attendByStaff(alert.id, note.trim()),
    onSettled: () => queryClient.invalidateQueries({ queryKey: ['admin', 'sos'] }),
  })
  const location = alert.location

  return (
    <Card title={alert.name} description={`${ROLE_LABELS[alert.role as Role]} · activada el ${formatDate(alert.startedAt)}`}>
      <div className="flex flex-wrap gap-2">
        <Button asChild size="sm">
          <a href={`tel:${alert.phone}`}>Llamar {alert.phone}</a>
        </Button>
        <Button asChild variant="destructive" size="sm">
          <a href="tel:123">Llamar al 123</a>
        </Button>
      </div>
      {alert.acknowledgedAt && <p className="text-sm text-emerald-300">Un contacto ya vio la alerta.</p>}
      {location ? (
        <>
          <p className="text-sm">
            Última ubicación {timeAgo(location.at)}: {location.latitude.toFixed(5)}, {location.longitude.toFixed(5)} ·{' '}
            <a href={mapsLink(location.latitude, location.longitude)} target="_blank" rel="noreferrer" className="text-sky-400 underline">
              Abrir en Google Maps
            </a>
          </p>
          <Map markers={[{ position: location, label: alert.name.split(' ')[0], color: '#e11d48' }]} />
        </>
      ) : (
        <p className="text-sm text-amber-300">Sin ubicación todavía.</p>
      )}
      {alert.contacts.length > 0 && (
        <ul className="text-sm">
          {alert.contacts.map((contact) => (
            <li key={contact.id}>
              Contacto: {contact.name} ·{' '}
              <a href={`tel:${contact.phone}`} className="text-sky-400">
                {contact.phone}
              </a>
            </li>
          ))}
        </ul>
      )}
      <form
        noValidate
        className="space-y-2 border-t border-slate-800 pt-3"
        onSubmit={(event) => {
          event.preventDefault()
          attend.mutate()
        }}
      >
        <ErrorAlert error={attend.error} />
        <TextField
          label="Cómo se atendió"
          hint="La persona lo verá. Mínimo 10 letras"
          maxLength={300}
          value={note}
          onChange={(e) => setNote(e.target.value)}
        />
        <Button type="submit" variant="secondary" size="sm" disabled={note.trim().length < 10} loading={attend.isPending}>
          Marcar como atendida
        </Button>
      </form>
    </Card>
  )
}
