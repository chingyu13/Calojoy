/**
 * XP rows against Spring `XpController` (`/xp`).
 *
 * The backend writes every XP row itself whenever a log is added, edited or
 * deleted, so the frontend only reads them back.
 */
import { apiJson } from './apiClient'
import type { XpTransaction } from '../types'

type XpTransactionDto = {
  xpTransactionId: number
  sourceType: XpTransaction['sourceType']
  foodLogId?: number | null
  activityLogId?: number | null
  points: number
  eventDate: string
  createdAt: string
}

function fromXpDto(dto: XpTransactionDto): XpTransaction {
  const logId = dto.activityLogId ?? dto.foodLogId

  return {
    id: String(dto.xpTransactionId),
    sourceType: dto.sourceType,
    sourceLogId: logId == null ? null : String(logId),
    points: Number(dto.points),
    eventDate: dto.eventDate,
    createdAt: dto.createdAt,
  }
}

// The backend owns the level rule, so the frontend never works it out itself.
export async function fetchXpLevel(): Promise<number> {
  const level = await apiJson<number>('/xp/level')
  return Number(level) || 1
}

// All of the signed-in user's XP rows, newest first.
export async function fetchXpTransactions(): Promise<XpTransaction[]> {
  const rows = await apiJson<XpTransactionDto[]>('/xp')
  return (rows ?? []).map(fromXpDto)
}
