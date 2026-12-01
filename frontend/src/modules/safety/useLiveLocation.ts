import { useEffect, useState } from 'react'
import { safetyApi, PositionReport } from '../../services/api/safety'
import { ApiError } from '../../services/api/client'

const EVERY_MS = 10_000

export type SharingState =
  | { kind: 'starting' }
  | { kind: 'sent'; at: Date }
  | { kind: 'blocked' }
  | { kind: 'offline' }

/**
 * Envía la posición mientras haya una alerta activa y mantiene la pantalla
 * encendida. Un navegador no puede hacerlo con la app cerrada.
 */
export function useLiveLocation(active: boolean, onClosed: () => void) {
  const [state, setState] = useState<SharingState>({ kind: 'starting' })

  useEffect(() => {
    if (!active) return
    setState({ kind: 'starting' })
    if (!navigator.geolocation) {
      setState({ kind: 'blocked' })
      return
    }
    let latest: PositionReport | null = null
    let lastSent = 0
    let stopped = false

    const send = async () => {
      if (!latest || stopped) return
      lastSent = Date.now()
      try {
        await safetyApi.locate(latest)
        if (!stopped) setState({ kind: 'sent', at: new Date() })
      } catch (failure) {
        if (stopped) return
        // Otra persona la cerró: se actualiza la pantalla
        if (failure instanceof ApiError && failure.code === 'NO_ACTIVE_ALERT') onClosed()
        else setState({ kind: 'offline' })
      }
    }

    const watch = navigator.geolocation.watchPosition(
      ({ coords }) => {
        latest = {
          latitude: coords.latitude,
          longitude: coords.longitude,
          accuracyM: Math.min(1_000_000, Math.round(coords.accuracy)),
        }
        if (Date.now() - lastSent >= EVERY_MS) void send()
      },
      (error) => {
        if (error.code === error.PERMISSION_DENIED) setState({ kind: 'blocked' })
      },
      { enableHighAccuracy: true, maximumAge: 5000, timeout: 20_000 },
    )
    // Aunque la persona esté quieta, sus contactos deben ver que la señal sigue viva
    const timer = setInterval(() => void send(), EVERY_MS)

    let lock: WakeLockSentinel | null = null
    const keepAwake = () => {
      if (document.visibilityState !== 'visible') return
      navigator.wakeLock
        ?.request('screen')
        .then((granted) => {
          if (stopped) void granted.release()
          else lock = granted
        })
        // Sin este permiso la pantalla puede apagarse; el aviso en pantalla ya lo advierte
        .catch(() => undefined)
      void send()
    }
    keepAwake()
    document.addEventListener('visibilitychange', keepAwake)

    return () => {
      stopped = true
      navigator.geolocation.clearWatch(watch)
      clearInterval(timer)
      document.removeEventListener('visibilitychange', keepAwake)
      void lock?.release()
    }
  }, [active, onClosed])

  return state
}
