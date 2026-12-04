import { notificationApi } from '../../services/api/notifications'

/** Quién activó los avisos en este dispositivo: otra persona que ingrese debe activarlos ella. */
const OWNER = 'barboya-push'

export const pushSupported = () =>
  'serviceWorker' in navigator && 'PushManager' in window && 'Notification' in window

/** La clave pública llega en base64 para direcciones; el navegador la pide en bytes. */
export function keyBytes(base64Url: string) {
  const base64 = base64Url.replace(/-/g, '+').replace(/_/g, '/')
  const raw = atob(base64.padEnd(Math.ceil(base64.length / 4) * 4, '='))
  return Uint8Array.from(raw, (c) => c.charCodeAt(0))
}

export async function currentSubscription() {
  const registration = await navigator.serviceWorker.getRegistration('/')
  return (await registration?.pushManager.getSubscription()) ?? null
}

export async function ownSubscription(userId: string) {
  return localStorage.getItem(OWNER) === userId ? currentSubscription() : null
}

async function send(subscription: PushSubscription) {
  const { endpoint, keys } = subscription.toJSON()
  await notificationApi.subscribe({ endpoint: endpoint!, p256dh: keys!.p256dh!, auth: keys!.auth! })
}

/** Debe llamarse desde un clic: el navegador solo así pregunta el permiso. */
export async function enablePush(publicKey: string, userId: string) {
  if ((await Notification.requestPermission()) !== 'granted') {
    throw new Error('El navegador no dio permiso. Actívalo en la configuración del sitio.')
  }
  await navigator.serviceWorker.register('/sw.js')
  const registration = await navigator.serviceWorker.ready
  const subscription =
    (await registration.pushManager.getSubscription()) ??
    (await registration.pushManager.subscribe({ userVisibleOnly: true, applicationServerKey: keyBytes(publicKey) }))
  await send(subscription)
  localStorage.setItem(OWNER, userId)
}

export async function disablePush() {
  const subscription = await currentSubscription()
  if (subscription) {
    await notificationApi.unsubscribe(subscription.endpoint)
    await subscription.unsubscribe()
  }
  localStorage.removeItem(OWNER)
}

/** Tras volver a ingresar, el dispositivo ya activado pasa a la sesión nueva. */
export async function renewPush(userId: string) {
  if (!pushSupported() || Notification.permission !== 'granted') return
  const subscription = await ownSubscription(userId)
  if (subscription) await send(subscription)
}
