import { useState } from 'react'
import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query'
import { adminApi, PricingRules } from '../../services/api/admin'
import { TextField } from '../../components/ui/field'
import { Button } from '../../components/ui/button'
import { Alert, Card, ErrorAlert } from '../../components/ui/surface'
import { formatDate } from '../../utils/labels'

export function PricingPage() {
  const rules = useQuery({ queryKey: ['admin', 'pricing'], queryFn: adminApi.pricing })

  return (
    <>
      <h1 className="text-2xl font-display font-black">Tarifas de domicilio</h1>
      <ErrorAlert error={rules.error} />
      {rules.data && <PricingForm rules={rules.data} />}
    </>
  )
}

function PricingForm({ rules }: { rules: PricingRules }) {
  const queryClient = useQueryClient()
  const weatherActive = rules.weatherUntil !== null && new Date(rules.weatherUntil) > new Date()
  const [values, setValues] = useState({
    nightPercent: rules.nightPercent,
    nightFrom: rules.nightFrom,
    nightTo: rules.nightTo,
    demandPercent: rules.demandPercent,
    demandMinWaiting: rules.demandMinWaiting,
    weatherPercent: rules.weatherPercent,
    weatherHours: weatherActive ? 1 : 0,
  })
  const save = useMutation({
    mutationFn: adminApi.changePricing,
    onSuccess: (saved) => queryClient.setQueryData(['admin', 'pricing'], saved),
  })
  const field = (name: keyof typeof values, label: string, min: number, max: number, hint?: string) => (
    <div className="w-full sm:w-56">
      <TextField
        label={label}
        hint={hint}
        type="number"
        min={min}
        max={max}
        value={values[name]}
        onChange={(e) => setValues({ ...values, [name]: Math.trunc(Number(e.target.value)) })}
      />
    </div>
  )

  return (
    <Card
      description={`Los recargos se suman sobre la tarifa por distancia, hasta un máximo total de ${rules.maxTotalPercent} %. El comprador los ve antes de confirmar. En 0 quedan apagados.`}
    >
      <form
        noValidate
        className="space-y-5"
        onSubmit={(event) => {
          event.preventDefault()
          save.mutate(values)
        }}
      >
        <fieldset className="space-y-2">
          <legend className="text-sm font-bold">Nocturno</legend>
          <div className="flex flex-wrap gap-3">
            {field('nightPercent', 'Recargo nocturno (%)', 0, 50)}
            {field('nightFrom', 'Desde la hora', 0, 23, 'Formato de 24 horas')}
            {field('nightTo', 'Hasta la hora', 0, 23)}
          </div>
        </fieldset>
        <fieldset className="space-y-2">
          <legend className="text-sm font-bold">Alta demanda</legend>
          <div className="flex flex-wrap gap-3">
            {field('demandPercent', 'Recargo por demanda (%)', 0, 50)}
            {field('demandMinWaiting', 'Pedidos esperando, mínimo', 1, 100, 'Y más que domiciliarios libres')}
          </div>
        </fieldset>
        <fieldset className="space-y-2">
          <legend className="text-sm font-bold">Lluvia o mal clima</legend>
          <div className="flex flex-wrap gap-3">
            {field('weatherPercent', 'Recargo por clima (%)', 0, 50)}
            {field('weatherHours', 'Durante cuántas horas', 0, 12, 'Desde que guardas; 0 lo apaga')}
          </div>
          {weatherActive && <Alert variant="warning">Activo hasta {formatDate(rules.weatherUntil!)}.</Alert>}
        </fieldset>
        <ErrorAlert error={save.error} />
        {save.isSuccess && <Alert variant="success">Tarifas guardadas.</Alert>}
        <Button type="submit" loading={save.isPending}>
          Guardar tarifas
        </Button>
      </form>
    </Card>
  )
}
