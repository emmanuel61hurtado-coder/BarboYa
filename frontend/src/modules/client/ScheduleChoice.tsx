import { TextField } from '../../components/ui/field'
import { colombiaInput } from '../../utils/dates'

/** Pedir para ya o para una hora elegida. Si ahora está cerrado, solo queda programar. */
export function ScheduleChoice({ openNow, scheduled, onChange, value, onValue, error, leadMinutes }: {
  openNow: boolean
  scheduled: boolean
  onChange: (scheduled: boolean) => void
  value: string
  onValue: (value: string) => void
  error?: string
  leadMinutes: number
}) {
  const now = Date.now()
  return (
    <fieldset className="space-y-2">
      <legend className="mb-1 text-xs font-medium text-slate-300">¿Para cuándo?</legend>
      <div className="flex flex-wrap gap-4 text-sm">
        <label className="flex items-center gap-2">
          <input type="radio" name="when" checked={!scheduled} disabled={!openNow} onChange={() => onChange(false)} />
          Lo antes posible
        </label>
        <label className="flex items-center gap-2">
          <input type="radio" name="when" checked={scheduled} onChange={() => onChange(true)} />
          Programar
        </label>
      </div>
      {scheduled && (
        <TextField
          label="Día y hora"
          type="datetime-local"
          min={colombiaInput(new Date(now + leadMinutes * 60_000))}
          max={colombiaInput(new Date(now + 7 * 86_400_000))}
          hint="Hora de Colombia, hasta 7 días"
          value={value}
          error={error}
          onChange={(e) => onValue(e.target.value)}
        />
      )}
    </fieldset>
  )
}
