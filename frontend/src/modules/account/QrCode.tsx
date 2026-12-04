import qrcode from 'qrcode-generator'

/** Dibuja el código en el propio navegador: el secreto no se envía a ningún servicio. */
export function QrCode({ value, label }: { value: string; label: string }) {
  const code = qrcode(0, 'M')
  code.addData(value)
  code.make()
  const size = code.getModuleCount()
  const margin = 4
  let path = ''
  for (let row = 0; row < size; row++) {
    for (let column = 0; column < size; column++) {
      if (code.isDark(row, column)) path += `M${column + margin} ${row + margin}h1v1h-1z`
    }
  }
  const total = size + margin * 2
  return (
    <svg role="img" aria-label={label} viewBox={`0 0 ${total} ${total}`} className="w-52 h-52 rounded-xl bg-white">
      <path d={path} fill="#000" />
    </svg>
  )
}
