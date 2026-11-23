#!/usr/bin/env node
/**
 * Wait until Spring answers on :8080 before starting Vite.
 * Otherwise the SPA's first GET /api/user races startup and Vite logs proxy errors.
 */
const host = process.env.CALOJOY_API_HOST || '127.0.0.1'
const port = Number(process.env.CALOJOY_API_PORT || 8080)
const deadline = Date.now() + 120_000

async function ready() {
  try {
    const response = await fetch(`http://${host}:${port}/user`, {
      method: 'GET',
      redirect: 'manual',
      signal: AbortSignal.timeout(1500),
    })
    // 401/403 = Security is up; 200 = somehow open; anything HTTP means Tomcat is serving.
    return response.status > 0
  } catch {
    return false
  }
}

while (Date.now() < deadline) {
  if (await ready()) {
    console.log(`[wait] API ready at http://${host}:${port}`)
    process.exit(0)
  }
  await new Promise((resolve) => setTimeout(resolve, 500))
}

console.error(`[wait] timed out after 120s waiting for http://${host}:${port}`)
process.exit(1)
