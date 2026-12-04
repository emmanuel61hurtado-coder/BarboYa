import type { ReactNode } from 'react'
import type { RefundMethod, ReturnReason, ReturnRequest, ReturnStatus } from '../../services/api/returns'
import { formatCop } from '../../utils/commerce'
import { formatDate } from '../../utils/labels'

export const REASON_LABELS: Record<ReturnReason, string> = {
  RETRACT: 'Me arrepentí de la compra (retracto)',
  DEFECTIVE: 'Llegó dañado o en mal estado',
  WRONG_ITEM: 'No es lo que pedí',
  MISSING_ITEM: 'Faltó algo',
}

export const STATUS_LABELS: Record<ReturnStatus, string> = {
  REQUESTED: 'Esperando al comercio',
  ACCEPTED: 'Aceptada: falta el reintegro',
  REJECTED: 'No aceptada',
  REFUNDED: 'Reintegro registrado',
  CONFIRMED: 'Terminada',
  DISPUTED: 'En revisión por Soporte',
  CANCELLED: 'Retirada',
}

export const METHOD_LABELS: Record<RefundMethod, string> = {
  CASH: 'Efectivo',
  NEQUI: 'Nequi',
  BANK_TRANSFER: 'Transferencia',
}

export function ReturnSummary({ request, children }: { request: ReturnRequest; children?: ReactNode }) {
  return (
    <div className="space-y-2">
      <div className="flex flex-wrap justify-between gap-2">
        <h3 className="font-bold">
          Devolución {request.number} · Pedido #{request.orderNumber}
        </h3>
        <span className="text-sm font-semibold text-sky-300">{STATUS_LABELS[request.status]}</span>
      </div>
      <p className="text-sm">{REASON_LABELS[request.reason]}</p>
      <p className="text-sm text-slate-400 break-words">{request.detail}</p>
      <ul className="text-sm">
        {request.items.map((item) => (
          <li key={item.name} className="flex justify-between gap-2">
            <span>
              {item.quantity} × {item.name}
            </span>
            <span>{formatCop(item.amountCop)}</span>
          </li>
        ))}
      </ul>
      <p className="text-sm font-bold">A devolver: {formatCop(request.amountCop)}</p>
      {request.status === 'REQUESTED' && (
        <p className="text-xs text-slate-500">El comercio debe responder antes del {formatDate(request.respondDueAt)}.</p>
      )}
      {request.status === 'ACCEPTED' && (
        <p className="text-xs text-amber-300">El dinero debe devolverse antes del {formatDate(request.refundDueAt)}.</p>
      )}
      {request.response && <p className="text-sm text-amber-300 break-words">Respuesta: {request.response}</p>}
      {request.refundMethod && (
        <p className="text-xs text-slate-400 break-words">
          Reintegro: {METHOD_LABELS[request.refundMethod]}
          {request.refundReference && ` · ${request.refundReference}`}
        </p>
      )}
      {children}
    </div>
  )
}
