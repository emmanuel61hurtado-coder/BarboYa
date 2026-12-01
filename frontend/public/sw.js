// Recibe los avisos cuando BarboYa está cerrada. No guarda nada ni intercepta peticiones.
self.addEventListener('push', (event) => {
  let data = {}
  try {
    data = event.data ? event.data.json() : {}
  } catch {
    // Un mensaje ilegible igual debe mostrar un aviso: el navegador lo exige
  }
  event.waitUntil(
    self.registration.showNotification(data.title || 'BarboYa', {
      body: data.body || 'Tienes novedades.',
      tag: data.tag,
      renotify: Boolean(data.tag),
      data: { url: data.url || '/avisos' },
    }),
  )
})

self.addEventListener('notificationclick', (event) => {
  event.notification.close()
  // Solo direcciones de este mismo sitio
  const target = new URL(event.notification.data?.url || '/avisos', self.location.origin)
  const url = target.origin === self.location.origin ? target.href : self.location.origin
  event.waitUntil(
    self.clients.matchAll({ type: 'window', includeUncontrolled: true }).then(async (windows) => {
      const open = windows.find((w) => w.url === url)
      if (open) return open.focus()
      return self.clients.openWindow(url)
    }),
  )
})
