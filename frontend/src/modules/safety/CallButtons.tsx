import type { Numbers } from '../../services/api/safety'
import { Button } from '../../components/ui/button'

/** El 123 se muestra aunque no haya respuesta del servidor. */
export function CallButtons({ numbers }: { numbers?: Numbers }) {
  return (
    <div className="space-y-3">
      <Button asChild variant="destructive" className="w-full text-base">
        <a href="tel:123">Llamar al 123 · Policía y emergencias</a>
      </Button>
      {numbers && numbers.policePhones.length > 0 && (
        <div className="space-y-2">
          <p className="text-sm text-slate-300">{numbers.policeStation}</p>
          <div className="flex flex-wrap gap-2">
            {numbers.policePhones.map((phone) => (
              <Button key={phone} asChild variant="secondary" size="sm">
                <a href={`tel:${phone}`}>Llamar {phone}</a>
              </Button>
            ))}
          </div>
          <p className="text-xs text-slate-500">
            Números del directorio de la Policía Nacional; no indica que atiendan las 24 horas. Si no contestan, llama al
            123.
          </p>
        </div>
      )}
    </div>
  )
}
