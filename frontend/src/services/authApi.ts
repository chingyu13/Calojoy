/**
 * Auth against `UserController` + Spring Security.
 *
 *   POST /user           create the account (permitAll)
 *   POST /login          Spring Security formLogin -> sets JSESSIONID
 *   POST /logout         Spring Security logout
 *   GET  /user           the signed-in user, or 401
 */
import { ApiError, apiJson, postForm, postJson } from './apiClient'
import type { AuthUser } from '../types'

function requireUser(body: unknown): AuthUser {
  if (body && typeof body === 'object') {
    const record = body as Record<string, unknown>
    if (typeof record.email === 'string') {
      return {
        id: Number.isFinite(Number(record.id)) ? Number(record.id) : 0,
        email: record.email,
        username: typeof record.username === 'string' ? record.username : record.email,
        admin: record.admin === true,
      }
    }
  }
  throw new ApiError('The server returned an unexpected user response.', 500, body)
}

/** Resolves with the signed-in user, or throws an unauthorized `ApiError`. */
export async function fetchCurrentUser(): Promise<AuthUser> {
  return requireUser(await apiJson<unknown>('/user'))
}

export async function registerAccount(email: string, password: string): Promise<AuthUser> {
  try {
    return requireUser(await postJson<unknown>('/user', { email, password }))
  } catch (error) {
    // `POST /user` is permitAll, so a 4xx here is never about the session: the
    // backend answers 409 for a taken email/username and 400 for invalid input,
    // each with a readable `message`. 5xx keeps its own (server down) message.
    if (error instanceof ApiError && error.status === 409) {
      throw new ApiError(`${error.message} Try logging in instead.`, 409, error.body)
    }
    if (error instanceof ApiError && error.status >= 400 && error.status < 500 && error.status !== 400) {
      throw new ApiError('Could not create that account. Please check your details and try again.', error.status, error.body)
    }
    throw error
  }
}

/**
 * formLogin answers 302 for both success and failure, so the follow-up
 * `GET /user` is what actually tells us whether the session took.
 *
 * A failed login leaves any earlier session signed in, and `GET /user` would
 * then answer with that other account, so end it first.
 */
export async function login(email: string, password: string): Promise<AuthUser> {
  await logout()
  await postForm('/login', { username: email, password })
  try {
    return await fetchCurrentUser()
  } catch (error) {
    if (error instanceof ApiError && error.unauthorized) {
      throw new ApiError('Incorrect email or password.', 401)
    }
    throw error
  }
}

/** Best effort: a dead backend should never trap someone in a signed-in shell. */
export async function logout(): Promise<void> {
  try {
    await postForm('/logout')
  } catch (error) {
    if (!(error instanceof ApiError && error.offline)) throw error
  }
}
