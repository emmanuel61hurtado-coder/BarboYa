import { useEffect, useState } from 'react'
import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query'
import { MessageCircle } from 'lucide-react'
import { chatApi, Conversation, Party } from '../../services/api/chat'
import { TextField } from '../../components/ui/field'
import { Button } from '../../components/ui/button'
import { ErrorAlert } from '../../components/ui/surface'
import { cn } from '../../utils/cn'
import { formatTime } from '../../utils/labels'

export const PARTY_LABELS: Record<Party, string> = {
  CUSTOMER: 'Cliente',
  BUSINESS: 'Comercio',
  COURIER: 'Domiciliario',
}

/** Botón con los mensajes sin leer; al abrirlo, las conversaciones del pedido. */
export function OrderChat({ orderId }: { orderId: string }) {
  const [open, setOpen] = useState(false)
  const unread = useQuery({ queryKey: ['chat', 'unread'], queryFn: chatApi.unread, refetchInterval: 30_000 })
  const count = unread.data?.find((u) => u.orderId === orderId)?.count ?? 0

  return (
    <div className="space-y-3">
      <Button variant={count ? 'primary' : 'secondary'} size="sm" aria-expanded={open} onClick={() => setOpen(!open)}>
        <MessageCircle aria-hidden className="h-4 w-4" />
        {open ? 'Ocultar mensajes' : count ? `Mensajes (${count} sin leer)` : 'Mensajes'}
      </Button>
      {open && <Threads orderId={orderId} />}
    </div>
  )
}

function Threads({ orderId }: { orderId: string }) {
  const threads = useQuery({
    queryKey: ['chat', 'order', orderId],
    queryFn: () => chatApi.conversations(orderId),
    refetchInterval: 15_000,
  })
  const [chosen, setChosen] = useState<Party | null>(null)
  // Primero la conversación que tiene algo por leer
  const current =
    threads.data?.find((t) => t.party === chosen) ?? threads.data?.find((t) => t.unread > 0) ?? threads.data?.[0]

  return (
    <div className="space-y-3 rounded-2xl border border-slate-700 p-3">
      <ErrorAlert error={threads.error} />
      {threads.isPending && <p className="text-sm text-slate-400">Cargando…</p>}
      {threads.data && threads.data.length > 1 && (
        <div className="flex flex-wrap gap-2" role="group" aria-label="Con quién hablar">
          {threads.data.map((thread) => (
            <Button
              key={thread.party}
              size="sm"
              variant={thread.party === current?.party ? 'primary' : 'secondary'}
              aria-pressed={thread.party === current?.party}
              onClick={() => setChosen(thread.party)}
            >
              {PARTY_LABELS[thread.party]}
              {thread.unread > 0 && thread.party !== current?.party ? ` (${thread.unread})` : ''}
            </Button>
          ))}
        </div>
      )}
      {current && <Thread key={current.party} orderId={orderId} thread={current} onShown={setChosen} />}
    </div>
  )
}

function Thread({ orderId, thread, onShown }: {
  orderId: string
  thread: Conversation
  onShown: (party: Party) => void
}) {
  const queryClient = useQueryClient()
  const [text, setText] = useState('')
  const send = useMutation({
    mutationFn: (body: string) => chatApi.send(orderId, thread.party, body),
    onSuccess: () => setText(''),
    onSettled: () => queryClient.invalidateQueries({ queryKey: ['chat'] }),
  })

  useEffect(() => {
    // La conversación mostrada se queda elegida: leerla no debe saltar a otra
    onShown(thread.party)
    if (thread.unread > 0) {
      void chatApi
        .markRead(orderId, thread.party)
        .then(() => queryClient.invalidateQueries({ queryKey: ['chat'] }))
        // Si falla, sigue marcado como pendiente y se reintenta con el siguiente aviso
        .catch(() => undefined)
    }
  }, [orderId, thread.party, thread.unread, onShown, queryClient])

  return (
    <div className="space-y-3">
      <p className="text-xs text-slate-400">Con {thread.name}</p>
      <ol aria-label={`Conversación con ${thread.name}`} className="max-h-64 space-y-2 overflow-y-auto">
        {thread.messages.map((message) => (
          <li key={message.id} className={cn('flex', message.mine ? 'justify-end' : 'justify-start')}>
            <div className={cn('max-w-[85%] rounded-2xl px-3 py-2', message.mine ? 'bg-sky-700' : 'bg-slate-800')}>
              <p className="text-sm whitespace-pre-wrap break-words">
                <span className="sr-only">{message.mine ? 'Tú: ' : `${thread.name}: `}</span>
                {message.body}
              </p>
              <p className="text-[11px] text-slate-300/70">{formatTime(message.at)}</p>
            </div>
          </li>
        ))}
      </ol>
      {thread.messages.length === 0 && <p className="text-sm text-slate-500">Todavía no hay mensajes.</p>}
      <ErrorAlert error={send.error} />
      {thread.open ? (
        <form
          noValidate
          className="flex items-end gap-2"
          onSubmit={(event) => {
            event.preventDefault()
            if (text.trim() && !send.isPending) send.mutate(text.trim())
          }}
        >
          <div className="min-w-0 flex-1">
            <TextField
              label="Escribe un mensaje"
              maxLength={500}
              autoComplete="off"
              value={text}
              onChange={(e) => setText(e.target.value)}
            />
          </div>
          <Button type="submit" disabled={!text.trim()} loading={send.isPending}>
            Enviar
          </Button>
        </form>
      ) : (
        <p className="text-xs text-slate-500">El chat de este pedido está cerrado. Si necesitas ayuda, abre un caso.</p>
      )}
    </div>
  )
}
