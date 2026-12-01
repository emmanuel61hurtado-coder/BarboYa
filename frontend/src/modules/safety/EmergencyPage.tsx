import { useState } from 'react'
import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query'
import { EmergencyContact, EndedBy, MyAlert, safetyApi } from '../../services/api/safety'
import { useCurrentUser } from '../../contexts/AuthContext'
import { TextField } from '../../components/ui/field'
import { Button } from '../../components/ui/button'
import { Alert, Card, ErrorAlert } from '../../components/ui/surface'
import { formatTime } from '../../utils/labels'
import { CallButtons } from './CallButtons'
import { useCurrentAlert } from './SosBanner'
import { smsLink, sosMessage, sosUrl, whatsappLink } from './share'

const CLOSED_BY: Record<EndedBy, string> = {
  USER: 'la desactivaste',
  CONTACT: 'un contacto la marcó como atendida',
  STAFF: 'el equipo de BarboYa la marcó como atendida',
  SYSTEM: 'llegó al tiempo máximo',
}

export function EmergencyPage() {
  const queryClient = useQueryClient()
  const numbers = useQuery({ queryKey: ['safety', 'numbers'], queryFn: safetyApi.numbers })
  const contacts = useQuery({ queryKey: ['safety', 'contacts'], queryFn: safetyApi.contacts })
  const current = useCurrentAlert()
  const start = useMutation({
    mutationFn: safetyApi.start,
    onSuccess: () => queryClient.invalidateQueries({ queryKey: ['sos'] }),
  })
  const active = current.data?.active
  const closed = current.data?.closed

  return (
    <>
      <h1 className="text-2xl font-display font-black">Emergencia</h1>
      <Card title="Llamar ahora" description="BarboYa no avisa a la policía por ti: en una emergencia, llama.">
        <CallButtons numbers={numbers.data} />
      </Card>
      <ErrorAlert error={current.error ?? start.error} />
      {closed && (
        <Alert variant="success">
          Tu alerta se cerró a las {formatTime(closed.endedAt)}: {CLOSED_BY[closed.endedBy]}.
          {closed.note && ` ${closed.note}`} Ya no se comparte tu ubicación.
        </Alert>
      )}
      {active ? (
        <ShareCard alert={active} contacts={contacts.data ?? []} emailed={start.data?.emailed ?? 0} />
      ) : (
        <Card
          title="Alerta SOS"
          description="Comparte tu ubicación en vivo con tus contactos hasta que la desactives o alguien la atienda (máximo 24 horas)."
        >
          <Button
            variant="destructive"
            className="w-full py-6 text-lg"
            loading={start.isPending}
            onClick={() => start.mutate()}
          >
            Activar alerta SOS
          </Button>
          <p className="text-xs text-slate-500">
            También la ve el equipo de BarboYa, que no garantiza atenderla de inmediato. Úsala solo para pedir ayuda real.
          </p>
          {contacts.data?.length === 0 && (
            <Alert variant="warning">
              Todavía no tienes contactos. Puedes activar la alerta y compartir el enlace, pero es mejor agregarlos antes.
            </Alert>
          )}
        </Card>
      )}
      <ContactsCard contacts={contacts.data} error={contacts.error} />
    </>
  )
}

