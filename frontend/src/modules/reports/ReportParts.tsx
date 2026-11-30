import { Button } from '../../components/ui/button'

export const PERIODS = [7, 30, 90] as const

export function PeriodFilter({ days, onChange }: { days: number; onChange: (days: number) => void }) {
  return (
    <div className="flex flex-wrap gap-2" role="group" aria-label="Periodo">
      {PERIODS.map((value) => (
        <Button
          key={value}
          size="sm"
          variant={days === value ? 'primary' : 'secondary'}
          aria-pressed={days === value}
          onClick={() => onChange(value)}
        >
          Últimos {value} días
        </Button>
      ))}
    </div>
  )
}

export function StatTiles({ tiles }: { tiles: { label: string; value: string; note?: string }[] }) {
  return (
    <dl className="grid grid-cols-2 gap-3 sm:grid-cols-3">
      {tiles.map((tile) => (
        <div key={tile.label} aria-label={tile.label} className="rounded-2xl border border-slate-700 p-3">
          <dt className="text-xs text-slate-400">{tile.label}</dt>
          <dd className="break-words text-xl font-semibold">{tile.value}</dd>
          {tile.note && <dd className="text-xs text-slate-500">{tile.note}</dd>}
        </div>
      ))}
    </dl>
  )
}
