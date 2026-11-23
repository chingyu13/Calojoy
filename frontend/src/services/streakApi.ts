/**
 * Streak challenges against Spring `StreakChallengeController` (`/streak-challenge`).
 *
 * The backend only keeps the last active date. A missed day fails the
 * challenge, so every day from `startedAt` to `appLastActiveDate` was active.
 */
import { apiJson, putJson } from './apiClient'
import { shiftDay } from './businessRules'
import type { StreakChallenge } from '../types'

type StreakChallengeDto = {
  id: number
  startedAt: string
  appLastActiveDate?: string | null
  appStreakTarget: number
  status: 'ONGOING' | 'COMPLETED' | 'FAILED'
  completedAt?: string | null
}

function activeDates(dto: StreakChallengeDto): string[] {
  const dates: string[] = []
  if (!dto.appLastActiveDate) {
    return dates
  }

  let day = dto.startedAt
  while (day <= dto.appLastActiveDate) {
    dates.push(day)
    day = shiftDay(day, 1)
  }
  return dates
}

function fromStreakDto(dto: StreakChallengeDto): StreakChallenge {
  return {
    id: String(dto.id),
    startedAt: dto.startedAt,
    target: dto.appStreakTarget as StreakChallenge['target'],
    status: dto.status.toLowerCase() as StreakChallenge['status'],
    activeDates: activeDates(dto),
    completeAt: dto.completedAt ?? undefined,
  }
}

// Every challenge the user has started, oldest first so the latest is last.
export async function fetchStreakChallenges(): Promise<StreakChallenge[]> {
  const rows = await apiJson<StreakChallengeDto[]>('/streak-challenge/history')
  return (rows ?? []).map(fromStreakDto).reverse()
}

export async function startStreakChallenge(target: StreakChallenge['target']): Promise<StreakChallenge> {
  const saved = await putJson<StreakChallengeDto>('/streak-challenge', { appStreakTarget: target })
  if (!saved) throw new Error('The server did not return the new challenge.')
  return fromStreakDto(saved)
}
