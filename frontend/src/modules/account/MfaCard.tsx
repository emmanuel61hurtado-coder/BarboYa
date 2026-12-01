import { useState } from 'react'
import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query'
import { authApi } from '../../services/api/auth'
import { useAuth } from '../../contexts/AuthContext'
import { TextField } from '../../components/ui/field'
import { Button } from '../../components/ui/button'
import { Alert, Card, ErrorAlert } from '../../components/ui/surface'
import { QrCode } from './QrCode'

export function MfaCard() {
  const queryClient = useQueryClient()
  const { reloadUser } = useAuth()
  const status = useQuery({ queryKey: ['mfa'], queryFn: authApi.mfaStatus })
  const [codes, setCodes] = useState<string[] | null>(null)
  const changed = async () => {
    await Promise.all([queryClient.invalidateQueries(), reloadUser()])
  }
  const data = status.data

  return (
    <Card
      title="Segundo factor"
      description="Además de la contraseña, se pide un código de una aplicación como Google Authenticator, Microsoft Authenticator o Authy."
    >
      <ErrorAlert error={status.error} />
      {data?.setupRequired && (
        <Alert variant="warning">Tu cuenta es del equipo: actívalo para poder usar la administración.</Alert>
      )}
      {codes ? (
        <RecoveryCodes codes={codes} onDone={() => setCodes(null)} />
      ) : (
        data &&
        (data.enabled ? (
          <Enabled left={data.recoveryCodesLeft} onCodes={setCodes} onChanged={changed} />
        ) : (
          <Activate
            onEnabled={async (created) => {
              setCodes(created)
              await changed()
            }}
          />
        ))
      )}
    </Card>
  )
}

function Activate({ onEnabled }: { onEnabled: (codes: string[]) => Promise<void> }) {
  const [password, setPassword] = useState('')
  const [code, setCode] = useState('')
  const setup = useMutation({ mutationFn: authApi.mfaSetup, onSuccess: () => setPassword('') })
  const enable = useMutation({ mutationFn: authApi.mfaEnable, onSuccess: onEnabled })

  if (!setup.data) {
    return (
      <form
        noValidate
        className="space-y-3"
        onSubmit={(event) => {
          event.preventDefault()
          if (password) setup.mutate(password)
        }}
      >
        <ErrorAlert error={setup.error} />
        <div className="max-w-xs">
          <TextField
            label="Contraseña para activarlo"
            type="password"
            autoComplete="current-password"
            value={password}
            onChange={(e) => setPassword(e.target.value)}
          />
        </div>
        <Button type="submit" size="sm" disabled={!password} loading={setup.isPending}>
          Activar segundo factor
        </Button>
      </form>
    )
  }

  return (
    <div className="space-y-3">
      <p className="text-sm">1. Escanea este código con tu aplicación de autenticación.</p>
      <QrCode value={setup.data.uri} label="Código QR para la aplicación de autenticación" />
      <p className="text-xs text-slate-400">
        ¿Estás en el mismo teléfono?{' '}
        <a className="text-sky-400 hover:underline" href={setup.data.uri}>
          Abrir en la aplicación
        </a>{' '}
        o escribe esta clave: <code className="break-all text-slate-200">{setup.data.secret}</code>
      </p>
      <form
        noValidate
        className="space-y-3"
        onSubmit={(event) => {
          event.preventDefault()
          if (code.trim()) enable.mutate(code.trim())
        }}
      >
        <ErrorAlert error={enable.error} />
        <div className="max-w-xs">
          <TextField
            label="2. Código de 6 dígitos que muestra la aplicación"
            inputMode="numeric"
            autoComplete="one-time-code"
            maxLength={6}
            value={code}
            onChange={(e) => setCode(e.target.value)}
          />
        </div>
        <Button type="submit" size="sm" disabled={!code.trim()} loading={enable.isPending}>
          Confirmar
        </Button>
      </form>
    </div>
  )
}

function RecoveryCodes({ codes, onDone }: { codes: string[]; onDone: () => void }) {
  return (
    <div className="space-y-3">
      <Alert variant="warning">
        Guarda estos códigos de respaldo ahora: no se vuelven a mostrar. Cada uno sirve una sola vez si no tienes el
        teléfono. También se cerraron tus otras sesiones.
      </Alert>
      <ul aria-label="Códigos de respaldo" className="grid gap-1 sm:grid-cols-2 font-mono text-sm">
        {codes.map((code) => (
          <li key={code}>{code}</li>
        ))}
      </ul>
      <Button size="sm" onClick={onDone}>
        Ya los guardé
      </Button>
    </div>
  )
}

function Enabled({ left, onCodes, onChanged }: {
  left: number
  onCodes: (codes: string[]) => void
  onChanged: () => Promise<void>
}) {
  const [code, setCode] = useState('')
  const regenerate = useMutation({
    mutationFn: authApi.mfaRecoveryCodes,
    onSuccess: async (created) => {
      setCode('')
      onCodes(created)
      await onChanged()
    },
  })
  const disable = useMutation({ mutationFn: authApi.mfaDisable, onSuccess: onChanged })

  return (
    <div className="space-y-3">
      <Alert variant="success">El segundo factor está activo. Te quedan {left} códigos de respaldo.</Alert>
      <ErrorAlert error={regenerate.error ?? disable.error} />
      <div className="max-w-xs">
        <TextField
          label="Código actual o de respaldo"
          hint="Necesario para cambiar esta configuración"
          autoComplete="one-time-code"
          maxLength={40}
          value={code}
          onChange={(e) => setCode(e.target.value)}
        />
      </div>
      <div className="flex flex-wrap gap-2">
        <Button
          size="sm"
          variant="secondary"
          disabled={!code.trim()}
          loading={regenerate.isPending}
          onClick={() => {
            disable.reset()
            regenerate.mutate(code.trim())
          }}
        >
          Generar códigos nuevos
        </Button>
        <Button
          size="sm"
          variant="destructive"
          disabled={!code.trim()}
          loading={disable.isPending}
          onClick={() => {
            regenerate.reset()
            disable.mutate(code.trim())
          }}
        >
          Desactivar
        </Button>
      </div>
    </div>
  )
}