function ShareCard({ alert, contacts, emailed }: {
  alert: MyAlert
  contacts: EmergencyContact[]
  emailed: number
}) {
  const user = useCurrentUser()
  const url = sosUrl(window.location.origin, alert.shareToken)
  const text = sosMessage(user.fullName, url)
  const [copied, setCopied] = useState<boolean | null>(null)

  const copy = async () => {
    try {
      await navigator.clipboard.writeText(text)
      setCopied(true)
    } catch {
      setCopied(false)
    }
  }

  return (
    <Card
      title="Envía tu ubicación"
      description="Toca un contacto y presiona enviar en WhatsApp o en mensajes: la app no puede enviarlo por ti."
    >
      {emailed > 0 && (
        <Alert variant="success">
          Enviamos el enlace por correo a {emailed === 1 ? '1 contacto' : `${emailed} contactos`}.
        </Alert>
      )}
      <ul className="divide-y divide-slate-800">
        {contacts.map((contact) => (
          <li key={contact.id} aria-label={contact.name} className="flex flex-wrap items-center justify-between gap-2 py-2">
            <span className="text-sm">
              {contact.name} <span className="text-slate-500">{contact.phone}</span>
            </span>
            <span className="flex gap-2">
              <Button asChild size="sm">
                <a href={whatsappLink(contact.phone, text)} target="_blank" rel="noreferrer">
                  WhatsApp
                </a>
              </Button>
              <Button asChild variant="secondary" size="sm">
                <a href={smsLink(contact.phone, text)}>SMS</a>
              </Button>
              <Button asChild variant="secondary" size="sm">
                <a href={`tel:${contact.phone}`}>Llamar</a>
              </Button>
            </span>
          </li>
        ))}
      </ul>
      <div className="flex flex-wrap gap-2">
        <Button variant="secondary" size="sm" onClick={copy}>
          Copiar mensaje
        </Button>
        {'share' in navigator && (
          <Button
            variant="secondary"
            size="sm"
            // Cerrar el menú de compartir sin elegir no es un error
            onClick={() => void navigator.share({ text }).catch(() => undefined)}
          >
            Compartir con otra app
          </Button>
        )}
      </div>
      {copied === true && <Alert variant="success">Mensaje copiado.</Alert>}
      {copied === false && <Alert variant="warning">No se pudo copiar. Copia este enlace: {url}</Alert>}
      <p className="text-xs text-slate-500 break-all">Quien tenga este enlace ve tu ubicación: {url}</p>
    </Card>
  )
}

function ContactsCard({ contacts, error }: { contacts: EmergencyContact[] | undefined; error: unknown }) {
  const queryClient = useQueryClient()
  const empty = { name: '', phone: '', email: '', consent: false }
  const [form, setForm] = useState(empty)
  const refresh = () => queryClient.invalidateQueries({ queryKey: ['safety', 'contacts'] })
  const add = useMutation({
    mutationFn: safetyApi.addContact,
    onSuccess: async () => {
      setForm(empty)
      await refresh()
    },
  })
  const remove = useMutation({ mutationFn: safetyApi.removeContact, onSettled: refresh })
  const ready = form.name.trim().length >= 2 && form.phone.trim().length >= 10 && form.consent

  return (
    <Card title="Mis contactos de confianza" description="Hasta 3 personas a quienes enviar tu ubicación.">
      <ErrorAlert error={error ?? remove.error} />
      <ul className="divide-y divide-slate-800">
        {contacts?.map((contact) => (
          <li key={contact.id} aria-label={contact.name} className="flex items-center justify-between gap-3 py-2">
            <span className="min-w-0 text-sm">
              <span className="font-semibold">{contact.name}</span>
              <span className="block text-xs text-slate-500 break-all">
                {contact.phone}
                {contact.email && ` · ${contact.email}`}
              </span>
            </span>
            <Button
              variant="secondary"
              size="sm"
              loading={remove.isPending && remove.variables === contact.id}
              onClick={() => remove.mutate(contact.id)}
            >
              Quitar
            </Button>
          </li>
        ))}
      </ul>
      {(contacts?.length ?? 0) < 3 && (
        <form
          noValidate
          className="space-y-3"
          onSubmit={(event) => {
            event.preventDefault()
            if (ready) add.mutate(form)
          }}
        >
          <ErrorAlert error={add.error} />
          <div className="grid gap-3 sm:grid-cols-3">
            <TextField label="Nombre del contacto" maxLength={80} value={form.name} onChange={(e) => setForm({ ...form, name: e.target.value })} />
            <TextField label="Celular del contacto" type="tel" value={form.phone} onChange={(e) => setForm({ ...form, phone: e.target.value })} />
            <TextField
              label="Correo (opcional)"
              type="email"
              hint="Se le escribe solo al activar la alerta"
              value={form.email}
              onChange={(e) => setForm({ ...form, email: e.target.value })}
            />
          </div>
          <label className="flex items-start gap-2 text-sm">
            <input
              type="checkbox"
              className="mt-1"
              checked={form.consent}
              onChange={(e) => setForm({ ...form, consent: e.target.checked })}
            />
            Esta persona sabe y acepta que guardemos sus datos para avisarle en una emergencia.
          </label>
          <Button type="submit" size="sm" disabled={!ready} loading={add.isPending}>
            Agregar contacto
          </Button>
        </form>
      )}
    </Card>
  )
}
