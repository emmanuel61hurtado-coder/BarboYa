import { useState } from 'react'
import { useForm } from 'react-hook-form'
import { zodResolver } from '@hookform/resolvers/zod'
import { Link, useLocation } from 'react-router-dom'
import type { z } from 'zod'
import { useAuth } from '../../contexts/AuthContext'
import { useSubmit } from '../../hooks/useSubmit'
import { ApiError } from '../../services/api/client'
import { loginSchema } from '../../validations/auth'
import { TextField } from '../../components/ui/field'
import { Button } from '../../components/ui/button'
import { Alert, Card, ErrorAlert } from '../../components/ui/surface'

export function LoginPage() {
  const { signIn } = useAuth()
  const notice = (useLocation().state as { notice?: string } | null)?.notice
  const form = useForm<z.infer<typeof loginSchema>>({ resolver: zodResolver(loginSchema) })
  // El campo del código aparece solo si la cuenta tiene segundo factor
  const [askCode, setAskCode] = useState(false)
  // Al ingresar, las rutas redirigen solas a la pantalla pedida
  const { submit, error, sending } = useSubmit(form, async (values) => {
    try {
      await signIn(values.identifier, values.password, askCode ? values.code : undefined)
    } catch (failure) {
      if (!(failure instanceof ApiError) || failure.code !== 'MFA_REQUIRED') throw failure
      setAskCode(true)
    }
  })
  const { errors } = form.formState

  return (
    <Card title="Iniciar sesión">
      {notice && <Alert variant="success">{notice}</Alert>}
      <ErrorAlert error={error} />
      <form onSubmit={submit} noValidate className="space-y-4">
        <TextField
          label="Correo o celular"
          autoComplete="username"
          error={errors.identifier?.message}
          {...form.register('identifier')}
        />
        <TextField
          label="Contraseña"
          type="password"
          autoComplete="current-password"
          error={errors.password?.message}
          {...form.register('password')}
        />
        {askCode && (
          <TextField
            label="Código de verificación"
            hint="El de tu aplicación de autenticación o uno de respaldo"
            autoComplete="one-time-code"
            maxLength={40}
            autoFocus
            {...form.register('code')}
          />
        )}
        <Button type="submit" className="w-full" loading={sending}>
          Ingresar
        </Button>
      </form>
      <div className="flex justify-between text-sm">
        <Button asChild variant="link" size="inline">
          <Link to="/recuperar">Olvidé mi contraseña</Link>
        </Button>
        <Button asChild variant="link" size="inline">
          <Link to="/registro">Crear cuenta</Link>
        </Button>
      </div>
    </Card>
  )
}
