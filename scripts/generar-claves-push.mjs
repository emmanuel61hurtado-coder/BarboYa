// Genera las claves VAPID para los avisos con la aplicacion cerrada. Se ejecuta una
// sola vez: node scripts/generar-claves-push.mjs
// La privada es un secreto: va en las variables de entorno, nunca en el codigo.
import { generateKeyPairSync } from 'node:crypto'

const { privateKey } = generateKeyPairSync('ec', { namedCurve: 'prime256v1' })
const key = privateKey.export({ format: 'jwk' })
const bytes = (value) => Buffer.from(value, 'base64url')

console.log(`WEB_PUSH_PUBLIC_KEY=${Buffer.concat([Buffer.from([4]), bytes(key.x), bytes(key.y)]).toString('base64url')}`)
console.log(`WEB_PUSH_PRIVATE_KEY=${key.d}`)
console.log('WEB_PUSH_SUBJECT=mailto:TU_CORREO_DE_CONTACTO')
